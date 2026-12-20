# Journal d'exécution : protection des API publiques

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `fix(errors): raise named exceptions for missing players and users`. Vérification :
  `./mvnw -B test` ok (254 tests, 0 échec). `UserServiceDefaultTests` existait : complété au lieu d'être créé.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Avant la tâche 1** : branche rebasée sur `origin/dev` (accord de l'utilisateur) pour intégrer `fe08bd8` (#63),
  mergé après la rédaction du plan. Il ajoute `KickerMatchAccessCodeAlreadyExistsException` (`409`, gardée dans le
  handler) et crée déjà `KickerMatchAccessCodeControllerTests` : la tâche 3 complète ce fichier au lieu de le créer.

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

## Bilan

À remplir quand toutes les tâches sont faites.
