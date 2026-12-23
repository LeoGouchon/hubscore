# Journal d'exécution : Match en direct

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `refactor(kickerMatch): turn match creation DTOs into records`. Vérification :
  `./mvnw -B test` ok (306 tests comme avant, 0 échec, 0 ignoré).

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Toutes** : la suite est lancée avec `-DforkCount=<n>`, sur plusieurs JVM ; mêmes tests, seulement répartis ; rien si
  c'est faux, la CI relance la suite sans cette option.

## Raccourcis

Aucun.

## Bilan

À remplir quand toutes les tâches sont faites.
