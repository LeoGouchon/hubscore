# Succès

Comment les succès d'un joueur sont mesurés sur son historique, enregistrés avec leurs dates, et réévalués à chaque
écriture de match, à la fin d'une saison et au démarrage. Le pourquoi est dans
[l'ADR 0008](../decisions/0008-succes.md), le vocabulaire dans le [glossaire](../glossary.md#succès).

## Fichiers clés

- `kicker_match_service/service/achievement/` : contrat `AchievementRule`, catalogue `AchievementCatalog`, types de
  l'historique (`PlayerHistory`, `PlayedMatch`, `PodiumFinish`), progression (`AchievementProgress`,
  `AchievementStep`), part des joueurs par niveau (`AchievementUnlockRatios`) et une classe
  `<Succès>AchievementRule` par succès.
- `kicker_match_service/service/impl/KickerAchievementEvaluationServiceDefault.java` : évaluer et aligner la base.
- `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java` : la façade qui déclenche
  l'évaluation à chaque écriture de match.
- `kicker_match_service/scheduling/KickerAchievementScheduler.java` : rattrapage au démarrage, passage horaire.
- `kicker_match_service/entity/KickerPlayerAchievements.java` : valeur actuelle et niveaux datés d'un succès.
- `kicker_match_service/repository/KickerEloRepository.java` (`findMatchHistoryByPlayerIdIn`, `findAllMatchHistory`)
  et `KickerEloSeasonalRepository.java` (`findSeasonPodiums`) : les lectures de l'historique.
- `src/main/resources/db/migration/V21__create_kicker_player_achievements.sql` : les deux tables.

## Catalogue et règles

Un succès est une règle du code : un bean `@Component` qui implémente `AchievementRule` et porte un `@Order`, sa place
dans le catalogue (et dans la réponse de l'API). `AchievementCatalog` reçoit toutes les règles, les trie et refuse de
démarrer si deux règles ont le même code ou si des seuils ne sont pas strictement croissants.

| Code | `@Order` | Valeur mesurée | Seuils |
| --- | --- | --- | --- |
| `MATCHES_PLAYED` | 10 | matchs joués | 10, 50, 100, 250, 500, 1000, 1500, 2000, 5000 |
| `WINS` | 20 | matchs gagnés | 10, 25, 50, 100, 250, 500, 1000 |
| `DISTINCT_PARTNERS` | 30 | partenaires distincts en 2 contre 2 | 3, 5, 10, 15, 20, 30 |
| `ELO_PEAK` | 40 | sommet de l'ELO global, à partir du 10e match | 1550, 1600, 1700 … 2500 |
| `SEASON_CHAMPION` | 50 | saisons terminées à la 1re place | 1, 2, 3, 5, 8 |
| `SEASON_TOP_TWO` | 60 | saisons terminées à la 2e place ou mieux | 1, 3, 5, 8, 12 |
| `SEASON_TOP_THREE` | 70 | saisons terminées à la 3e place ou mieux | 1, 3, 5, 10, 15 |

Une règle mesure l'**historique complet** d'un joueur (`PlayerHistory` : ses matchs dans l'ordre chronologique et ses
podiums de saisons terminées) et renvoie une `AchievementProgress` :

1. la **valeur actuelle** (`null` tant qu'elle n'existe pas : Sommet d'ELO avant le 10e match) ;
2. les **pas** de la valeur, datés et non décroissants (le 10e match, la 3e victoire, un nouveau sommet d'ELO) ;
3. la mécanique commune en déduit les **niveaux** : le niveau n est daté du premier pas dont la valeur atteint le
   n-ième seuil (une valeur égale au seuil suffit). Un gros écart peut dater deux niveaux du même pas.

Une règle ne connaît ni la base ni le temps présent : elle se teste sur un historique en mémoire
(`TestPlayedMatches`). Ajouter un succès : [../process/add-an-achievement.md](../process/add-an-achievement.md).

## Stockage

Un agrégat `KickerPlayerAchievements` par joueur et par succès (`UNIQUE (player_id, achievement_code)`) :

- `kicker_player_achievements` : code du succès (texte libre, pas d'enum : un nouveau succès n'exige aucune
  migration), valeur actuelle, `@Version` ;
- `kicker_player_achievement_levels` : un niveau obtenu par ligne, avec sa date (`TIMESTAMP WITH TIME ZONE`, lue en
  `Instant`).

L'agrégat ne change que par `applyEvaluation(valeur, niveaux)`, qui remplace valeur et niveaux et ne touche à rien
si l'évaluation est identique (pas d'écriture, `version` inchangée). La suppression d'un joueur supprime ses succès
(`ON DELETE CASCADE`).

## Évaluer des joueurs

`KickerAchievementEvaluationService` :

1. prend le verrou des corrections (`lockForEloRecalculation`) ;
2. lit les podiums de toutes les saisons terminées (`findSeasonPodiums`), l'historique des joueurs évalués et leurs
   agrégats ;
3. pour chaque joueur et chaque règle du catalogue : mesure, puis `applyEvaluation` sur l'agrégat existant ou un
   nouveau ; supprime l'agrégat d'un code qui n'est plus dans le catalogue.

Évaluer, c'est donc **aligner** la base sur l'historique : ajouter, retirer ou redater des niveaux et mettre à jour
la valeur. Deux évaluations de suite ne changent rien.

## Déclencheurs

| Déclencheur | Joueurs évalués | Transaction | Si l'évaluation échoue |
| --- | --- | --- | --- |
| Création d'un match (connecté ou par code d'accès) | les joueurs du match | nouvelle, après le commit du match (`evaluatePlayers`, `REQUIRES_NEW`) | journalisé ; le match reste (`201`) ; réparé au prochain match du joueur |
| Suppression d'un match, recalcul de l'ELO (admin), rechargement de dev | tous (`evaluateAllPlayers`) | celle de la correction | la correction est annulée, l'erreur remonte |
| Passage horaire (`0 0 * * * *`) | podium de la dernière saison terminée (`evaluateLastFinishedSeasonPodium`) | la sienne | journalisé ; réparé au passage suivant |
| Démarrage de l'API (`ApplicationReadyEvent`) | tous (`evaluateAllPlayers`) | la sienne | journalisé ; l'API démarre |

À la création, la façade enregistre l'évaluation **avant** le rafraîchissement de la vue : un rafraîchissement en
échec interromprait les callbacks `afterCommit` enregistrés après lui.

Après une correction, **tous** les joueurs sont réévalués : l'ELO se propage d'un match à l'autre, donc un joueur
absent du match supprimé peut perdre un niveau (Sommet d'ELO, podium d'une saison terminée).

## Verrou

Toute écriture de succès prend d'abord `LOCK TABLE kicker_matches IN SHARE ROW EXCLUSIVE MODE`, le verrou des
corrections : elle attend la fin d'une suppression ou d'un recalcul en cours, et deux évaluations ne se croisent
jamais. En contrepartie, une création de match attend quelques millisecondes pendant une évaluation. Dans une
correction, le verrou est déjà détenu par la transaction : le reprendre ne coûte rien.

## Fin de saison

Le podium d'une saison reprend le calcul du classement de saison affiché (au moins 10 matchs dans la saison, ELO
saisonnier après le dernier match, ex æquo à la même place), mais lit les tables et non `mv_player_match_facts`,
périmée pendant une correction. `KickerEloSeasonalRepositoryTests` compare les deux.

- Une saison fait avancer chaque succès de saison dont elle atteint la place (`SeasonPodiumAchievementRule`, place
  ou mieux) : un champion avance les trois, un 2e le top 2 et le top 3, un 3e le top 3 seul. Des ex æquo partagent
  la place, donc ses succès.
- La saison en cours ne compte jamais : seuls les matchs d'avant `KickerSeason.of(clock.instant()).start()` sont lus.
- Un podium est daté de la fin de sa saison (`KickerSeason.end()`), donc de la frontière, même attribué plus tard.
- **Fuseau** : `KickerSeason` découpe les saisons dans le fuseau de la JVM (UTC dans Docker), comme le classement
  affiché : la frontière tombe à 0 h UTC, pas à 0 h `Europe/Paris`. Écart accepté par le brief des succès et listé
  dans [../tech-debt.md](../tech-debt.md) avec la dette de fuseau : corriger `KickerSeason` le corrigera ici aussi.
- Le passage horaire tourne toutes les heures quel que soit le fuseau ; il réévalue à chaque fois le podium de la
  dernière saison terminée, sans donnée de suivi. Le podium est donc attribué au plus une heure après la frontière,
  même si personne n'a joué.

## Rattrapage et profil `test`

Au démarrage, `KickerAchievementScheduler.catchUpOnStartup` évalue tous les joueurs : l'historique existant donne ses
succès avec leurs dates, un succès ajouté au catalogue est attribué, un seuil modifié est réaligné, un succès retiré
disparaît. Le rattrapage est idempotent ; un échec est journalisé et n'empêche pas l'API de démarrer.

`KickerAchievementScheduler` est `@Profile("!test")` : ni le rattrapage ni le passage horaire ne tournent dans les
tests qui démarrent l'application (`HubscoreApplicationTests` le vérifie). Ils se testent unitairement.

## Lecture

`GET /api/v1/kicker/players/{playerId}/achievements` (public, sans pagination : le catalogue grandit par déploiement,
pas avec les données) passe par `KickerAchievementController` et `KickerAchievementServiceDefault`. La lecture ne
recalcule rien et n'écrit rien : elle renvoie **tout le catalogue**, dans son ordre, depuis les agrégats du joueur.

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

- `level` : plus haut niveau obtenu, `0` si aucun ; `levels` : tous les niveaux, avec leur seuil et leur date
  (`null` si non obtenu), construits par `KickerAchievementResponseDTO.of`.
- `unlockedRatio` : **part des joueurs** qui ont obtenu le niveau, parmi les joueurs qui ont au moins un match (tout
  l'historique, actifs ou non, toutes teams), entre `0` et `1`, non arrondie : kicker-app la formate. Elle vaut `0`
  si personne n'a le niveau ou si aucun joueur n'a de match, et ne dépend pas du joueur consulté. Elle se calcule à
  chaque lecture, sans rien stocker, par deux comptages : `KickerEloRepository.countPlayersWithMatch` (les joueurs
  de `kicker_elo`, la source de l'historique des succès : la part ne dépasse donc jamais `1`) et
  `KickerPlayerAchievementRepository.countUnlockedPlayersByCodeAndLevel` ; `AchievementUnlockRatios` fait la division.
- **Joueur sans agrégat** pour un succès (aucun match depuis l'ajout de la règle, ou aucun match du tout) : le succès
  est quand même renvoyé, niveau `0`, avec la valeur d'un historique vide (`0`, ou `null` pour le Sommet d'ELO).
- Joueur inconnu : `404` `"Player not found"` ; identifiant mal formé : `400`
  `"Invalid value for parameter 'playerId'"`.
- kicker-app gère libellés et icônes, et ignore un code qu'il ne connaît pas.
