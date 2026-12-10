# Journal d'exécution : Succès

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `feat(kicker): add player achievements tables and entity`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 97 tests, 0 échec, 0 erreur, 0 ignoré ; test du repository
  relancé avec `-Dspring.jpa.hibernate.ddl-auto=validate` : vert.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

## Bilan

À remplir quand toutes les tâches sont faites : ce qui a été construit en trois lignes, et ce que la vérification doit
regarder en priorité.
