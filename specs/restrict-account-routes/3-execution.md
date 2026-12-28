# Journal d'exécution : réserver les routes de comptes et de joueurs à un rôle

- **Statut** : terminé (cycle des statuts : `specs/README.md`)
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
- **Après les tâches** : deux bugs préexistants trouvés pendant ce contrôle. Le `409` à la suppression d'un joueur relié
  à une team est corrigé ici à la demande de l'utilisateur, bien qu'il soit hors du brief : commit
  `fix(player): delete team links with the player`. Un joueur qui a des matchs ou un compte reste refusé (`409`,
  `PlayerInUseException`), et rien n'est supprimé. La team inconnue ignorée à la création reste dans
  `docs/tech-debt.md`.

## Raccourcis

Aucun.

## Bilan

Les 5 routes `/api/v1/users` et `DELETE /api/v1/players/{id}` exigent `ADMIN` ; `POST /api/v1/players` exige `ADMIN` ou
`MODERATOR`. Pour ces droits, seuls des `@PreAuthorize` et des annotations OpenAPI changent dans le code. Hors du brief,
supprimer un joueur supprime aussi ses liens d'équipe et ses informations kicker ; un joueur qui a des matchs ou un
compte est refusé en `409`. Tests ajoutés pour les droits, les erreurs et la suppression ; doc et dette à jour.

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

1. **Suppression d'un joueur** : corrigée après ce contrôle (le `409` du tableau date d'avant). `204` avec une team, `409`
   avec un match ou un compte : tests sur PostgreSQL (`PlayerServiceDefaultDeletionTests`), suite à 423 tests, 0 échec.
2. **Lancer l'API locale** : le secret de provisioning local, trop court, a été remplacé dans hubscore et l'identity
   server (fichiers ignorés par Git) ; `make dev` démarre sans contournement. L'audience locale demande
   `RESOURCE=https://backend.api.default/` devant `scripts/dev-token.sh`.
