# Brief : chance de victoire par l'écart de buts

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `feat/win-chance-goal-difference`
- **Date** : 2026-12-18

## Besoin

Chaque match de l'historique affiche la chance de victoire de chaque équipe avant le match. Comparée aux résultats
réels de plus de 1 500 matchs, elle est trop prudente : le favori est annoncé à 63,1 % en moyenne et gagne 69,5 % de
ses matchs (score de Brier 0,205 sur les 1 085 matchs des 5 dernières saisons, 0,25 étant un pile ou face). Le
demandeur veut une chance crédible, et a choisi la méthode « écart de buts » : Brier 0,177, favori annoncé à 71,5 %
pour 73,2 % de victoires réelles, meilleure que l'actuelle sur chacune des 5 saisons (mesure détaillée dans
`cadrage/tours.md`, section « Contexte établi avant le cadrage »).

## Solution retenue

- Les champs `winChanceTeamA` / `winChanceTeamB` gardent leur nom et leur format. Seule leur valeur change, pour tous
  les matchs, partout où un match est renvoyé : liste et détail de l'historique, réponse `201` des deux créations
  (compte ou code d'accès). Rien n'est ajouté ni retiré, et kicker-app n'a rien à changer.
- Chaque joueur a une **force** : l'écart de buts qu'il apporte à son équipe face à un joueur moyen. Les forces sont
  estimées ensemble par une régression bayésienne sur les écarts de buts des matchs passés, avec un oubli
  exponentiel (les vieux matchs pèsent moins). La chance d'une équipe est la probabilité que l'écart attendu soit en
  sa faveur, compte tenu de l'incertitude sur les forces. La force n'est exposée nulle part.
- La chance est **calculée lors d'une écriture et stockée en base** (une ligne par match) ; une lecture ne calcule
  rien :
    - à la création d'un match : sa chance, dans la même transaction que son ELO ;
    - à la suppression d'un match et au recalcul de l'ELO : toutes les chances ;
    - à chaque démarrage de l'application : toutes les chances, sans l'ELO.
- Le calcul part d'une composition d'équipes et d'une date, pour être réutilisable par le futur endpoint de
  prédiction ; rien n'est écrit pour lui dans cette feature.
- L'ELO (formules, gains, classements, matrice théorique) ne change pas.

## Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | la chance de chaque match (liste, détail) | créer un match par code d'accès (existant) : sa chance est calculée | toute autre écriture (`401`) |
| `USER`, `MODERATOR` | idem | créer un match (existant) | supprimer un match, recalculer l'ELO (`403`, `400` aujourd'hui : dette connue) |
| `ADMIN` | idem | supprimer un match, recalculer l'ELO (existants) : toutes les chances sont recalculées | rien |

Aucune nouvelle route, aucun nouveau paramètre, aucune nouvelle action réservée. Personne ne saisit ni ne corrige une
chance.

## Scénarios

1. En tant que joueur, connecté ou non, je veux voir sur chaque match de l'historique une chance de victoire fiable
   pour chaque équipe, afin de savoir si la victoire était attendue ou un exploit.
2. En tant que joueur qui vient d'enregistrer un match, je veux voir tout de suite la chance qu'avait chaque équipe.
3. En tant que demandeur, je veux qu'un favori annoncé à 70 % gagne environ 7 fois sur 10.
4. En tant qu'admin, quand je supprime un match ou relance le recalcul, je veux que les chances restent cohérentes
   avec l'historique, comme l'ELO.

## Données et contrats

- **Contrat d'API inchangé** : `winChanceTeamA` entre 0,01 et 0,99, `winChanceTeamB = 1 - winChanceTeamA`. Pas de
  rupture avec kicker-app (existant, aucune modification).
- **Nouvelle table** (migration Flyway) : une ligne par match avec la chance de l'équipe A, non nulle, bornée par une
  contrainte, supprimée avec son match. La chance de B s'en déduit.
- **Données lues par le calcul** : date, scores et joueurs des matchs antérieurs. L'ELO n'y entre plus.
- **Données existantes** : les 1 493 matchs reçoivent leur chance au démarrage qui suit le déploiement.
- **Paramètres** (demi-vie de l'oubli, écart-type a priori de la force, bruit sur l'écart de buts) : constantes du
  code. Valeurs mesurées : 120 jours, 7 buts, 4 buts ; les deux derniers étant en limite de la grille testée, elles
  sont **refixées avant le code** par le script versionné, avec le même protocole (réglage sur les seules saisons
  passées).
- **Script d'analyse** versionné dans `specs/win-chance-goal-difference/analysis/` : il relit les matchs par l'API
  publique, sans jeton ; les données téléchargées restent hors du dépôt (dossier ignoré par Git).
- Aucune nouvelle dépendance, aucun échange avec l'identity server, aucune donnée personnelle nouvelle. La vue
  matérialisée et les succès ne lisent pas la chance.

## Règles métier et cas limites

- **Seulement le passé** : la chance d'un match dépend de tous les matchs **strictement antérieurs**, y compris ceux
  où ses joueurs ne jouent pas, et jamais des suivants. Des matchs enregistrés au même instant ne se voient pas entre
  eux : les 98 premiers matchs importés valent 50 % / 50 %.
- **Ajout et suppression** : ajouter un match ne change aucune chance déjà calculée ; supprimer un match change celle
  de tous les matchs suivants, même sans joueur commun.
- **Tout joueur compte dès son premier match**, sans le seuil de 10 matchs. Un joueur sans historique a la force d'un
  joueur moyen, avec une incertitude maximale : un match entre joueurs tous nouveaux vaut 50 % / 50 %.
- **Joueur absent longtemps** : ses anciens matchs pèsent de moins en moins, et la chance de ses matchs revient vers
  50 %.
- **1 contre 1 et 2 contre 2** : une seule force par joueur ; une équipe de deux vaut la moyenne de ses joueurs.
- **Saisons** : la chance ne repart pas de zéro à chaque saison.
- **Bornes** : chaque chance est comprise entre 1 % et 99 %, jamais `NaN` ; les deux chances d'un match font 100 %.
  La borne s'applique une seule fois, avant l'enregistrement : la valeur stockée est la valeur publiée.
- **Écart de buts plafonné à 20** : un score valide va de 10 à −10, donc aucun score valide n'est touché ; le plafond
  protège d'une faute de frappe (score non validé à la saisie), calculé sans débordement d'entier.
- **Symétrie** : échanger les équipes A et B échange leurs chances ; aucun avantage à l'équipe A (le vainqueur est
  souvent saisi en premier : biais de saisie ignoré).
- **Même valeur partout** : la chance d'un match ne dépend ni de la page, ni du filtre, ni du tri, ni de l'endpoint.
- **Création = recalcul** : la chance stockée à la création est égale, à 1e-9 près, à celle d'un recalcul complet.
- **Différente du gain d'ELO** : le gain d'ELO garde son propre résultat attendu ; une équipe favorite à l'ELO peut
  être annoncée outsider.
- **Créations simultanées** (limite connue) : deux matchs qui partagent un joueur ne peuvent déjà pas être créés en
  même temps (verrou des ELO courants). Sans joueur commun, la chance du second peut ignorer le premier, avec un effet
  minime, jusqu'au prochain recalcul ou démarrage.

## États et erreurs

- **Succès** : chaque match renvoyé porte ses deux chances, lues en base.
- **Vide** : premier match de l'historique ou joueurs tous nouveaux : 0,5 / 0,5.
- **Démarrage** : toutes les chances sont réécrites en une seule transaction (un lecteur voit les anciennes valeurs
  jusqu'au commit) ; les écritures de match attendent la fin du calcul. Un échec est journalisé côté serveur,
  l'application démarre, et les valeurs précédentes restent (au tout premier déploiement : chances vides jusqu'au
  démarrage ou recalcul suivant).
- **Création** : si le calcul de la chance échoue, la création échoue, comme pour l'ELO, sans détail interne dans la
  réponse. Le calcul ne doit lever aucune exception sur des données valides.
- **Chance manquante à la lecture** (cas résiduel) : le match reste listé avec une chance vide (`null`), jamais
  masqué, jamais de `500`.
- **Erreur** : aucune entrée nouvelle, aucun code d'erreur nouveau, droits inchangés.

## Tests

Selon la règle du profil :

- **Test unitaire du calcul**, sans Spring : propriétés (0,5 au premier match, somme égale à 1, symétrie, bornes,
  plafond à 20, poids 1 contre 1 / 2 contre 2, retour vers 0,5 après une longue pause, même instant) et **valeurs de
  référence** : une dizaine de matchs inventés (1 contre 1, 2 contre 2, joueur nouveau, score négatif, même instant,
  longue pause) dont la probabilité brute, avant les bornes, est comparée aux sorties du script Python à 1e-6 près.
  Le scénario ne traverse pas de changement d'heure (ou fixe le fuseau). L'approximation de la loi normale est
  précise à mieux que 1e-7.
- **Tests unitaires du service et de la façade** (Mockito) : calcul appelé à la création, à la suppression, au
  recalcul et au démarrage ; échec au démarrage journalisé sans être relancé ; une lecture ne calcule rien.
- **Test PostgreSQL** (Testcontainers) : migration ; recalcul qui stocke les chances de référence ; suppression qui
  recalcule les seuls matchs suivants, second recalcul identique ; création suivie d'un recalcul sans changement ;
  match sans ligne de chance toujours listé ; calcul de démarrage, appelé par le test, qui remplit les manquantes et
  corrige une valeur fausse. Le test de référence de l'ELO reste inchangé et vert.
- **MockMvc** : lecture publique de la liste et du détail (`200` sans jeton, chances présentes) ; contrat inchangé.

## Critères d'acceptation

- [ ] Le calcul Java redonne les probabilités du script de référence sur le scénario figé, à 1e-6 près : prouvé par
  test unitaire ; moyens : aucun.
- [ ] Les chances ne sont jamais `NaN`, restent dans [0,01 ; 0,99], font 1 à deux, valent 0,5 au premier match, sont
  symétriques, ignorent les matchs du même instant, et l'écart est plafonné à 20 : prouvé par test unitaire ;
  moyens : aucun.
- [ ] Le recalcul stocke les chances de référence ; une suppression ne recalcule que les matchs suivants ; une
  création donne la même chance que le recalcul : prouvé par test PostgreSQL ; moyens : Docker.
- [ ] À chaque démarrage, toutes les chances sont recalculées sans action d'admin (manquantes remplies, valeur fausse
  corrigée) : prouvé par test PostgreSQL, puis par la checklist de l'utilisateur après le déploiement en production
  (l'historique public affiche des chances) ; moyens : Docker, aucun jeton.
- [ ] Un échec du calcul au démarrage est journalisé, n'empêche pas le démarrage et laisse les valeurs précédentes :
  prouvé par test unitaire ; moyens : aucun.
- [ ] Un match sans ligne de chance reste listé avec une chance vide, sans `500` : prouvé par test PostgreSQL ;
  moyens : Docker.
- [ ] Une lecture de l'historique ne calcule aucune chance, et la chance ne dépend ni du filtre, ni de la page, ni du
  tri : prouvé par test unitaire ; moyens : aucun.
- [ ] Liste et détail répondent `200` sans jeton avec les deux chances ; aucune route ajoutée à `permitAll`, aucune
  action réservée nouvelle : prouvé par test MockMvc et relecture du diff ; moyens : aucun.
- [ ] La nouvelle chance fait mieux que l'actuelle sur le vrai historique : rejeu unique pendant Vérifier avec le
  script de `analysis/` et les matchs relus par l'API publique ; écart Java/Python ≤ 1e-6, Brier de la chance publiée
  ≤ 0,180 sur les 1 085 matchs des 5 dernières saisons (0,205 aujourd'hui), résultat dans `4-verification.md` ;
  moyens : API publique de production, sans jeton.
- [ ] Aucune donnée de production dans le dépôt (scripts, fixtures) : prouvé par relecture du diff ; moyens : aucun.
- [ ] Conditions réelles (`make dev`, base locale reconstruite) : historique public avec des chances dans
  [0,01 ; 0,99] de somme 1 ; match créé par le code d'accès `PUBLIC` qui répond `201` avec sa chance, relue à
  l'identique ; valeurs identiques après un redémarrage ; une ligne de chance par match : prouvé par `curl` et requête
  en base ; moyens : Docker, aucun jeton.
- [ ] Le recalcul complet, chances comprises, reste sous 3 s sur environ 1 500 matchs : prouvé en `make dev` avec le
  jeu de données de `elo-recalculation` ; moyens : Docker.
- [ ] Suppression d'un match en conditions réelles, chances des matchs suivants recalculées : checklist de
  l'utilisateur ; moyens : jeton `ADMIN`.
- [ ] La doc est à jour (calcul de la chance et « Visibilité de l'ELO », persistance, API, ADR 0009) : relecture ;
  moyens : aucun.

## Hors périmètre

- Chance de victoire d'un match pas encore joué (endpoint dédié) : **ticket à créer à la fin de la feature**.
- Estimation des buts du perdant.
- Suivi de la pertinence dans le temps : l'analyse se refait hors ligne avec le script versionné.
- Toute évolution de l'ELO (gains, résultat attendu, classements, matrice théorique, statistiques).
- Exposition de la force d'un joueur ; bonus propre à un duo ; avantage propre à l'équipe A.
- Validation du score à la saisie (dette connue, sa propre PR).
- Ordre des matchs enregistrés au même instant dans le recalcul de l'ELO (dette à reporter, pas à corriger ici).
- Toute modification de kicker-app, y compris son glossaire (report à faire là-bas, voir l'ADR 0009).

## Décisions

- Méthode « écart de buts », distincte de l'ELO : [ADR 0009](../../docs/decisions/0009-chance-de-victoire-ecart-de-buts.md)
  (Q11).
- Joueurs à moins de 10 matchs : force estimée sans seuil (Q5). **Écart accepté** : le seuil de 10 matchs reste une
  règle d'affichage de l'ELO et ne s'applique plus à la chance ; le masquage ne protège aucune donnée (l'ELO masqué se
  reconstruit depuis l'API publique). Doc « Visibilité de l'ELO » à mettre à jour.
- Calcul à l'écriture, jamais à la lecture d'une route publique (Q6), stocké dans une table dédiée, par un service
  dédié appelé par la façade de l'ELO, pas par une implémentation de `KickerEloService` (Q7).
- Jamais de chance absente : toutes les chances (pas l'ELO) recalculées à chaque démarrage, échec journalisé sans
  bloquer le démarrage (Q14, Q17) ; calcul à la création dans la transaction de l'ELO.
- Paramètres en constantes du code (Q8) ; script versionné et grille étendue avant de figer les valeurs (Q9).
- Matchs strictement antérieurs, même instant sans effet mutuel (Q10).
- Chance bornée entre 1 % et 99 % (Q3) ; écart de buts plafonné à 20 (Q13).
- Pas de suivi de la pertinence (Q4).
- Preuves : test Java contre le script Python sur des matchs inventés, rejeu unique des vrais matchs pendant Vérifier,
  aucune donnée de production dans le dépôt (Q12 bis).
- Docker démarré pour Implémenter et Vérifier ; suppression réelle dans la checklist de l'utilisateur (Q15).
- Contrat d'API conservé : aucune coordination avec kicker-app.

## Glossaire

- **Chance de victoire** : définition changée (estimée d'après les écarts de buts des matchs précédents, distincte du
  résultat attendu de l'ELO) (Q1, Q18).
- **Force** (`strength`) : ajoutée (Q2).
- **Score** : l'autre score peut être négatif, jusqu'à −10 (précision donnée en Q13).
- **Recalcul de l'ELO** : recalcule aussi la chance de victoire de tous les matchs (Q16).
