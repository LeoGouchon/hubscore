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
- **Après les tâches** : à la demande de l'utilisateur, tests relancés avec Docker et droits vérifiés sur l'API locale dès
  cette phase (voir « Contrôle sur l'API locale »).
- **Après les tâches** : deux bugs préexistants trouvés pendant ce contrôle (`409` à la suppression d'un joueur relié à
  une team, team inconnue ignorée à la création) sont notés dans `docs/tech-debt.md`, pas corrigés ; ils sont hors du
  brief et dans un service que la branche ne modifie pas.

## Raccourcis

Aucun.

## Bilan

Les 5 routes `/api/v1/users` et `DELETE /api/v1/players/{id}` exigent `ADMIN` ; `POST /api/v1/players` exige `ADMIN` ou
`MODERATOR`. Seuls des `@PreAuthorize` et des annotations OpenAPI changent dans le code. 36 cas de test ajoutés
(`401`, `403`, succès, `400`, `404`), doc et dette à jour.

### Contrôle sur l'API locale

- `./mvnw -B test` avec Docker : BUILD SUCCESS, 418 tests, 0 échec, 0 erreur, 0 ignoré.
- Vrais jetons des comptes de seed (`scripts/dev-token.sh`), `MODERATOR` posé en base sur `user@gmail.com`, puis remis à
  `USER` :

| Route                         | Anonyme | `USER` | `MODERATOR` | `ADMIN`                    |
| ----------------------------- | ------- | ------ | ----------- | -------------------------- |
| `GET /api/v1/users`           | `401`   | `403`  | `403`       | `200`                      |
| `GET /api/v1/users/{id}`      | `401`   | `403`  | `403`       | `200`                      |
| `POST /api/v1/users`          | `401`   | `403`  | `403`       | `201`                      |
| `PUT /api/v1/users/{id}`      | `401`   | `403`  | `403`       | `201`                      |
| `DELETE /api/v1/users/{id}`   | `401`   | `403`  | `403`       | `204`                      |
| `POST /api/v1/players`        | `401`   | `403`  | `201`       | `201`                      |
| `DELETE /api/v1/players/{id}` | `401`   | `403`  | `403`       | `204` sans team, sinon `409` |

- Les refus n'ont rien changé en base (nombre de comptes et de joueurs, e-mail du compte visé).
- Avec un jeton `USER` : `GET /me` `200`, `GET /teams` `200`, `POST /kicker/matches` `201` en classique et en direct.
  Sans jeton : `GET /players` et `GET /players/{id}` `200`.
- Données de test supprimées ensuite.

À regarder en priorité pendant Vérifier :

1. **`409` à la suppression d'un joueur** : préexistant, mais le scénario 1 du brief (« je supprime un joueur ») ne
   marche donc que pour un joueur sans team. À corriger à part ou non : décision de l'utilisateur.
2. **Lancer l'API locale** : le secret de provisioning de `config/application.yml` fait moins de 32 caractères, l'API
   refuse de démarrer. Contourné par la variable `IDENTITY_PROVISIONINGSECRET`. L'audience locale demande aussi
   `RESOURCE=https://backend.api.default/` devant `scripts/dev-token.sh`.
