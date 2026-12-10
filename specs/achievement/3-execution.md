# Journal d'exécution : Succès

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `feat(kicker): add player achievements tables and entity`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 97 tests, 0 échec, 0 erreur, 0 ignoré ; test du repository
  relancé avec `-Dspring.jpa.hibernate.ddl-auto=validate` : vert.
- **Tâche 2** : faite. Commit `feat(kicker): add season bounds and achievement history queries`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 109 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 3** : faite. Commit `feat(kicker): add achievement rules for matches, wins and partners`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 125 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 4** : faite. Commit `feat(kicker): add elo peak and season podium achievement rules`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 136 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 5** : faite. Commit `feat(kicker): evaluate player achievements from match history`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 150 tests, 0 échec, 0 erreur, 0 ignoré ; contre-épreuve :
  sans le `clear()` de `applyEvaluation`, les 3 tests de retrait et de réalignement échouent.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 2** : `findSeasonPodiums` départage deux matchs à la même date par l'identifiant du match (`ORDER BY
  created_at DESC, match_id DESC`) pour choisir l'ELO de fin de saison ; sans ça, le podium pourrait changer d'une
  évaluation à l'autre et casser l'idempotence. Le classement affiché, lui, ne départage pas ce cas : un écart n'est
  possible qu'avec deux matchs d'un même joueur enregistrés à la même microseconde.
- **Tâche 3** : `TestPlayedMatches` reçoit aussi `historyRow(...)`, une ligne `PlayerMatchHistoryProjection` en
  mémoire, utile à `PlayedMatchTests` puis aux tests Mockito du service d'évaluation (tâche 5) ; un test de plus que
  le plan, `WinsAchievementRuleTests.should_return_zero_when_every_match_is_lost`.
- **Tâche 5** : `saveAll` et `deleteAll` ne sont appelés que s'il y a un agrégat à créer ou à supprimer : c'est ce qui
  rend observable « aucune écriture » au second passage. `should_realign_levels_when_thresholds_change` passe les
  deux changements de seuils dans un seul catalogue de test (`MATCHES_PLAYED` à 20 et 50) : le joueur à 60 matchs voit
  ses niveaux 1 et 2 redatés, celui à 12 matchs perd son niveau 1.

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

## Bilan

À remplir quand toutes les tâches sont faites : ce qui a été construit en trois lignes, et ce que la vérification doit
regarder en priorité.
