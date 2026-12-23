# Journal d'exécution : Match en direct

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `refactor(kickerMatch): turn match creation DTOs into records`. Vérification :
  `./mvnw -B test` ok (306 tests comme avant, 0 échec, 0 ignoré).
- **Tâche 2** : faite. Commit `feat(kickerMatch): add live match tables and entities`. Vérification :
  `./mvnw -B test` ok (324 tests, 0 échec, 0 ignoré).
- **Tâche 3** : faite. Commit `feat(kickerMatch): add live match rules`. Vérification : `./mvnw -B test` ok (349 tests,
  0 échec, 0 ignoré).
- **Tâche 4** : faite. Commit `feat(kickerMatch): record live matches`. Vérification : `./mvnw -B test` ok (363 tests,
  0 échec, 0 ignoré).
- **Tâche 5** : faite. Commit `feat(kickerMatch): accept live matches on match creation`. Vérification :
  `./mvnw -B test` ok (381 tests, 0 échec, 0 ignoré).

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Toutes** : la suite est lancée avec `-DforkCount=<n>`, sur plusieurs JVM ; mêmes tests, seulement répartis ; rien si
  c'est faux, la CI relance la suite sans cette option.
- **Tâche 2** : `KickerLiveMatchEvent.team` porte `@JdbcTypeCode(SqlTypes.VARCHAR)` ; Hibernate attend sinon `CHAR(1)` et
  refuse de démarrer (`ddl-auto: validate`) sur la colonne `VARCHAR(1)` du plan ; rien, prouvé par le test du repository.

## Raccourcis

Aucun.

## Bilan

À remplir quand toutes les tâches sont faites.
