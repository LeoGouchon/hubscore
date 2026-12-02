# Brief : accélérer le recalcul de l'ELO

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `perf/elo-recalculation`
- **Date** : 2026-12-01

## Besoin

Le **recalcul de l'ELO** (global et saisonnier) prend environ une minute en production (1 500 matchs, un an et trois
mois de données). Il est lancé par un admin depuis kicker-app et à chaque suppression de match : l'admin attend une
minute devant un écran figé, et le temps grandit plus vite que le nombre de matchs. On veut un recalcul de quelques
secondes, qui le reste quand le volume augmente.

**Cause trouvée** (lecture du code) : pour chaque match et chaque joueur, le recalcul relit en base le dernier ELO du
joueur, dans une table sans index sur le joueur et qui grossit pendant le recalcul (coût quadratique). Il écrit
ensuite chaque ligne une par une, avec une lecture avant chaque insertion. L'ELO saisonnier vide le contexte JPA après
chaque ligne. L'effacement charge chaque ligne avant de la supprimer. L'ELO courant du joueur est relu et réécrit à
chaque match. Le global et le saisonnier font deux passes, dans deux transactions séparées.

## Solution retenue

Le recalcul de l'ELO se fait en **une seule passe en mémoire, dans le backend** :

1. lire tous les matchs une fois, dans l'ordre chronologique ;
2. garder en mémoire l'ELO global courant de chaque joueur et son ELO saisonnier courant par saison, et appliquer à
   chaque match les formules existantes, inchangées ;
3. effacer les anciennes lignes d'ELO en une requête par table, insérer les nouvelles par lots, et écrire l'ELO
   courant de chaque joueur une seule fois ;
4. rafraîchir la vue `mv_player_match_facts` après le commit.

La **suppression d'un match** déclenche ce même recalcul complet : un seul chemin de code pour les deux cas. Le
recalcul partiel « à partir de la date du match supprimé » disparaît.

Vu de l'extérieur, rien ne change, sauf la durée : mêmes endpoints, mêmes droits, mêmes réponses, mêmes valeurs d'ELO.

## Rôles et accès

| Rôle                       | Voit | Peut faire                                       | Est refusé                       |
| -------------------------- | ---- | ------------------------------------------------ | -------------------------------- |
| `ADMIN`                    | —    | lancer le recalcul de l'ELO, supprimer un match  | —                                |
| `USER`, `MODERATOR`        | —    | —                                                | recalcul et suppression (`403`)  |
| Anonyme                    | —    | —                                                | recalcul et suppression (`401`)  |

Droits inchangés.

## Scénarios

1. En tant qu'admin, je veux lancer le recalcul de l'ELO et obtenir la réponse en quelques secondes, afin de corriger
   les ELO sans attendre une minute.
2. En tant qu'admin, je veux supprimer un match erroné et retrouver aussitôt des ELO à jour pour les matchs suivants.
3. En tant que développeur, je veux un démarrage en profil `dev` rapide (il lance un recalcul de l'ELO).

## Données et contrats

- **`POST /api/v1/kicker/matches/recalculate-elo`** (existant, inchangé) : synchrone, `ADMIN`, `200` avec le même
  corps.
- **`DELETE /api/v1/kicker/matches/{id}`** (existant, inchangé) : `ADMIN`, `204`, `404` si le match n'existe pas.
- **kicker-app** : aucun changement.
- **Données écrites** : les lignes d'ELO global et saisonnier de chaque joueur pour chaque match, l'ELO courant global
  et saisonnier de chaque joueur, puis la vue `mv_player_match_facts`. Mêmes tables, mêmes colonnes.
- **Migration** : aucune a priori. Un index n'est ajouté (migration Flyway) que si la mesure montre qu'il accélère le
  recalcul.

## Règles métier et cas limites

- **Résultats identiques** : chaque ligne d'ELO global et saisonnier, et l'ELO courant de chaque joueur, valent
  exactement ce que produit l'implémentation actuelle. Les formules, l'ordre chronologique des matchs et le découpage
  des saisons ne changent pas, fuseau compris (voir Hors périmètre).
- **Joueur sans historique** : part de la valeur de départ (1500), en global comme dans chaque nouvelle saison.
- **ELO saisonnier courant** : comme aujourd'hui, c'est l'ELO saisonnier après le dernier match du joueur, même si ce
  match date d'une saison passée.
- **Joueur sans aucun match** : son ELO courant global et saisonnier revient à la valeur de départ, comme aujourd'hui.
- **Joueur avec des matchs mais sans fiche d'ELO courant** : la fiche est créée, comme aujourd'hui.
- **Aucun match** : toutes les lignes d'ELO sont effacées et tous les ELO courants reviennent à la valeur de départ.
- **Suppression du seul match, du premier ou du dernier** : le recalcul complet donne le même résultat que si le
  match n'avait jamais existé.
- **Atomicité** : le recalcul (ELO global, ELO saisonnier, ELO courants) se fait dans **une seule transaction**. Lors
  d'une suppression, c'est la transaction de la suppression : si le recalcul échoue, le match n'est pas supprimé.

## États et erreurs

- **Succès** : recalcul, `200` et le même message qu'aujourd'hui ; suppression, `204`. La vue est rafraîchie après le
  commit.
- **Vide** : voir « Aucun match ».
- **Erreur** : un échec pendant le recalcul annule tout (ELO et suppression), puis réponse `500` générique, comme
  pour toute erreur inattendue. Match introuvable : `404`. Droit refusé : `401` / `403` par Spring Security.

## Tests

- **Test unitaire** (Mockito, AssertJ) du calcul en mémoire : 1 contre 1, 2 contre 2, joueur sans historique,
  changement de saison (l'ELO saisonnier repart de 1500, le global continue).
- **Test PostgreSQL** (Testcontainers) du recalcul complet : sur un jeu de matchs (1 contre 1 et 2 contre 2, sur deux
  saisons), les lignes d'ELO global et saisonnier et les ELO courants sont égaux à des **valeurs de référence
  relevées avec l'implémentation actuelle, avant la réécriture**.
- **Test de la suppression** : après la suppression d'un match, l'ELO des matchs suivants est recalculé et le match
  supprimé n'a plus de ligne d'ELO.
- Pas de nouveau test MockMvc : aucun endpoint ne change.
- **Mesure** : un script SQL rangé dans `specs/elo-recalculation/`, utilisé seulement pour cette feature, ajoute
  environ 900 matchs fictifs à la base de dev locale (copies des matchs du seed, décalées dans le passé), soit
  environ 1 500 matchs. La durée du recalcul est mesurée avant et après la réécriture, et notée dans le journal
  d'exécution.

## Critères d'acceptation

- [ ] Recalcul complet en **moins de 3 s** sur la base de dev locale portée à environ 1 500 matchs (durée de
      l'appel, rafraîchissement de la vue compris), avec la mesure avant et après notée dans le journal.
- [ ] Suppression d'un match en moins de 3 s sur la même base.
- [ ] Lignes d'ELO global et saisonnier et ELO courants identiques aux valeurs de référence (test PostgreSQL).
- [ ] Après une suppression, l'ELO des matchs suivants est recalculé (test).
- [ ] Global, saisonnier et ELO courants dans une seule transaction, y compris pour la suppression (revue).
- [ ] Contrats inchangés : mêmes chemins, droits, statuts et corps de réponse.
- [ ] `./mvnw -B test` : `BUILD SUCCESS`, Docker démarré pour que les tests PostgreSQL tournent.
- [ ] Un match créé ou supprimé pendant un recalcul attend la fin du recalcul : verrou sur `kicker_matches` pris
      jusqu'au commit (test PostgreSQL). Ajouté à la vérification.
- [ ] `docs/tech-debt.md` : la ligne P1 « Recalcul complet de l'ELO non atomique » est retirée ; la ligne « index
      sur le joueur » est ajoutée (voir Hors périmètre).
- [ ] `docs/architecture/elo-and-stats.md` décrit le nouveau recalcul et la suppression.
- [ ] Checklist de l'utilisateur : en prod, après le déploiement, le bouton de recalcul répond en moins de 3 s.

## Hors périmètre

- **Traitement en arrière-plan** (réponse `202`, suivi, barre de progression) : inutile pour quelques secondes.
- **Index sur le joueur** dans les tables d'ELO global et saisonnier, utile à la création d'un match et à la liste
  des matchs : ajouté à `docs/tech-debt.md` pour une PR dédiée, sauf s'il accélère le recalcul (voir Données et
  contrats).
- **Fuseau des saisons** (`Europe/Paris` au lieu du fuseau de la JVM) : correctif dédié, qui change des ELO et doit
  aligner les requêtes de statistiques par saison.
- **Seed de dev** : il n'est pas modifié (migration déjà appliquée, dette `V9999` connue).
- **Création d'un match** : son calcul d'ELO (un match à la fois) ne change pas.

## Décisions

- **Calcul en mémoire dans le backend** plutôt que des correctifs ponctuels (index, batch JDBC seuls) : supprime le
  coût quadratique à la source.
- **Calcul en Java** plutôt qu'en procédure SQL : les formules existent et sont testées en Java, et la création d'un
  match les utilise aussi ; une procédure les dupliquerait.
- **Recalcul complet à la suppression** plutôt qu'un recalcul partiel : un seul chemin de code ; le gain d'un recalcul
  partiel serait imperceptible.
- **Contrat synchrone inchangé** : aucun changement côté kicker-app.
- **Résultats strictement identiques** : la réécriture se prouve par comparaison avec l'implémentation actuelle.
- **Une seule transaction** : corrige la dette P1 « recalcul non atomique ».
- **Index seulement si la mesure le justifie** pour le recalcul.
- **Script de mesure** plutôt qu'un enrichissement du seed : ne touche ni aux migrations ni aux données de dev
  partagées.
- **Une lecture des matchs, une passe en mémoire par variante** (ajouté à la planification) : la façade
  `KickerEloRecalculationService` lit les matchs une fois et les passe à chaque implémentation de `KickerEloService`
  (ELO global, ELO saisonnier), comme le veut la convention « Plusieurs implémentations » de
  `docs/conventions/project-structure.md`. Précise « une seule passe en mémoire » de la solution retenue : le gain
  vient de la suppression des lectures en base par match, pas du nombre de boucles en mémoire.
- **ELO courants écrits par `PlayerService`** (ajouté à la planification) : le recalcul met à jour
  `player_kicker_informations` par le service du domaine `player_service`, pas par son repository (convention « un
  domaine en appelle un autre par son service »).
- **Verrou sur `kicker_matches` pendant le recalcul** (ajouté à la vérification, décision de l'utilisateur) : la
  revue a montré que le nouveau recalcul efface toute la table d'ELO après avoir lu les matchs. Un match validé entre
  la lecture et l'effacement perdait donc ses lignes d'ELO, alors que l'ancien code ne donnait qu'un ELO périmé
  (« le risque existe déjà » était faux). Le recalcul verrouille `kicker_matches` jusqu'au commit : une création ou
  une suppression concurrente attend une à deux secondes, les lectures ne sont pas bloquées. Corrige aussi l'ELO
  périmé, qui sortait du périmètre.
- Pas d'ADR : décisions internes, faciles à défaire, sans surprise pour un futur lecteur.

## Glossaire

- Ajouté : **Recalcul de l'ELO** (`recalculateElo`).
