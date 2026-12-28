# Journal d'exécution : réserver les routes de comptes et de joueurs à un rôle

- **Statut** : à valider (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `fix(user): restrict account routes to admins`. Bug reproduit avant correction :
  `./mvnw -B test -Dtest=UserControllerTests` → 25 tests, 11 échecs, tous sur un `403` attendu (10 cas de
  `should_return_403_when_role_is_not_admin` : `204`, `404` ou `500` reçus ;
  `should_return_403_when_user_sends_invalid_email` : `400` reçu). Vérification : `./mvnw -B test` → BUILD SUCCESS, 345
  tests, 0 échec, 0 erreur, 13 ignorés (`UserControllerTests` 25/25).
- **Tâche 2** : faite. Commit `fix(player): restrict player creation and deletion by role`. Bug reproduit avant
  correction : `./mvnw -B test -Dtest=PlayerControllerV1Tests` → 17 tests, 3 échecs, tous sur un `403` attendu
  (création par `USER` : `500` reçu, le service simulé renvoyant `null` ; suppression par `USER` et `MODERATOR` : `204`
  reçu). Vérification : `./mvnw -B test` → BUILD SUCCESS, 356 tests, 0 échec, 0 erreur, 13 ignorés
  (`PlayerControllerV1Tests` 17/17) ; `git diff origin/dev --stat` ne montre ni `MeController`, ni
  `TeamControllerV1`, ni `KickerMatchController`, ni `SecurityConfig`.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 1** : `security.md` dit aussi que `@PreAuthorize` se pose sur la méthode **ou la classe** ; l'ancienne phrase
  (« sur les méthodes ») ne décrivait pas `UserController` ; aucun effet sur le code.
- **Toutes les tâches** : Docker n'est pas démarré, les tests PostgreSQL (Testcontainers) sont ignorés ; le changement ne
  touche ni requête ni migration ; à relancer avec Docker pendant Vérifier.

## Raccourcis

Aucun.

## Bilan

Les 5 routes `/api/v1/users` et `DELETE /api/v1/players/{id}` exigent `ADMIN` ; `POST /api/v1/players` exige `ADMIN` ou
`MODERATOR`. Seuls des `@PreAuthorize` et des annotations OpenAPI changent dans le code. 36 cas de test ajoutés
(`401`, `403`, succès, `400`, `404`), doc et dette à jour.

À regarder en priorité pendant Vérifier :

1. **Rôle réel lu en base** : `jwt()` remplace le convertisseur de `SecurityConfig` dans les tests ; les accès avec un
   vrai jeton ne sont pas encore vérifiés. À faire sur l'API locale, pour les 7 routes et chaque rôle.
2. **Routes laissées ouvertes à `USER`** : `GET /me`, `GET /teams` et `POST /kicker/matches` à appeler avec un jeton
   `USER`.
3. **Docker** à démarrer : il est nécessaire à `make dev` et aux 13 tests ignorés ici.
