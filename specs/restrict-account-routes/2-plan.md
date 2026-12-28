# Plan : réserver les routes de comptes et de joueurs à un rôle

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : dans la conversation

**Objectif** : exiger `ADMIN` sur les 5 routes de `UserController` et sur `DELETE /api/v1/players/{id}`, et `ADMIN` ou
`MODERATOR` sur `POST /api/v1/players`.

**Approche** : `@PreAuthorize` sur les controllers, comme `KickerMatchAccessCodeController` (classe) et
`PlayerControllerV1.getUnassociatedPlayers` (méthode). `@EnableMethodSecurity` est déjà actif et
`GlobalExceptionHandler` relance déjà les refus : ni `SecurityConfig`, ni le handler, ni les services ne changent.
Chaque tâche écrit d'abord les tests, constate l'échec des `403`, puis corrige.

## Contraintes globales

- Rôles : tableau « Rôles et accès » du brief. Sans jeton : `401`. Rôle insuffisant : `403`, service jamais appelé.
- Chemins, paramètres, corps et statuts de succès inchangés, y compris le `201` de `PUT /api/v1/users/{id}`.
- Aucun changement sur `GET /me`, `GET /teams`, `POST /kicker/matches`, `GET /players`, `GET /players/{id}` et
  `PUT /users/{id}/role`.
- Tests MockMvc, filtres de sécurité actifs, rôle donné par `jwt().authorities(...)`, noms
  `should_<comportement>_when_<condition>`.
- Code et commits en anglais, doc en français.

## Décisions du plan

- `@PreAuthorize("hasRole('ADMIN')")` sur la **classe** `UserController` ; tout le controller est réservé, et une route
  ajoutée plus tard le sera par défaut.
- `@PreAuthorize` sur chaque **méthode** de `PlayerControllerV1` ; ses lectures restent publiques.
- Les 7 routes reçoivent aussi `@Operation(summary = ...)` et le `@ApiResponse` `403` ; la convention OpenAPI les demande
  sur un endpoint modifié. Pas de `@SecurityRequirement` ajouté : `bearerAuth` est déjà global.
- Les tests couvrent aussi les `400` et `404` déjà renvoyés par ces routes ; `testing.md` les demande pour un endpoint
  modifié, au-delà des droits listés dans le brief.
- Deux bugs trouvés à la lecture sont notés dans `docs/tech-debt.md`, pas corrigés ; ils sont hors du brief :
  `PUT /api/v1/users/{id}` sur un compte inconnu et `POST /api/v1/users` sans `email` répondent `500`
  (`NullPointerException`).

## Points de vigilance

1. `MODERATOR` sur `/api/v1/users` et `DELETE /players/{id}` → `403`, alors qu'il peut créer un joueur (vérifié en
   tâches 1 et 2).
2. `GET /api/v1/players/{id}` sans jeton, sur le controller modifié → toujours `200` (vérifié en tâche 2 ; la liste a
   déjà son test).
3. `USER` qui envoie un e-mail invalide à `POST /users` → `403` : ce contrôle est dans la méthode, donc après celui du
   rôle (vérifié en tâche 1).
4. Rôle réel lu en base par le convertisseur de `SecurityConfig`, que `jwt()` remplace dans les tests → mêmes accès avec
   un vrai jeton (vérifié sur l'API locale en phase Vérifier).

## Carte des fichiers

| Fichier                                                                                    | Action   | Responsabilité                                   |
| ------------------------------------------------------------------------------------------ | -------- | ------------------------------------------------ |
| `src/main/java/com/leogouchon/hubscore/user_service/controller/UserController.java`          | modifier | rôle `ADMIN` sur la classe, OpenAPI              |
| `src/test/java/com/leogouchon/hubscore/user_service/controller/UserControllerTests.java`     | créer    | droits, succès et erreurs des 5 routes           |
| `src/main/java/com/leogouchon/hubscore/player_service/controller/PlayerControllerV1.java`    | modifier | rôles de `POST` et `DELETE`, OpenAPI             |
| `src/test/java/com/leogouchon/hubscore/player_service/controller/PlayerControllerV1Tests.java` | modifier | droits, succès et erreurs de `POST` et `DELETE`  |
| `docs/architecture/api.md`                                                                 | modifier | colonne « Accès » des 7 routes                   |
| `docs/architecture/security.md`                                                            | modifier | liste des restrictions par rôle                  |
| `docs/conventions/api-design.md`                                                           | modifier | « État » de la section Droits                    |
| `docs/conventions/testing.md`                                                              | modifier | « État » des tests de controller                 |
| `docs/tech-debt.md`                                                                        | modifier | points corrigés retirés, deux bugs ajoutés       |

---

### Tâche 1 : réserver `/api/v1/users` à `ADMIN`

**Fichiers** :

- Modifier : `UserController.java`, `docs/architecture/api.md`, `docs/architecture/security.md`,
  `docs/conventions/api-design.md`, `docs/conventions/testing.md`, `docs/tech-debt.md`
- Créer (test) : `UserControllerTests.java`

**Interfaces** :

- Utilise : `UserService` (`getUsers`, `getUserById`, `createUser`, `updateUser`, `deleteUser`), `UserNotFoundException`,
  `new Users(String email)`.
- Fournit : rien pour la tâche 2.

- [ ] **Étape 1** : créer `UserControllerTests` avec l'en-tête de `PlayerControllerV1Tests`
      (`@WebMvcTest(controllers = UserController.class, properties = "spring.config.location=classpath:/")`, profil
      `test`, `@Import(SecurityConfig.class)`), `@MockitoBean` sur `UserService`, `UserRepository` et
      `IdentityUserSynchronizer`, et la même méthode `withRole(String role)`. Tests de droits, paramétrés
      (`@ParameterizedTest`, `@MethodSource`) sur les 5 routes, avec le corps `{"email":"alice@example.com"}` pour `POST`
      et `PUT` :
    - `should_return_401_when_no_token` : `401`, `verifyNoInteractions(userService)` ;
    - `should_return_403_when_role_is_not_admin` : 5 routes × `ROLE_USER` et `ROLE_MODERATOR` : `403`,
      `verifyNoInteractions(userService)`.
- [ ] **Étape 2** : tests avec `ROLE_ADMIN`, sauf le dernier :
    - `should_list_users_when_admin` : `200`, `$.content[0].email` = `alice@example.com`, `getUsers(0, 10)` appelé ;
    - `should_return_user_when_admin` : `200`, `$.email` = `alice@example.com` ;
    - `should_create_user_when_admin` : `201`, `Location` = `/api/users/<id>`, `createUser` reçoit l'e-mail envoyé ;
    - `should_update_user_when_admin` : `201`, `updateUser` reçoit l'`id` du chemin et l'e-mail envoyé ;
    - `should_delete_user_when_admin` : `204`, `deleteUser(id)` appelé ;
    - `should_return_400_when_size_exceeds_50` : `size=51`, `400`, `$.errors.size` présent ;
    - `should_return_400_when_email_is_invalid` : `POST` avec `not-an-email`, `400`, `$.message` =
      `Invalid email format`, service jamais appelé ;
    - `should_return_404_when_user_does_not_exist` : `getUserById` renvoie `null`, `404` ;
    - `should_return_404_when_deleting_unknown_user` : `deleteUser` lève `UserNotFoundException`, `404` ;
    - `should_return_403_when_user_sends_invalid_email` : `ROLE_USER`, `POST` avec `not-an-email`, `403`.
- [ ] **Étape 3** : reproduire le bug : `./mvnw -B test -Dtest=UserControllerTests` → seuls les tests `403` échouent
      (les 10 cas paramétrés et `should_return_403_when_user_sends_invalid_email`). Noter la sortie dans le journal.
- [ ] **Étape 4** : dans `UserController`, `@PreAuthorize("hasRole('ADMIN')")` sur la classe ; sur chaque méthode,
      `@ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})` et
      `@Operation(summary = ...)` : `List users`, `Get a user`, `Create a user`, `Update a user`, `Delete a user`.
- [ ] **Étape 5** : doc :
    - `api.md` : accès `ADMIN` sur les 5 lignes ; supprimer la phrase « Les routes `/api/v1/users` sans rôle sont un écart
      connu » ;
    - `security.md`, « Rôles et routes » : ajouter à la ligne `ADMIN` la gestion des comptes (`/api/v1/users`) ;
    - `api-design.md`, « Droits » : `**État** : ✅ appliqué.` à la place de « ⚠️ `UserController` sans rôle » ;
    - `testing.md`, « Tests de controller » : sept tests de controller au lieu de six, ajouter `UserControllerTests` et
      les comptes (réservés à `ADMIN`) aux droits testés ;
    - `tech-debt.md` : réduire la ligne `/api/v1/users` au corps et aux réponses en entité `Users` (action : DTO
      `record`) ; retirer `UserController` de la ligne des tests manquants et passer à « cinq controllers » ; ajouter en
      P1 les deux `500` (`UserServiceDefault.updateUser` : lever `UserNotFoundException` ; `UserController.createUser` :
      DTO `record` validé).
- [ ] **Étape 6** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur.
- [ ] **Étape 7** : commit `fix(user): restrict account routes to admins`.

### Tâche 2 : réserver la création et la suppression d'un joueur

**Fichiers** :

- Modifier : `PlayerControllerV1.java`, `docs/architecture/api.md`, `docs/architecture/security.md`,
  `docs/conventions/testing.md`, `docs/tech-debt.md`
- Tester : `PlayerControllerV1Tests.java`

**Interfaces** :

- Utilise : `PlayerService` (`getPlayer`, `createPlayer`, `deletePlayer`), `PlayerNotFoundException`,
  `TestPlayers.alice(UUID)`, et `withRole(String role)` déjà présent dans la classe de test.
- Fournit : rien.

- [ ] **Étape 1** : ajouter à `PlayerControllerV1Tests`, avec le corps
      `{"firstname":"Alice","lastname":"A","teamIds":["<uuid>"]}` pour `POST` :
    - `should_return_401_when_creating_player_without_token` et `should_return_401_when_deleting_player_without_token` :
      `401`, service jamais appelé ;
    - `should_return_403_when_user_creates_player` : `ROLE_USER`, `403`, service jamais appelé ;
    - `should_return_403_when_role_cannot_delete_player` : paramétré `ROLE_USER`, `ROLE_MODERATOR` (`@ValueSource`),
      `403`, service jamais appelé ;
    - `should_create_player_when_role_is_allowed` : paramétré `ROLE_MODERATOR`, `ROLE_ADMIN`, `201`, `Location` =
      `/api/players/<id>`, `$.firstname` = `Alice`, `createPlayer` reçoit les valeurs envoyées ;
    - `should_delete_player_when_admin` : `204`, `deletePlayer(id)` appelé ;
    - `should_return_400_when_firstname_is_blank` : `ROLE_ADMIN`, `400`, `$.errors.firstname` présent, service jamais
      appelé ;
    - `should_return_404_when_deleting_unknown_player` : `ROLE_ADMIN`, `deletePlayer` lève `PlayerNotFoundException`,
      `404` ;
    - `should_return_player_without_token` : `GET /api/v1/players/{id}`, `200`, `$.id` attendu.
- [ ] **Étape 2** : reproduire le bug : `./mvnw -B test -Dtest=PlayerControllerV1Tests` → seuls les 3 cas `403` ajoutés
      échouent. Noter la sortie dans le journal.
- [ ] **Étape 3** : dans `PlayerControllerV1`, `@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")` sur `createPlayer` et
      `@PreAuthorize("hasRole('ADMIN')")` sur `deletePlayer` ; sur les deux, le `@ApiResponse` `403` de la tâche 1 et
      `@Operation(summary = ...)` : `Create a player`, `Delete a player`.
- [ ] **Étape 4** : doc :
    - `api.md` : `POST /api/v1/players` → `ADMIN`, `MODERATOR` ; `DELETE /api/v1/players/{id}` → `ADMIN` ;
    - `security.md` : ajouter la suppression de joueur à la ligne `ADMIN`, la création de joueur à la ligne `ADMIN` ou
      `MODERATOR` ;
    - `testing.md` : ajouter la création et la suppression de joueur aux droits testés ;
    - `tech-debt.md` : supprimer la ligne `DELETE /api/v1/players/{id}` (et `POST`).
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur ; `git diff origin/dev --stat` ne
      montre ni `MeController`, ni `TeamControllerV1`, ni `KickerMatchController`, ni `SecurityConfig`.
- [ ] **Étape 6** : commit `fix(player): restrict player creation and deletion by role`.

---

## Reste pour la phase Vérifier

Les critères du brief sur l'API locale (`make dev`, jetons des comptes de seed) : les 7 routes par rôle, et
`GET /me`, `GET /teams`, `POST /kicker/matches` avec un jeton `USER`. Les suppressions se testent sur un compte et un
joueur créés pour l'occasion.
