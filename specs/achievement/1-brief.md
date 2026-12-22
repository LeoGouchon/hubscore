# Brief : Succès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `feat/achievement`
- **Date** : 2026-12-09 (premier cadrage validé le 2026-11-30, repris avec les personas : `cadrage/tours.md`)
- **Révision** : 2026-12-11, PO seul, après la vérification : le vice-champion et le troisième de saison deviennent
  le **top 2** et le **top 3 de saison** (finir 2e ou mieux, 3e ou mieux), avec des seuils relevés. Voir
  « Décisions ».
- **Révision** : 2026-12-13, PO seul, après la seconde vérification, à la demande de kicker-app : chaque niveau de
  succès porte la **part des joueurs** qui l'ont obtenu (`unlockedRatio`). Voir « Décisions ».

## Besoin

Les joueurs n'ont aujourd'hui que l'ELO et le classement pour mesurer leur parcours. On veut des **succès** : des
objectifs à seuils fixes (jamais des pourcentages), découpés en **niveaux de succès**, obtenus automatiquement à
partir des matchs (gagner des matchs, finir sur le podium d'une saison…). Un succès obtenu ne se perd pas en jouant.

Cette branche pose la **mécanique générique** des succès et sept premiers succès, qui servent d'exemple et de
structure : les succès suivants arriveront chacun sur leur propre branche et n'ajouteront qu'une règle et ses tests.
C'est résolu quand kicker-app peut afficher, pour n'importe quel joueur, tout le catalogue avec ses niveaux obtenus,
leurs dates et sa progression vers le seuil suivant, et quand ajouter un succès ne touche plus à la mécanique.

## Solution retenue

- Un catalogue de succès défini dans le code ([ADR 0008](../../docs/decisions/0008-succes.md)). Pour chaque joueur
  et chaque succès, la base garde les niveaux obtenus avec leur date d'obtention et la **valeur actuelle** (37
  victoires, 4 titres de champion) : la lecture ne recalcule rien.
- Toute écriture de match passe par un **point d'entrée unique** (la façade du recalcul de l'ELO), qui enchaîne les
  données dérivées : ELO global, ELO saisonnier, succès, rafraîchissement de la vue. Dans cette branche, la création
  d'un match y passe aussi, comme la suppression et le recalcul (dette P2 soldée).
- Attribution automatique :
    - **après chaque match enregistré** (connecté ou par code d'accès) : les joueurs du match ;
    - **à la fin de chaque saison** : une tâche planifiée toutes les heures réévalue le podium de la dernière saison
      terminée (valeur et niveaux de ses joueurs classés). Le podium est donc attribué au plus une heure après la
      frontière, même si personne n'a joué ; relancer un passage ne change rien ;
    - **après chaque correction de l'historique** (suppression d'un match, recalcul de l'ELO) : **tous les joueurs**,
      comme au rattrapage, dans la même transaction que la correction ;
    - **au déploiement** (à chaque démarrage de l'API) : rattrapage de tout l'historique.
- Un endpoint public de lecture : `GET /api/v1/kicker/players/{playerId}/achievements`, qui renvoie tout le catalogue
  pour ce joueur, avec ses niveaux obtenus et sa progression, et pour chaque niveau la **part des joueurs** qui l'ont
  obtenu (révision du 2026-12-13), calculée à la lecture.

## Rôles et accès

| Rôle | Voit | Peut faire (directement ou par effet) | Est refusé |
| ---- | ---- | ------------------------------------- | ---------- |
| Anonyme | les succès de tout joueur | avec un code d'accès actif : enregistrer un match, ce qui évalue les joueurs de ce match | toute écriture sur les succès ; enregistrer un match sans code valide (`401`, existant) |
| `USER`, `MODERATOR` | les succès de tout joueur | enregistrer un match (même sans y jouer), avec le même effet | supprimer un match, recalculer l'ELO (`ADMIN`, existant) ; toute écriture sur les succès |
| `ADMIN` | les succès de tout joueur | supprimer un match ou recalculer l'ELO, ce qui réévalue **tous** les joueurs (le recalcul sert de rattrapage à la demande) | attribuer ou retirer un succès à la main (aucun endpoint) |
| Serveur, sans requête | — | passage horaire du podium ; rattrapage au démarrage | — |

- Aucun endpoint d'écriture : personne n'attribue ni ne retire un succès à la main. La lecture n'écrit jamais rien.
- Le travail coûteux (réévaluer tous les joueurs) n'est déclenché que par un `ADMIN` ou par le serveur, jamais par une
  requête anonyme.
- Un joueur sans compte a ses succès comme les autres : ils dépendent du joueur, pas de l'utilisateur.

## Scénarios

1. En tant que joueur, je veux voir sur ma fiche les succès que j'ai obtenus, à quel niveau et depuis quand, afin de
   mesurer mon parcours.
2. En tant que joueur, je veux voir ma valeur actuelle face au prochain seuil (37 victoires sur 50), afin de savoir
   ce qu'il me reste à faire.
3. En tant que joueur, je veux qu'un niveau franchi par le match que je viens d'enregistrer (connecté ou par code
   d'accès) apparaisse aussitôt.
4. En tant que champion d'une saison, je veux recevoir mon succès dès le début de la saison suivante (au plus une
   heure après la frontière), même si personne n'a encore joué ; il est daté de la frontière.
5. En tant que joueur qui finit une saison dans le top 2 ou le top 3, je veux que cette saison compte même si je l'ai
   gagnée, afin que chaque bonne saison fasse avancer tous les succès de saison qu'elle mérite.
6. En tant que joueur ancien, je veux retrouver dès la mise en production les succès mérités par mon historique,
   datés du moment où je les ai obtenus.
7. En tant que visiteur, connecté ou non, je veux voir les succès de n'importe quel joueur, afin de comparer les
   parcours.
8. En tant qu'admin, je veux qu'une suppression de match laisse des succès justes pour tous les joueurs, y compris
   ceux qui n'étaient pas dans ce match, sans attendre un déploiement.
9. En tant que joueur ou visiteur, je veux voir pour chaque niveau d'un succès la part des joueurs qui l'ont obtenu
   (« 12 % des joueurs »), afin de savoir si ce niveau est courant ou difficile à atteindre.

## Données et contrats

**Catalogue de cette branche** (ordre du catalogue = ordre de la réponse ; seuils provisoires, non calés sur la
production, réajustables par un déploiement) :

| Code | Succès | Valeur mesurée | Niveaux (seuils) |
| ---- | ------ | -------------- | ---------------- |
| `MATCHES_PLAYED` | Matchs joués | matchs joués | 10, 50, 100, 250, 500, 1000, 1500, 2000, 5000 |
| `WINS` | Victoires | matchs gagnés | 10, 25, 50, 100, 250, 500, 1000 |
| `DISTINCT_PARTNERS` | Partenaires différents | partenaires distincts | 3, 5, 10, 15, 20, 30 |
| `ELO_PEAK` | Sommet d'ELO | sommet d'ELO | 1550, 1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500 |
| `SEASON_CHAMPION` | Champion de saison | saisons terminées à la 1re place | 1, 2, 3, 5, 8 |
| `SEASON_TOP_TWO` | Top 2 de saison | saisons terminées à la 2e place ou mieux | 1, 3, 5, 8, 12 |
| `SEASON_TOP_THREE` | Top 3 de saison | saisons terminées à la 3e place ou mieux | 1, 3, 5, 10, 15 |

Les codes `SEASON_RUNNER_UP` et `SEASON_THIRD` du premier cadrage n'existent plus (révision du 2026-12-11). Ils
n'ont jamais été en production et kicker-app n'a encore aucun code pour les succès : le renommage ne casse rien.

**Endpoint** (à créer, contrat convenu pour kicker-app, qui n'a encore aucun code pour les succès) :
`GET /api/v1/kicker/players/{playerId}/achievements`, public, sans pagination (le catalogue grandit par déploiement,
pas avec les données).

```json
[
  {
    "code": "WINS",
    "level": 2,
    "currentValue": 37,
    "levels": [
      { "level": 1, "threshold": 10, "unlockedAt": "2025-03-04T12:31:00Z", "unlockedRatio": 0.6071428571428571 },
      { "level": 2, "threshold": 25, "unlockedAt": "2025-06-18T17:02:00Z", "unlockedRatio": 0.42857142857142855 },
      { "level": 3, "threshold": 50, "unlockedAt": null, "unlockedRatio": 0.35714285714285715 }
    ]
  }
]
```

- `code` : nom de constante stable. Les branches suivantes **ajouteront des codes** : kicker-app ignore un code
  qu'il ne connaît pas. Libellés et icônes sont gérés par kicker-app.
- `level` : niveau de succès atteint, `0` si aucun.
- `currentValue` : valeur actuelle du joueur pour ce succès, enregistrée à sa dernière évaluation ; pour le Sommet
  d'ELO, `null` avant son 10e match.
- `levels` : tous les niveaux du succès, dans l'ordre, avec leur seuil et leur date d'obtention (`null` si non
  obtenu).
- `unlockedAt` : instant ISO 8601 en UTC (`docs/conventions/api-design.md`).
- `unlockedRatio` (révision du 2026-12-13) : **part des joueurs** qui ont obtenu ce niveau, nombre entre `0` et `1`,
  non arrondi : kicker-app le formate (« 61 % des joueurs »). Jamais `null`. Elle ne dépend pas du joueur consulté :
  le même niveau porte la même part sur la fiche de tous les joueurs. Le champ est **ajouté** : rien n'est retiré ni
  renommé, et kicker-app, qui ignore les champs inconnus, ne casse pas.

**Contrats existants** : création de match (connecté ou par code), suppression et recalcul de l'ELO gardent leur
corps et leurs statuts ; seule la durée d'une correction augmente. Seul changement visible : un paramètre mal typé
(UUID mal formé, sur tout endpoint) renvoie un `400` au format commun avec un message générique, sans nom de classe
ni valeur saisie ; le statut ne change pas.

**Données** :

- lit les matchs (joueurs, équipes, scores, date), l'ELO global après chaque match et l'ELO saisonnier pour le
  classement des saisons terminées ;
- écrit de nouvelles tables **génériques**, sans colonne propre à un succès (migration Flyway) : niveaux obtenus avec
  leur date, valeur actuelle par joueur et par succès. Un nouveau succès n'exige aucune migration ;
- rien à migrer : les tables naissent vides, le premier rattrapage les remplit ;
- aucun effet sur l'ELO, les classements, les statistiques ni la vue matérialisée. Les succès ne lisent pas la vue,
  périmée pendant une correction : le podium a sa propre règle de classement de saison, comparée au classement
  affiché par un test PostgreSQL.

## Règles métier et cas limites

- **Seuil atteint** : une valeur égale au seuil suffit (le 10e match donne le niveau 1 de Matchs joués).
- **Matchs pris en compte** : tous, en 1 contre 1 comme en 2 contre 2, y compris ceux enregistrés par code d'accès.
- **Matchs joués / Victoires** : niveau daté du match qui a franchi le seuil (le 10e match, la 10e victoire…).
- **Partenaires différents** : un partenaire compte dès un match joué ensemble en 2 contre 2, gagné ou perdu ; un
  1 contre 1 n'en ajoute aucun ; un partenaire retrouvé ne compte qu'une fois. Niveau daté du match qui apporte le
  Ne partenaire distinct. Même définition que les partenaires de la fiche joueur.
- **Sommet d'ELO** : ELO **global** uniquement, compté à partir de l'ELO après le 10e match du joueur ; valeur
  absente avant. Niveau daté du premier match, à partir du 10e, où l'ELO après match atteint le seuil (le 10e match
  lui-même si le seuil était déjà dépassé). La valeur est le sommet, pas l'ELO actuel : elle ne baisse jamais en
  jouant. Un ELO atteint avant le 10e match ne compte pas, même si la courbe d'ELO de la fiche le montre (à expliquer
  côté kicker-app).
- **Podium de saison** :
    - même calcul que le classement de saison affiché : joueurs avec au moins 10 matchs dans la saison, triés par
      ELO saisonnier de fin de saison ; des ex æquo partagent la place et les places suivantes sont sautées (1, 1, 3 :
      deux champions, pas de vice-champion ; 1, 2, 2, 4 : deux vice-champions, pas de troisième) ;
    - **champion de saison** : place 1 ; **top 2 de saison** : place 1 ou 2 ; **top 3 de saison** : place 1, 2 ou 3.
      Une même saison fait donc avancer plusieurs succès : un champion avance les trois, un vice-champion le top 2
      et le top 3, un troisième le top 3 seul. Avec les ex æquo : 1, 1, 3 → les deux champions comptent pour les
      trois succès, le 3e pour le top 3 seul ; 1, 2, 2, 4 → le champion et les deux 2es comptent pour le top 2 et le
      top 3, le 4e pour rien ;
    - moins de 3 joueurs classés : seules les places existantes sont attribuées ; saison sans joueur classé : rien ;
    - la saison en cours ne compte jamais ; une saison terminée compte dès la frontière du calcul de saison, qui est
      aussi la date d'obtention. À cause de la dette de fuseau connue (`docs/tech-debt.md`), cette frontière tombe
      aujourd'hui à 0 h UTC le 1er jour du trimestre suivant (1 h ou 2 h à Paris). On ne la corrige pas ici : un
      match enregistré juste après minuit à Paris compte encore pour la saison qui se termine, comme dans le
      classement affiché. Le passage horaire juge la fin de saison avec cette même frontière ; quand la dette sera
      corrigée, elle passera d'elle-même à 0 h `Europe/Paris` ;
    - la valeur est le nombre de saisons terminées à cette place ou mieux : un 4e titre fait passer la valeur du
      champion de 3 à 4 sans nouveau niveau. Le niveau n du top 2 (ou du top 3) est daté de la fin de la saison qui
      apporte la valeur égale à son seuil.
- **Plusieurs niveaux à la fois** (rattrapage, gros écart d'ELO) : chaque niveau garde sa propre date.
- **Niveau maximal atteint** : tous les niveaux sont datés ; la valeur continue de croître.
- **Jouer ne retire jamais un succès** : une série finie, un ELO qui redescend, une saison passée, un joueur devenu
  inactif gardent leur succès. Un match prend toujours la date de son enregistrement : un nouveau match ne peut ni
  redater un niveau ni changer le podium d'une saison terminée.
- **Évaluer un joueur**, c'est recalculer ses succès sur tout son historique et aligner la base : ajouter, retirer
  ou redater des niveaux, mettre à jour la valeur actuelle.
- **Correction de l'historique** (suppression d'un match, recalcul complet de l'ELO) :
    - **tous les joueurs** sont réévalués sur l'historique corrigé : l'ELO se propage d'un match à l'autre, donc un
      joueur absent du match supprimé peut perdre un niveau (Sommet d'ELO, podium d'une saison terminée) ;
    - un niveau qui n'est plus mérité est retiré (un joueur revenu à 99 matchs perd le niveau 100), les dates sont
      recalculées ;
    - **tout ou rien** : si la réévaluation échoue, la suppression ou le recalcul est annulé, l'admin reçoit une
      erreur et réessaie ;
    - un recalcul de l'ELO sans changement d'historique sert de rattrapage à la demande et ne change rien.
- **Changement du catalogue** (au déploiement) : le rattrapage aligne la base : un nouveau succès est attribué avec
  ses dates historiques, un seuil modifié est réaligné (un seuil relevé peut retirer un niveau), un succès retiré
  disparaît. Relancer le rattrapage ne change rien.
- **Échec d'une attribution automatique** : rien n'est bloqué. Le match reste enregistré (`201`), l'API démarre,
  l'erreur est journalisée avec les seuls identifiants. L'écart se répare au prochain déclenchement : pour les succès
  d'un joueur, son prochain match ; pour un podium, le passage horaire suivant ; dans tous les cas, un recalcul de
  l'ELO par un admin ou le prochain démarrage. Vaut aussi pour deux enregistrements simultanés d'un même joueur.
- **Écritures concurrentes** : les écritures de succès attendent la fin d'une correction en cours, comme les
  écritures de match aujourd'hui.
- **Joueur sans match** : tout le catalogue au niveau 0, valeur 0 (absente pour le Sommet d'ELO).
- **Part des joueurs d'un niveau** (révision du 2026-12-13) :
    - numérateur : les joueurs qui ont obtenu ce niveau ; dénominateur : les joueurs qui ont joué **au moins un match**,
      sur tout l'historique, actifs ou non, toutes teams confondues (comme le classement). Un joueur sans match ne
      compte pas : il ne peut rien obtenir et ferait baisser toutes les parts ;
    - tout niveau obtenu suppose au moins un match : la part reste entre `0` et `1`. Obtenir le niveau n suppose
      d'avoir les niveaux 1 à n-1, donc la part ne monte jamais d'un niveau au suivant ;
    - niveau que personne n'a obtenu : `0` ; base sans aucun match (dénominateur nul) : `0` aussi, jamais `null` ;
    - le joueur consulté compte comme les autres ; un joueur sans match consulte les mêmes parts que les autres ;
    - calculée **à chaque lecture** à partir des niveaux enregistrés, sans rien stocker : elle suit aussitôt un match,
      une correction de l'historique ou le rattrapage. Un joueur dont tous les matchs sont supprimés sort du
      dénominateur ;
    - aucun effet sur l'évaluation des succès, l'ELO, les classements ni la vue matérialisée.
- **Joueur supprimé** : un joueur qui a des matchs ne peut pas être supprimé ; un joueur sans match n'a aucun succès.
- **Modèle de confiance** : tout utilisateur connecté et tout porteur d'un code d'accès actif peut enregistrer des
  matchs pour n'importe quels joueurs, donc leur faire obtenir des succès, comme c'est déjà le cas pour l'ELO. Le
  remède reste la suppression des faux matchs par un `ADMIN` (qui retire les niveaux) et la révocation du code.

## États et erreurs

- **Succès** : `200`, tout le catalogue dans l'ordre du catalogue, niveaux dans l'ordre.
- **Vide** : joueur sans match → `200`, tout le catalogue, `level` à `0`, `currentValue` à `0` (`null` pour le
  Sommet d'ELO), aucun `unlockedAt`. Joueur de 1 à 9 matchs : Sommet d'ELO à `null`. Dans les deux cas, chaque
  niveau porte la part des joueurs qui l'ont obtenu ; base sans aucun match : `unlockedRatio` à `0` partout.
- **Erreur** :
    - joueur inconnu → `404` au format `ApiErrorResponseDTO`, par une exception nommée ;
    - identifiant mal formé → `400` au format commun, message générique (« Invalid value for parameter
      'playerId' »), sans nom de classe ni valeur saisie ;
    - aucun droit refusé possible sur la lecture (publique) ;
    - échec de l'évaluation après un match : n'apparaît jamais dans la réponse (`201` et corps inchangés) ;
    - échec d'un passage horaire ou du rattrapage : journalisé, rien n'est renvoyé à personne, l'API démarre ;
    - échec de la réévaluation pendant une correction : toute la correction est annulée et l'admin reçoit une erreur
      (aujourd'hui `400` avec le message brut, dette P1 existante, hors périmètre).

## Tests

Selon la règle du profil, avec ces précisions :

- un test unitaire par règle de succès, avec les cas limites ci-dessus (seuil exact, plusieurs niveaux d'un coup,
  ex æquo, moins de 3 classés, saison sans classé, joueur à 9 matchs dans la saison, saison en cours exclue, ELO
  avant le 10e match ignoré, 1 contre 1 sans partenaire, 4e titre sans nouveau niveau) ; pour le top 2 et le top 3 :
  un champion compte pour les deux, un vice-champion pour les deux, un troisième pour le top 3 seul, ex æquo 1, 1, 3
  et 1, 2, 2, 4, seuils relevés (valeur 2 → niveau 1, valeur 3 → niveau 2) ;
- la fin de saison et la tâche horaire se testent avec une horloge fixée ; les tests de frontière ne supposent pas le
  fuseau de la machine (Paris en local, UTC en CI et en production) ;
- un test unitaire du service d'évaluation : ajout, retrait, dates et valeur actuelle recalculées, idempotence,
  joueurs évalués selon le déclencheur ;
- un test de chaque déclencheur, tous par le point d'entrée unique : enregistrement (par compte et par code),
  suppression, recalcul, passage horaire, rattrapage au démarrage ;
- un test d'intégration PostgreSQL (contexte complet) où l'évaluation échoue : après une création, le match et son
  ELO sont en base et la réponse est normale ; après une suppression, le match est toujours là ;
- un test PostgreSQL qui compare la règle du podium au classement de saison affiché (ex æquo, joueurs à 9 et 10
  matchs, saison sans classé) ; un test PostgreSQL pour chaque autre requête native, la migration et le rattrapage ;
- non-régression de l'ELO : l'ELO d'un match créé par le point d'entrée unique est identique à celui du recalcul
  complet ; les tests existants de la création et de l'ELO restent verts ;
- un test avec une règle fictive, ajoutée au catalogue dans le test seul : évaluée, enregistrée sur PostgreSQL sans
  migration, renvoyée par l'endpoint ;
- la tâche horaire et le rattrapage au démarrage ne perturbent pas les tests qui démarrent toute l'application ;
- un test MockMvc de l'endpoint **avec les filtres de sécurité actifs** : requête anonyme → `200` et forme de la
  réponse, `404` au format commun, `400` au message générique ;
- révision du 2026-12-13, part des joueurs : test unitaire (part juste, niveau que personne n'a → `0`, aucun joueur
  avec match → `0`, même part pour un joueur sans match), test PostgreSQL des deux comptages (joueurs avec au moins un
  match, joueurs par succès et par niveau), `unlockedRatio` vérifié dans le test MockMvc et dans le test de bout en
  bout à règle fictive.

## Critères d'acceptation

- [ ] `GET /api/v1/kicker/players/{playerId}/achievements` répond `200` sans jeton, avec les 7 succès dans l'ordre et
      la forme décrite ; `404` pour un joueur inconnu ; `400` au message générique pour un identifiant mal formé :
      prouvé par le test MockMvc (filtres actifs) et le test du service, puis `curl` sur `make dev` (joueur du seed,
      UUID inconnu, `abc`) ; moyens : Docker, aucun jeton.
- [ ] Un joueur sans match reçoit tout le catalogue au niveau 0, sans date : prouvé par test unitaire et `curl` sur un
      joueur du seed sans match (Colin Dalaska) ; moyens : aucun jeton.
- [ ] Après l'enregistrement d'un match qui franchit un seuil (connecté ou par code d'accès), le niveau et la valeur
      actuelle apparaissent aussitôt, le niveau daté de ce match : prouvé par les tests des règles et du
      déclenchement, puis `POST /api/v1/kicker/matches/public` avec le code `PUBLIC` du seed pour Niki Lauda (9
      matchs) et `GET` (Matchs joués au niveau 1, valeur 10, daté du match) ; moyens : aucun jeton. Le chemin
      connecté passe par le même code : test, et checklist de l'utilisateur s'il veut le voir (jeton `USER`).
- [ ] Un échec de l'évaluation après un match ne fait ni perdre le match ni échouer la requête ; l'écart se répare au
      prochain déclenchement : prouvé par le test d'intégration PostgreSQL à évaluation en échec et un test de
      réparation ; moyens : Docker.
- [ ] La suppression d'un match réévalue tous les joueurs : un niveau qui n'est plus mérité est retiré, y compris pour
      un joueur absent du match, et les dates suivent l'historique corrigé ; si la réévaluation échoue, rien n'est
      supprimé : prouvé par les tests du service et du déclenchement et le test d'intégration PostgreSQL ; en
      conditions réelles `DELETE` puis `GET` avec un jeton `ADMIN` fourni par l'utilisateur, sinon checklist de
      l'utilisateur ; moyens : identity server de dev, compte admin du seed.
- [ ] À la fin d'une saison, son podium (ex æquo compris) obtient son succès au plus une heure après la frontière,
      daté de la frontière ; la saison en cours n'est jamais comptée : prouvé par les tests à horloge fixée et le
      test qui compare la règle au classement affiché ; en conditions réelles, après `make rebuild`, podiums du seed
      comparés à `GET /api/v1/kicker/stats/season/{year}/{quarter}` (T1 2026 aucun classé, relevé corrigé par la
      vérification ; T2 et T3 podium complet, rien pour le T4 en cours, dates au 1er jour du trimestre suivant à
      `00:00:00Z`) ; checklist de l'utilisateur : en production, podium du T4 2026 présent le 1er janvier 2027 après
      1 h UTC, si la feature est déployée avant ; moyens : Docker, accès à la production pour la checklist.
- [ ] Le top 2 et le top 3 de saison comptent les saisons terminées à la place 2 ou mieux, 3 ou mieux, ex æquo
      compris, avec les seuils 1, 3, 5, 8, 12 et 1, 3, 5, 10, 15 : prouvé par les tests de règle (cas limites de la
      section Tests) ; en conditions réelles, après `make rebuild`, `GET` des joueurs des podiums du seed (T2 2026
      Hamilton, Zidane, Rabiot ; T3 2026 Zidane, Sarkozy, Hamilton et Rabiot ex æquo 3e) : top 2 → Hamilton 1,
      Zidane 2, Sarkozy 1, Rabiot 0 ; top 3 → Hamilton 2, Zidane 2, Rabiot 2, Sarkozy 1 ; tous au niveau 1 si la
      valeur est 1 ou 2, daté de la fin de leur première saison comptée (`2026-07-01T00:00:00Z` ou
      `2026-10-01T00:00:00Z`) ; moyens : Docker, aucun jeton.
- [ ] Après la révision, plus aucune trace des anciens codes : la réponse de l'endpoint ne contient ni
      `SEASON_RUNNER_UP` ni `SEASON_THIRD`, et le rattrapage au démarrage retire leurs lignes d'une base qui les
      contenait (celle de `make dev` avant la révision) : prouvé par le test du service (code retiré du catalogue),
      puis en conditions réelles par un redémarrage de l'API sur la base existante et une requête en base ; moyens :
      Docker.
- [ ] Chaque niveau porte `unlockedRatio`, la part des joueurs avec au moins un match qui l'ont obtenu, entre `0` et
      `1`, non arrondie, `0` si personne ne l'a ou si aucun joueur n'a de match, identique quel que soit le joueur
      consulté ; aucun champ existant ne change : prouvé par le test unitaire du service, le test PostgreSQL des
      comptages, le test MockMvc et le test de bout en bout ; en conditions réelles, après reconstruction de l'API
      **sans effacer la base** (`docker compose -p hubscore-feat-achievement up -d --build backend`), `GET` du joueur
      `962948a8-608e-4854-bacb-38bce5b51811` et d'un joueur sans match, parts comparées à un comptage SQL sur la
      base ; moyens : Docker, aucun jeton.
- [ ] Le Sommet d'ELO ignore l'ELO des 9 premiers matchs : prouvé par test unitaire, et par le `GET` de Niki Lauda
      avant (`null`) et après son 10e match (valeur) ; moyens : aucun jeton.
- [ ] Au déploiement, l'historique produit les succès mérités avec leurs dates historiques ; un second rattrapage ne
      change rien ; un seuil modifié est réaligné ; un rattrapage en échec n'empêche pas l'API de démarrer : prouvé
      par le test du service (idempotence, catalogue de test au seuil modifié), le test PostgreSQL et un test du
      démarrage en échec ; en conditions réelles `make rebuild`, `GET` de joueurs du seed, redémarrage de l'API et
      comparaison des réponses et des lignes en base ; moyens : Docker.
- [ ] Ajouter un succès revient à ajouter une règle et ses tests, sans migration ni changement de la mécanique :
      prouvé par le test à règle fictive ; moyens : Docker.
- [ ] Aucun endpoint n'écrit de succès : prouvé par relecture du diff (aucune route d'écriture ajoutée) ; moyens :
      aucun.
- [ ] L'ELO et le contrat des endpoints existants sont inchangés alors que la création passe par le point d'entrée
      unique : prouvé par les tests existants et le test « ELO à la création = ELO du recalcul » ; en conditions
      réelles, l'ELO d'un match enregistré par code d'accès est identique avant et après un redémarrage (le profil
      `dev` recalcule tout l'ELO) ; moyens : Docker, aucun jeton.
- [ ] `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur, **Docker démarré** (aucun test PostgreSQL ignoré), et CI
      de la PR verte ; moyens : Docker.
- [ ] Documentation à jour : endpoint (`docs/architecture/api.md`), mécanique des succès (`docs/architecture/`),
      ADR 0008, glossaire, dette technique (création hors façade et `@EnableScheduling` sans tâche retirés, erreurs de
      Spring MVC en partie traitées) et les sections « État » qui citent la création hors façade : prouvé par la
      relecture du diff de `docs/` à la vérification ; moyens : aucun.

## Hors périmètre

- Les autres succès : fanny infligée ou subie, victoire au finish, adversaires différents, duo fidèle, exploit,
  série de victoires, saisons classées, succès sur l'ELO saisonnier (branches suivantes).
- Une notification « succès obtenu » dans la réponse de création d'un match (le contrat `POST` reste inchangé).
- L'intégration dans kicker-app (libellés, icônes, écran) : autre dépôt.
- Le catalogue administrable, l'attribution ou le retrait manuel par un admin.
- Le niveau de compte.
- Toute autre lecture que celle d'un joueur : qui a obtenu un succès, total ou classement des succès. La part des
  joueurs par niveau est entrée dans le périmètre à la révision du 2026-12-13, dans la lecture d'un joueur ; une
  part par team ou parmi les seuls joueurs actifs reste hors périmètre.
- Masquer ses succès (les données sources sont déjà publiques) ; limiter qui peut enregistrer un match.
- La correction du fuseau du calcul de saison (dette existante).
- Le filet général « inattendu → `500` générique » et le `403` d'un refus de `@PreAuthorize` (dette P1 existante).
- Le calage des seuils sur les données de production.

## Décisions

- Termes « Succès » et « Niveau de succès » : « niveau » seul est réservé à un futur niveau de compte.
- Règles dans le code, niveaux obtenus et valeur actuelle en base, réévalués quand l'historique change :
  [ADR 0008](../../docs/decisions/0008-succes.md), complété pendant cette reprise (valeur actuelle, réévaluation
  après correction, point d'entrée unique).
- Rétroactivité : l'historique existant donne ses succès, datés du moment de l'obtention.
- Un succès exprime « la condition a été remplie à un moment de l'historique » : jouer ne le retire pas ; une
  correction ou un changement du catalogue peut le retirer, podium d'une saison terminée compris.
- Podium = classement de saison affiché, ex æquo récompensés, calculé sans la vue matérialisée (test de comparaison).
- Fin de saison : une tâche planifiée toutes les heures (la première du projet) réévalue à chaque passage le podium
  de la dernière saison terminée, sans donnée de suivi en plus ; un podium manqué se répare au passage suivant.
- **Écart accepté** : la fin de saison et la date d'obtention du podium suivent la frontière du calcul de saison
  existant (aujourd'hui 0 h UTC), et non 0 h `Europe/Paris` comme le demande la convention pour le nouveau code. Un
  podium attribué ne peut ainsi pas changer à cause du décalage de fuseau. La phase Vérifier le reporte dans
  `docs/tech-debt.md` avec la dette de fuseau.
- Point d'entrée unique de toute écriture de match : la création passe par la façade dans cette branche (dette P2
  soldée), plutôt qu'un second point de déclenchement (convention).
- Après une correction, tous les joueurs sont réévalués, dans la même transaction que la correction (tout ou rien).
- Un échec d'attribution automatique ne bloque ni l'enregistrement d'un match ni le démarrage de l'API ; il se répare
  au prochain déclenchement.
- Un paramètre mal typé renvoie un `400` au message générique, pour tous les endpoints (convention : aucun détail
  interne dans une réponse) ; le filet général reste une dette P1.
- Preuves : tests à horloge fixée et podiums du seed pour la fin de saison ; test à règle fictive pour « ajouter un
  succès = une règle ».
- Un seul endpoint public par joueur, qui renvoie tout le catalogue ; libellés et icônes côté kicker-app.
- Cette branche dépasse ~400 lignes : accepté, elle pose la structure des succès suivants.
- Seuils provisoires, réajustables par déploiement.
- **Révision du 2026-12-11** (PO seul, après une vérification validée) :
    - le vice-champion (`SEASON_RUNNER_UP`) et le troisième de saison (`SEASON_THIRD`) deviennent le **top 2 de
      saison** (`SEASON_TOP_TWO`, 2e place ou mieux) et le **top 3 de saison** (`SEASON_TOP_THREE`, 3e place ou
      mieux) ; le champion de saison ne change pas. Les codes sont renommés plutôt que gardés, pour que le code dise
      la règle ; « podium de saison » n'est pas repris comme nom de succès, il désigne déjà les trois places ;
    - seuils relevés, la valeur montant plus vite qu'à place exacte : top 2 `1, 3, 5, 8, 12`, top 3
      `1, 3, 5, 10, 15` ; le premier passage dans le top reste récompensé ;
    - changement mené sur cette branche, feature rouverte, plutôt que dans une feature après le merge : rien n'est en
      production ni poussé, et kicker-app n'a pas commencé ; plus tard, le renommage aurait été une rupture de
      contrat.
- **Révision du 2026-12-13** (PO seul, demande de kicker-app : « le % de joueurs ayant débloqué chaque palier ») :
    - dénominateur : les joueurs avec au moins un match, sur tout l'historique (Q1). Écartés : tous les joueurs (un
      joueur sans match fait baisser toutes les parts sans pouvoir rien obtenir) et les joueurs actifs sur 90 jours
      (la part changerait chaque jour sans match, et il faudrait aussi restreindre le numérateur) ;
    - contrat : un champ `unlockedRatio` ajouté à chaque niveau, ratio entre 0 et 1 non arrondi, formaté par
      kicker-app (Q2). Écartés : un pourcentage arrondi par le backend, des compteurs (`playerCount` aurait été répété
      dans chaque niveau, la réponse n'ayant pas d'objet racine) ;
    - dénominateur nul : `0`, jamais `null` (Q3) ;
    - calcul à chaque lecture, deux comptages groupés, sans stockage ni migration (Q4) : moins d'une milliseconde sur
      la base de dev (196 niveaux obtenus), la valeur est toujours à jour ;
    - périmètre : tous les joueurs, toutes teams confondues, comme le classement (Q5) ;
    - mené sur cette branche, comme la révision précédente : rien n'est poussé ni en production, et le champ est un
      ajout sans rupture pour kicker-app.

## Glossaire

- Ajoutés au premier cadrage : **Succès**, **Niveau de succès**, **Podium de saison** (champion de saison,
  vice-champion), **Sommet d'ELO**.
- Modifiés pendant cette reprise : **Succès** (retiré seulement s'il n'est plus mérité, après une correction de
  l'historique ou un changement du catalogue), **Niveau de succès** (défini sans « palier », 0 si aucun), **Podium de
  saison** (**troisième de saison** ajouté).
- Révision du 2026-12-11 : **Top 2 de saison** et **top 3 de saison** ajoutés ; **Podium de saison** ne porte plus
  que le code du champion : vice-champion et troisième de saison restent des places, plus des succès. kicker-app, qui
  n'a pas encore ces termes, les reprendra dans sa feature des succès.
- Révision du 2026-12-13 : **Part des joueurs** (d'un niveau de succès) ajoutée, pour fixer son dénominateur (les
  joueurs avec au moins un match) ; « rareté » est à éviter pour ce chiffre, kicker-app l'emploie déjà pour la couleur
  liée au numéro du niveau (Q6).
