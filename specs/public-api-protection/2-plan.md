# Plan : protection des API publiques

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : un sous-agent par tâche (10 tâches, sur deux dépôts)

**Objectif** : freiner les abus sur les routes publiques de hubscore (limites de débit, plafond de corps, route
interne fermée, HSTS) sans rien changer pour un usage normal de kicker-app, et durcir l'application (code d'accès,
provisioning, bornes d'entrée, erreurs, CORS, vraie IP du client).

**Approche** : tâches 1 à 7 dans hubscore (branche `feat/public-api-protection`), tâches 8 à 10 dans `vps-infra`
(`C:/Users/lgouc/orca/vps-infra`, branche `feat/hubscore-api-protection` créée depuis `origin/main`, ce dépôt n'a pas de
`dev`). Côté hubscore, on met d'abord `GlobalExceptionHandler` en conformité avec l'ADR 0006 (étendre
`ResponseEntityExceptionHandler`), parce que le `500` générique, les bornes d'entrée et le message unique du code
d'accès en dépendent. On réutilise `PlayerNotFoundException`, `ApiErrorResponseDTO`, le montage `@WebMvcTest` +
`@Import(SecurityConfig.class)` + `jwt()` de `KickerMatchControllerTests` et les fabriques de `testutil/`. Côté nginx,
les règles hubscore vivent dans deux fichiers inclus, à la fois par la conf de production et par le banc local.

## Contraintes globales

- Sous les seuils, chaque route répond comme aujourd'hui (statut, corps), sauf les changements listés par le brief et
  le `404` de la décision ajoutée à la planification.
- Format d'erreur : `ApiErrorResponseDTO` (`{ "message", "errors" }`). Messages imposés : `"Invalid access code"`
  (`401`), `"Too many requests"` (`429`), `"Unexpected error"` (`500`), `"Validation failed"` (`400` de validation).
- Aucun message interne (SQL, nom de classe, trace, valeur du secret, code saisi) dans une réponse ni, pour le secret
  et le code, dans un log.
- Rôles : `/players/unlinked` → `hasAnyRole('ADMIN', 'MODERATOR')` ; aucun autre droit ne change.
- Valeurs : nouveau code d'accès ≥ 6 caractères ; `code` public ≤ 64 ; `playerIds` ≤ 20 ; `filter.groups` ≤ 10 ;
  chaque groupe ≤ 20 identifiants ; secret de provisioning ≥ 32 caractères ; `Access-Control-Max-Age: 3600`.
- nginx (bloc `api.hubscore` seulement) : zone globale `10r/s`, `burst=30`, `nodelay`, `OPTIONS` exclues,
  `Retry-After: 1` ; zone saisie par code `10r/m`, `burst=10`, `nodelay`, `Retry-After: 6` ;
  `client_max_body_size 16k` ; `limit_req_status 429` ; HSTS `max-age=300` sans `includeSubDomains` ni `preload` ;
  `server_tokens off`. Blocs squash et auth inchangés.
- Tests : la règle du profil (test unitaire par service ou règle modifiés, test MockMvc par endpoint : statut nominal,
  validation, droits), noms `should_<comportement>_when_<condition>`. Preuve : `./mvnw -B test` → `BUILD SUCCESS`.
- Logs avec `@Slf4j`. Code, messages et commits en anglais ; doc en français.

## Décisions du plan

- **`GlobalExceptionHandler` étend `ResponseEntityExceptionHandler`** dès la tâche 2 ; sans ça, un filet
  `Exception → 500` transformerait en `500` les `400`, `404` et `405` de Spring MVC (JSON illisible, paramètre
  manquant…). C'est la cible de l'ADR 0006 et une ligne P2 de la dette.
- **`@Validated` retiré des quatre controllers** (`KickerMatchController`, `KickerStatsController`,
  `PlayerControllerV1`, `UserController`) dans la tâche 2 ; avec lui, une borne violée sort en
  `ConstraintViolationException`, qui tomberait dans le filet `500`. Sans lui, Spring lève
  `HandlerMethodValidationException`, traduite en `400`.
- **Conflits en base** (`DataIntegrityViolationException`, `ObjectOptimisticLockingFailureException`) → `409`
  `"Conflict"` ; convention `api-design.md`. Aujourd'hui `400` avec le texte SQL.
- **Introuvable en `404`** : `PlayerNotFoundException` dans `getPlayerStats` et `deletePlayer`, nouvelle
  `UserNotFoundException` dans `deleteUser` (décision ajoutée au brief).
- **Message unique du code d'accès décidé par le handler** : les deux exceptions restent (le log garde la raison),
  le handler répond toujours `"Invalid access code"` et trace `WARN` l'IP lue par `request.getRemoteAddr()`. Pas de
  changement de signature dans les services.
- **Filtre des matchs** : `@Valid` sur `@ModelAttribute("filter")` ; les `@NotNull` / `@NotEmpty` de `PlayerFilterDTO`
  et `PlayerGroupDTO` sont retirés, car jamais évalués aujourd'hui, ils renverraient `400` à toute requête sans filtre.
  La conformité reste vérifiée par `isPlayerFilterConform()`.
- **Provisioning sorti du controller** : `IdentityProvisioningService` + `Default` (le controller appelle aujourd'hui
  deux repositories, interdit), DTO `record` validé, exception nommée `InvalidProvisioningSecretException` → `401`.
- **Secret validé dans le constructeur compact du `record` `IdentityProvisioningProperties`**, pas par Jakarta : le
  rapport d'échec de Spring Boot afficherait la valeur rejetée. Message sans la valeur.
- **Secret sans valeur par défaut** dans `config/application.example.yml` (`${BACKEND_PROVISIONING_SECRET:}`) : un
  `config/application.yml` local qui garde `hubscore-secret` fait refuser le démarrage, avec un message qui dit quoi
  faire ; `docs/getting-started.md` explique de poser un secret de 32 caractères dans `.env`, le même que l'identity
  server local.
- **HSTS désactivé dans Spring Security** : avec `forward-headers-strategy: native`, Spring verrait la requête en
  HTTPS et enverrait son propre HSTS à 1 an avec `includeSubDomains`, ce qui casse les paliers. nginx est la seule
  source, comme le CORS n'a plus qu'une source.
- **nginx écrase `X-Forwarded-For` par `$remote_addr`** dans le bloc hubscore (au lieu de
  `$proxy_add_x_forwarded_for`) : nginx est en bord de réseau, l'API ne reçoit ainsi jamais une valeur forgée.
- **Règles nginx en deux fichiers** : `nginx/snippets/hubscore-http.conf` (contexte `http` : `map`, zones) et
  `nginx/snippets/hubscore-server.conf` (contexte `server`), hors de `conf.d/` qui est inclus en entier au niveau
  `http`. L'amont s'appelle `hubscore_api` (`upstream`), déclaré par chaque montage.
- **`/api/internal/` répond un `404` JSON** (`{ "message": "Not found", "errors": {} }`), au format commun.
- **Dette de `vps-infra`** (routes internes de squash et de l'identity server exposées) dans un nouveau
  `vps-infra/docs/tech-debt.md` : le dépôt n'a pas de doc.
- **Taille** : environ 400 lignes de production et de doc côté hubscore, environ 200 côté `vps-infra`. Pas de
  découpage proposé : les deux dépôts donnent déjà deux PR, et le brief forme un tout.

## Points de vigilance

1. Requête `GET /api/v1/kicker/matches` sans aucun paramètre `filter` → `200` comme aujourd'hui, malgré le `@Valid`
   ajouté (vérifié en tâche 4).
2. `size=51` sur `/kicker/matches` et `/players` → toujours `400`, plus `500`, après le retrait de `@Validated`
   (vérifié en tâche 2).
3. Pré-requête CORS de kicker-app après la suppression du CORS MVC : en-têtes autorisés réduits à `Authorization` et
   `Content-Type` → la pré-requête d'un `POST` avec ces en-têtes passe (vérifié en tâche 7 ; kicker-app n'envoie pas
   d'autre en-tête, confirmé dans la checklist du navigateur).
4. Code existant de 4 caractères, actif → toujours accepté par `POST /kicker/matches/public` (vérifié en tâche 3).
5. Requête `POST /kicker/matches/public` qui déclenche la zone globale → `429` avec `Retry-After: 6` (l'`error_page`
   de cette `location`) ; accepté, signalé dans le README du banc (tâche 9).

## Carte des fichiers

Chemins Java relatifs à `src/main/java/com/leogouchon/hubscore/` (tests : même chemin sous `src/test/java/...`).

| Fichier | Action | Responsabilité |
| --- | --- | --- |
| `common/config/GlobalExceptionHandler.java` | modifier | étend `ResponseEntityExceptionHandler`, filet `500`, `409`, message unique du code et log |
| `kicker_match_service/controller/KickerMatchController.java` | modifier | sans `@Validated`, bornes `playerIds`, `@Valid` du filtre |
| `kicker_match_service/controller/KickerStatsController.java` | modifier | sans `@Validated` |
| `player_service/controller/PlayerControllerV1.java` | modifier | sans `@Validated`, sans `try/catch` du `DELETE`, `@PreAuthorize` sur `unlinked` |
| `user_service/controller/UserController.java` | modifier | sans `@Validated` |
| `kicker_match_service/service/impl/KickerStatServiceDefault.java` | modifier | `PlayerNotFoundException` |
| `player_service/service/impl/PlayerServiceDefault.java` | modifier | `IllegalArgumentException`, `PlayerNotFoundException`, sans enveloppe |
| `user_service/service/impl/UserServiceDefault.java` | modifier | `UserNotFoundException`, sans enveloppe |
| `user_service/exception/UserNotFoundException.java` | créer | utilisateur introuvable → `404` |
| `kicker_match_service/dto/PublicKickerMatchRequestDTO.java` | modifier | `code` ≤ 64 |
| `kicker_match_service/dto/KickerMatchAccessCodeCreateRequestDTO.java` | modifier | code et longueur ≥ 6 |
| `kicker_match_service/dto/controller_params/PlayerFilterDTO.java`, `PlayerGroupDTO.java` | modifier | bornes des listes |
| `common/config/IdentityProvisioningProperties.java` | créer | `record` du secret, validé au démarrage |
| `user_service/service/IdentityProvisioningService.java`, `service/impl/IdentityProvisioningServiceDefault.java` | créer | vérification du secret, liaison compte ↔ joueur |
| `user_service/dto/IdentityUserProvisionRequestDTO.java` | créer | corps validé du provisioning |
| `user_service/exception/InvalidProvisioningSecretException.java` | créer | secret refusé → `401` |
| `user_service/controller/IdentityProvisioningController.java` | modifier | controller mince, `@Valid` |
| `HubscoreApplication.java` | modifier | sans `WebMvcConfigurer`, propriétés du provisioning |
| `common/config/SecurityConfig.java` | modifier | `maxAge` CORS, HSTS désactivé |
| `config/application.example.yml` | modifier | secret sans défaut, `forward-headers-strategy: native` |
| `src/test/resources/application-test.yml` | modifier | secret de test de 32 caractères |
| `docs/architecture/api.md`, `security.md`, `docs/conventions/api-design.md`, `docs/getting-started.md`, `docs/tech-debt.md` | modifier | doc de la feature |
| `vps-infra/nginx/snippets/hubscore-http.conf` | créer | `map` et zones `limit_req` |
| `vps-infra/nginx/snippets/hubscore-server.conf` | créer | limites, corps, refus JSON, `404` interne, HSTS, proxy |
| `vps-infra/nginx/nginx.conf`, `nginx/conf.d/api.conf`, `compose.yml` | modifier | inclusion des snippets, `upstream`, montage |
| `vps-infra/env/hubscore-service/application.yml.example`, `hubscore.env.example` | modifier | `forward-headers-strategy`, secret ≥ 32 |
| `vps-infra/env/identity-service/identity-server.env.example` | modifier | URL de provisioning par le réseau Docker (commentaire) |
| `vps-infra/local/hubscore/compose.yml`, `nginx.conf`, `check.sh`, `README.md` | créer | banc local et script de vérification |
| `vps-infra/docs/tech-debt.md` | créer | routes internes squash et auth exposées |

---

### Tâche 1 : exceptions nommées pour les erreurs attendues

**Fichiers** :

- Créer : `user_service/exception/UserNotFoundException.java`
- Modifier : `KickerStatServiceDefault.java`, `PlayerServiceDefault.java`, `UserServiceDefault.java`,
  `PlayerControllerV1.java`, `GlobalExceptionHandler.java`
- Tester : `KickerStatServiceDefaultTests`, `PlayerServiceDefaultTests`, `user_service/service/UserServiceDefaultTests`
  (créer)

**Interfaces** :

- Fournit : `UserNotFoundException extends RuntimeException`, constructeur `UserNotFoundException()` (message
  `"User not found"`), traduite en `404`.

- [ ] **Étape 1** : `KickerStatServiceDefault.getPlayerStats` lève `new PlayerNotFoundException()` au lieu de
  `RuntimeException("Player not found")`.
- [ ] **Étape 2** : `PlayerServiceDefault.createPlayer` lève `IllegalArgumentException("Firstname and lastname must not
  be null")` et n'enveloppe plus rien (plus de `try/catch`, plus de `throws RuntimeException`) ; `deletePlayer` lève
  `PlayerNotFoundException`. Dans `PlayerControllerV1.deletePlayer`, retirer le `try/catch` (le `404` vient du handler).
- [ ] **Étape 3** : `UserServiceDefault.deleteUser` lève `UserNotFoundException` sans `try/catch` ; handler
  `UserNotFoundException` → `404` dans `GlobalExceptionHandler`, à côté de celui de `PlayerNotFoundException`.
- [ ] **Étape 4** : tests `should_throw_player_not_found_when_player_stats_of_unknown_player`,
  `should_throw_player_not_found_when_deleting_unknown_player`,
  `should_throw_illegal_argument_when_creating_player_without_name`,
  `should_throw_user_not_found_when_deleting_unknown_user` (et `repository.deleteById` jamais appelé).
- [ ] **Étape 5** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `fix(errors): raise named exceptions for missing players and users`.

### Tâche 2 : `GlobalExceptionHandler` conforme à l'ADR 0006

**Fichiers** :

- Modifier : `GlobalExceptionHandler.java`, `KickerMatchController.java`, `KickerStatsController.java`,
  `PlayerControllerV1.java`, `UserController.java`, `docs/conventions/api-design.md` (état des erreurs)
- Tester : `kicker_match_service/controller/KickerStatsControllerTests` (créer), `KickerMatchControllerTests`

**Interfaces** :

- Utilise : `UserNotFoundException` (tâche 1).
- Fournit : `GlobalExceptionHandler extends ResponseEntityExceptionHandler` ; une `HandlerMethodValidationException`
  et une `MethodArgumentNotValidException` donnent `400` `"Validation failed"` avec `errors` (champ ou paramètre →
  premier message).

- [ ] **Étape 1** : `GlobalExceptionHandler` étend `ResponseEntityExceptionHandler` et surcharge :
    - `handleExceptionInternal(...)` : corps `ApiErrorResponseDTO` dont le message est la `reason` d'une
      `ResponseStatusException` si elle existe, sinon la phrase du statut (`HttpStatus.valueOf(status).getReasonPhrase()`) ;
    - `handleMethodArgumentNotValid(...)` : le code de l'actuel `handleValidationException` (qu'on supprime) ;
    - `handleHandlerMethodValidationException(...)` : `errors` = nom du paramètre → premier message ;
    - `handleTypeMismatch(...)` : `"Invalid value for parameter '<nom>'"`, qui remplace le handler ciblé de
      `MethodArgumentTypeMismatchException`.
- [ ] **Étape 2** : supprimer les handlers `RuntimeException` et `ResponseStatusException` (couverte par
  `handleExceptionInternal`) ; ajouter `IllegalArgumentException` → `400` avec son message,
  `DataIntegrityViolationException` et `ObjectOptimisticLockingFailureException` → `409` `"Conflict"`, et le filet
  `Exception` → `500` `"Unexpected error"` avec `log.error("Unexpected error", e)`. Garder `rethrowSecurityException`,
  `PlayerNotFoundException`, `UserNotFoundException`, `EntityNotFoundException` et le handler des codes d'accès.
- [ ] **Étape 3** : retirer `@Validated` des quatre controllers.
- [ ] **Étape 4** : tests MockMvc dans `KickerStatsControllerTests` (même montage que `KickerMatchControllerTests`) :
    - `should_return_500_without_internal_message_when_service_fails_unexpectedly` : le service lève
      `new RuntimeException("SQL: select * from players")` → `500`, `$.message` = `"Unexpected error"`, corps sans
      `"SQL"` ;
    - `should_return_404_when_player_stats_of_unknown_player` → `404` ;
    - `should_return_409_when_data_integrity_is_violated` → `409`, `$.message` = `"Conflict"`.
- [ ] **Étape 5** : dans `KickerMatchControllerTests` : `should_return_400_when_size_exceeds_50` (`size=51` →
  `400`, `$.message` = `"Validation failed"`), `should_return_400_when_body_is_malformed_json` (`POST
  /kicker/matches/public` avec `{` → `400`), `should_return_400_when_page_is_not_a_number` (`page=abc` → `400`,
  `"Invalid value for parameter 'page'"`).
- [ ] **Étape 6** : `docs/conventions/api-design.md`, section Erreurs : mettre l'**État** à jour (handler conforme,
  écart du `MethodArgumentTypeMismatchException` fondu ; reste : `401` / `403` des filtres hors format).
- [ ] **Étape 7** : `./mvnw -B test` → `BUILD SUCCESS` (les tests existants qui attendaient un message brut sont
  corrigés vers le nouveau message, sans changer le statut attendu).
- [ ] **Étape 8** : commit `fix(errors): return a generic 500 for unexpected errors`.

### Tâche 3 : code d'accès (message unique, trace, longueurs)

**Fichiers** :

- Modifier : `GlobalExceptionHandler.java`, `PublicKickerMatchRequestDTO.java`,
  `KickerMatchAccessCodeCreateRequestDTO.java`
- Tester : `KickerMatchControllerTests`, `kicker_match_service/controller/KickerMatchAccessCodeControllerTests`
  (créer), `KickerMatchAccessCodeServiceDefaultTests`

- [ ] **Étape 1** : `handleKickerMatchAccessCodeException(RuntimeException e, HttpServletRequest request)` répond
  toujours `401` `"Invalid access code"` et trace `log.warn("Rejected access code (reason={}) from {}", reason,
  request.getRemoteAddr())`, `reason` valant `unknown` (`InvalidKickerMatchAccessCodeException`) ou `inactive`
  (`InactiveKickerMatchAccessCodeException`). Jamais le code saisi.
- [ ] **Étape 2** : `PublicKickerMatchRequestDTO.code` : `@NotBlank @Size(max = 64)`.
  `KickerMatchAccessCodeCreateRequestDTO` : `code` `@Size(min = 6, max = 64)`, `length` `@Min(6) @Max(64)`.
- [ ] **Étape 3** : tests MockMvc (`KickerMatchControllerTests`, avec `@ExtendWith(OutputCaptureExtension.class)`) :
    - `should_return_same_401_when_access_code_is_inactive` : `InactiveKickerMatchAccessCodeException` → `401`,
      `$.message` = `"Invalid access code"` ; même assertion pour le code inconnu ;
    - `should_log_client_ip_without_code_when_access_code_is_rejected` : `with(req -> { req.setRemoteAddr("203.0.113.7"); return req; })`,
      code `"SECRET42"` → la sortie contient `203.0.113.7` et `reason=inactive`, pas `SECRET42` ;
    - `should_return_400_when_public_code_exceeds_64_characters` → `400`, `$.errors.code` présent, service jamais
      appelé.
- [ ] **Étape 4** : `KickerMatchAccessCodeControllerTests` (montage `@WebMvcTest` + `SecurityConfig`, `jwt()` avec
  `ROLE_ADMIN`) : `should_return_400_when_new_code_is_shorter_than_6_characters` (`"ABCDE"` → `400`,
  `$.errors.code`), `should_return_400_when_generated_length_is_below_6` (`length: 5` → `400`),
  `should_return_403_when_user_creates_code` (`ROLE_USER` → `403`).
- [ ] **Étape 5** : `KickerMatchAccessCodeServiceDefaultTests` :
  `should_accept_existing_active_code_when_shorter_than_6_characters` (code `"AB12"` actif → renvoyé sans exception).
- [ ] **Étape 6** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 7** : commit `feat(kicker): harden access code checks`.

### Tâche 4 : bornes du filtre des matchs

**Fichiers** :

- Modifier : `KickerMatchController.java`, `PlayerFilterDTO.java`, `PlayerGroupDTO.java`
- Tester : `KickerMatchControllerTests`

- [ ] **Étape 1** : paramètre `@RequestParam(name = "playerIds", required = false) @Size(max = 20) List<UUID>
  playerIds` ; `@Valid @ModelAttribute("filter") PlayerFilterDTO filter`.
- [ ] **Étape 2** : `PlayerFilterDTO.groups` : `@Size(max = 10) List<@Valid PlayerGroupDTO>` ; `PlayerGroupDTO.playerIds`
  : `@Size(max = 20)`. Retirer les `@NotNull` / `@NotEmpty` des deux classes (décision du plan).
- [ ] **Étape 3** : tests : `should_return_400_when_player_ids_exceed_20` (21 UUID → `400`),
  `should_return_400_when_filter_groups_exceed_10` (11 groupes → `400`),
  `should_return_400_when_filter_group_has_more_than_20_players` (21 → `400`),
  `should_list_matches_when_player_ids_count_is_20` (`200`), et le test existant sans filtre reste vert.
- [ ] **Étape 4** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 5** : commit `feat(kicker): bound match filter lists`.

### Tâche 5 : `/players/unlinked` réservé

**Fichiers** :

- Modifier : `PlayerControllerV1.java`, `docs/architecture/api.md`
- Tester : `player_service/controller/PlayerControllerV1Tests` (créer)

- [ ] **Étape 1** : `@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")` et `@SecurityRequirement(name = "bearerAuth")`
  sur `getUnassociatedPlayers`.
- [ ] **Étape 2** : tests `should_return_401_when_listing_unlinked_players_without_token`,
  `should_return_403_when_user_lists_unlinked_players`, `should_list_unlinked_players_when_moderator`,
  `should_list_unlinked_players_when_admin`, plus `should_list_players_without_token` (`GET /api/v1/players` reste
  public).
- [ ] **Étape 3** : `api.md` : ligne `unlinked` → `ADMIN`, `MODERATOR`, avec la mention de l'exception à la règle des
  `GET` publics (écart accepté du brief).
- [ ] **Étape 4** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 5** : commit `feat(players): restrict unlinked players to moderators and admins`.

### Tâche 6 : provisioning durci

**Fichiers** :

- Créer : `common/config/IdentityProvisioningProperties.java`, `user_service/service/IdentityProvisioningService.java`,
  `user_service/service/impl/IdentityProvisioningServiceDefault.java`, `user_service/dto/IdentityUserProvisionRequestDTO.java`,
  `user_service/exception/InvalidProvisioningSecretException.java`
- Modifier : `IdentityProvisioningController.java`, `HubscoreApplication.java`, `GlobalExceptionHandler.java`,
  `config/application.example.yml`, `src/test/resources/application-test.yml`, `docs/getting-started.md`
- Tester : `common/config/IdentityProvisioningPropertiesTests`, `user_service/service/IdentityProvisioningServiceDefaultTests`,
  `user_service/controller/IdentityProvisioningControllerTests`

**Interfaces** :

- Fournit :
    - `@ConfigurationProperties("identity") record IdentityProvisioningProperties(String provisioningSecret)` ;
      constructeur compact : `null`, blanc ou moins de 32 caractères → `IllegalArgumentException("identity.provisioning-secret
      (BACKEND_PROVISIONING_SECRET) must be set to at least 32 characters")`, sans la valeur ;
    - `record IdentityUserProvisionRequestDTO(@NotNull UUID identityUserId, @NotBlank @Email @Size(max = 255) String
      email, @Size(max = 255) String firstName, @Size(max = 255) String lastName, UUID playerId)` (mêmes noms de champs
      JSON qu'aujourd'hui) ;
    - `void IdentityProvisioningService.provision(String providedSecret, IdentityUserProvisionRequestDTO request)`,
      `@Transactional`, lève `InvalidProvisioningSecretException` (message `"Invalid provisioning secret"`) → `401`.

- [ ] **Étape 1** : le `record` des propriétés, enregistré dans `@EnableConfigurationProperties` de
  `HubscoreApplication`.
- [ ] **Étape 2** : `IdentityProvisioningServiceDefault` compare avec `MessageDigest.isEqual` sur les octets UTF-8
  (un secret fourni `null` est refusé), puis reprend la logique actuelle du controller (création ou mise à jour de
  l'utilisateur, liaison au joueur). Le controller ne fait plus qu'appeler le service, avec `@Valid @RequestBody`.
- [ ] **Étape 3** : `application.example.yml` : `provisioning-secret: ${BACKEND_PROVISIONING_SECRET:}` ;
  `application-test.yml` : un secret de test de 32 caractères. `getting-started.md` : `BACKEND_PROVISIONING_SECRET`
  obligatoire, au moins 32 caractères, le même que l'identity server local ; plus de valeur par défaut.
- [ ] **Étape 4** : tests unitaires des propriétés : refus de `null`, de `""`, de 31 caractères et de
  `"hubscore-secret"` (message sans la valeur) ; 32 caractères acceptés ;
  `should_fail_startup_without_secret_value_in_message_when_secret_is_weak` (`ApplicationContextRunner` avec
  `identity.provisioning-secret=hubscore-secret` → échec, aucune cause de la chaîne ne contient `hubscore-secret`).
- [ ] **Étape 5** : tests du service : mauvais secret de même longueur → `InvalidProvisioningSecretException` et aucun
  repository appelé ; secret `null` → même exception ; bon secret → utilisateur enregistré et lié au joueur.
- [ ] **Étape 6** : tests MockMvc : bon secret et corps valide → `200` ; mauvais secret → `401` `"Invalid provisioning
  secret"` ; `email` absent ou `identityUserId` absent → `400` ; en-tête absent → `400`.
- [ ] **Étape 7** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 8** : commit `feat(users): harden identity provisioning`.

### Tâche 7 : CORS unique, HSTS et vraie IP du client

**Fichiers** :

- Modifier : `HubscoreApplication.java`, `SecurityConfig.java`, `config/application.example.yml`,
  `docs/architecture/security.md`, `docs/tech-debt.md`
- Tester : `common/config/SecurityConfigTests` (créer)

- [ ] **Étape 1** : `HubscoreApplication` n'implémente plus `WebMvcConfigurer` (suppression de `addCorsMappings`).
  `SecurityConfig.corsConfigurationSource` : `configuration.setMaxAge(3600L)`. `filterChain` :
  `.headers(headers -> headers.httpStrictTransportSecurity(hsts -> hsts.disable()))`.
- [ ] **Étape 2** : `application.example.yml` : `server.forward-headers-strategy: native`.
- [ ] **Étape 3** : tests (`@WebMvcTest` d'un controller existant + `SecurityConfig`) :
    - `should_cache_preflight_for_one_hour_when_origin_is_allowed` : `OPTIONS /api/v1/kicker/matches/public`,
      `Origin: http://localhost:4200`, `Access-Control-Request-Method: POST`, `Access-Control-Request-Headers:
      content-type,authorization` → `200`, `Access-Control-Max-Age: 3600` ;
    - `should_reject_preflight_when_origin_is_not_allowed` (`https://evil.example` → `403`) ;
    - `should_not_send_hsts_when_request_is_secure` (`get(...).secure(true)` → pas de `Strict-Transport-Security`).
- [ ] **Étape 4** : `security.md` : CORS déclaré une fois (Spring Security, `maxAge` 1 h), HSTS posé par nginx,
  `forward-headers-strategy: native` (IP du client, confiance au seul réseau privé), `unlinked`, provisioning durci,
  renvoi vers l'ADR 0010 pour la limitation de débit. `tech-debt.md` : retirer les lignes corrigées (P1
  `RuntimeException` en `400`, secret en `String.equals`, fiche joueur introuvable — garder la partie `getDuoStats`
  `.get()` ; P2 `@Validated`, erreurs de Spring MVC, controllers qui appellent un repository : retirer
  `IdentityProvisioningController` ; P3 CORS en double) ; ajouter le cache des statistiques publiques (Q11) et le
  formulaire de match limité à 50 joueurs dans kicker-app (Q21).
- [ ] **Étape 5** : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `feat(security): single CORS config, preflight cache and forwarded client ip`.

### Tâche 8 : règles nginx du bloc hubscore (`vps-infra`)

**Fichiers** :

- Créer : `nginx/snippets/hubscore-http.conf`, `nginx/snippets/hubscore-server.conf`
- Modifier : `nginx/nginx.conf`, `nginx/conf.d/api.conf`, `compose.yml`, `env/hubscore-service/application.yml.example`,
  `env/hubscore-service/hubscore.env.example`, `env/identity-service/identity-server.env.example`

**Interfaces** :

- Fournit : `upstream hubscore_api` attendu par `hubscore-server.conf` ; zones `hubscore_global` et `hubscore_code`.

- [ ] **Étape 1** : `hubscore-http.conf` : `map $request_method $hubscore_global_key { OPTIONS ""; default
  $binary_remote_addr; }`, `map $request_method $hubscore_code_key { POST $binary_remote_addr; default ""; }`,
  `limit_req_zone $hubscore_global_key zone=hubscore_global:10m rate=10r/s;`,
  `limit_req_zone $hubscore_code_key zone=hubscore_code:10m rate=10r/m;`. Inclus dans `nginx.conf` avant
  `conf.d/*.conf`.
- [ ] **Étape 2** : `hubscore-server.conf` :
    - `server_tokens off; client_max_body_size 16k; limit_req_status 429;` et HSTS
      `add_header Strict-Transport-Security "max-age=300" always;` ;
    - `error_page 413 @hubscore_413;` au niveau `server` ;
    - `location /` : `limit_req zone=hubscore_global burst=30 nodelay;`, `error_page 429 @hubscore_429_global;`, proxy
      vers `http://hubscore_api` avec `Host`, `X-Real-IP $remote_addr`, `X-Forwarded-For $remote_addr`,
      `X-Forwarded-Proto $scheme` ;
    - `location = /api/v1/kicker/matches/public` : les deux `limit_req` (global, puis `hubscore_code burst=10 nodelay`),
      `error_page 429 @hubscore_429_code;`, même proxy ;
    - `location ^~ /api/internal/` : `404` JSON `{"message":"Not found","errors":{}}` ;
    - locations nommées : `@hubscore_429_global` (`Retry-After: 1`), `@hubscore_429_code` (`Retry-After: 6`), corps
      `{"message":"Too many requests","errors":{}}` ; `@hubscore_413`, corps `{"message":"Payload too large","errors":{}}` ;
      toutes en `default_type application/json`, avec `Access-Control-Allow-Origin: *`,
      `Access-Control-Expose-Headers: Retry-After` et le HSTS, en `add_header ... always` (un `add_header` dans une
      `location` masque ceux du `server`).
- [ ] **Étape 3** : `api.conf` : `upstream hubscore_api { server hubscore-backend:8080; }` et, dans le bloc
  `api.hubscore` seulement, `include /etc/nginx/snippets/hubscore-server.conf;` à la place de sa `location /`.
  `compose.yml` : montage `./nginx/snippets:/etc/nginx/snippets:ro`.
- [ ] **Étape 4** : `application.yml.example` : `server.forward-headers-strategy: native` ; `hubscore.env.example` :
  commentaire « au moins 32 caractères, même valeur que l'entrée hubscore de l'identity server » ;
  `identity-server.env.example` : commentaire sur l'URL de provisioning par le réseau Docker
  (`http://hubscore-backend:8080/api/internal/identity-users`).
- [ ] **Étape 5** : vérifier : relecture du diff (blocs squash et auth intacts). La syntaxe des snippets se prouve
  par le `nginx -t` du banc (tâche 9) ; celle de la conf complète, qui demande les certificats, par `nginx -t` sur le
  VPS (checklist de déploiement).
- [ ] **Étape 6** : commit `feat(nginx): rate limit and harden the hubscore api`.

### Tâche 9 : banc local et script de vérification (`vps-infra`)

**Fichiers** :

- Créer : `local/hubscore/compose.yml`, `local/hubscore/nginx.conf`, `local/hubscore/check.sh`,
  `local/hubscore/README.md`

**Interfaces** :

- Utilise : les deux snippets et `upstream hubscore_api` (tâche 8).

- [ ] **Étape 1** : `compose.yml` : un service `nginx:alpine`, port `8088:80`, `extra_hosts:
  host.docker.internal:host-gateway`, montages `../../nginx/snippets` et `./nginx.conf`. `nginx.conf` : `http` qui
  inclut `hubscore-http.conf`, `upstream hubscore_api { server host.docker.internal:8080; }` et un `server` sur le
  port 80 qui inclut `hubscore-server.conf`.
- [ ] **Étape 2** : `check.sh` (bash, `curl`, sortie `PASS` / `FAIL` par vérification, code de sortie non nul en cas
  d'échec), contre `http://localhost:8088` avec l'API de `make dev` démarrée :
    1. `nginx -t` dans le conteneur ;
    2. 50 `GET /api/v1/ping` en parallèle → au moins un `429` ; ce `429` a `Content-Type: application/json`,
       `Retry-After: 1`, `Access-Control-Allow-Origin: *`, `Access-Control-Expose-Headers: Retry-After` et le corps
       `Too many requests` ; après `sleep 1`, un `GET` → `200` ;
    3. 60 `OPTIONS` en parallèle avec `Origin: http://localhost:5173` → aucun `429` ;
    4. après `sleep 4`, 15 `POST /api/v1/kicker/matches/public` séquentiels → au moins un `429` avec `Retry-After: 6`,
       puis un `GET` → `200`, puis après `sleep 6` un `POST` → pas `429` ;
    5. `POST` de 16 385 octets → `413` JSON avec les en-têtes CORS ; `POST` de 16 384 octets → pas `413` ;
    6. `POST /api/internal/identity-users` → `404` ;
    7. `Strict-Transport-Security: max-age=300` présent et en-tête `Server` sans numéro de version.
- [ ] **Étape 3** : `README.md` : prérequis (`make dev` dans hubscore, Docker), lancement (`docker compose up -d`,
  `./check.sh`), ce que le banc ne prouve pas (TLS, blocs squash et auth), et le `Retry-After: 6` renvoyé même quand
  c'est la zone globale qui refuse un `POST` de saisie par code.
- [ ] **Étape 4** : vérifier : `make dev` (hubscore), puis `docker compose up -d` et `./check.sh` dans
  `local/hubscore` → toutes les lignes `PASS`. Lire dans `make logs` une ligne `Rejected access code` dont l'IP est
  celle de l'hôte vue par nginx, pas celle du conteneur nginx.
- [ ] **Étape 5** : commit `test(nginx): add a local bench for the hubscore api rules`.

### Tâche 10 : dette de `vps-infra`

**Fichiers** :

- Créer : `docs/tech-debt.md` (dans `vps-infra`)

- [ ] **Étape 1** : une ligne : les routes `/api/internal/**` de squash et de l'identity server restent joignables
  depuis Internet (Q33) ; action : même `404` que hubscore, après bascule de leurs appels sur le réseau Docker. Une
  ligne : HSTS et limites absents des blocs squash et auth (Q25).
- [ ] **Étape 2** : commit `docs: add tech debt for internal routes exposed by nginx`.

## Tâches de correction (revue de code avant validation du journal)

Ajoutées après le `/code-review` du 2026-12-21, à la demande de l'utilisateur (points 1, 2 et 5 de la revue). Les
points 1 et 2 sont des régressions de la tâche 2 : le handler `RuntimeException` → `400` qui les masquait a disparu.

### Tâche 11 : scores obligatoires à la création d'un match

**Fichiers** :

- Modifier : `KickerMatchRequestDTO.java`
- Tester : `KickerMatchControllerTests`

- [ ] **Étape 1** : test MockMvc `should_return_400_when_score_is_missing` (`POST /kicker/matches/public` et
  `POST /kicker/matches` sans `scoreA`) → `400`, `$.errors.scoreA` présent, service jamais appelé. Il échoue (`500`).
- [ ] **Étape 2** : `@NotNull` sur `scoreA` et `scoreB`. Pas de borne de valeur : la règle « un score vaut 10 » n'est
  pas vérifiée aujourd'hui, l'ajouter changerait le contrat avec kicker-app (hors périmètre).
- [ ] **Étape 3** : `./mvnw -B test` → `BUILD SUCCESS` ; commit `fix(kicker): require both scores to create a match`.

### Tâche 12 : index de filtre hors limite → `400`

**Fichiers** :

- Modifier : `GlobalExceptionHandler.java`
- Tester : `KickerMatchControllerTests`

- [ ] **Étape 1** : test MockMvc `should_return_400_when_filter_index_is_out_of_bounds`
  (`GET /kicker/matches?filter.groups[100000].playerIds[0]=<uuid>`) → `400`, message sans la valeur saisie. Il échoue
  (`500`).
- [ ] **Étape 2** : handler `InvalidPropertyException` → `400` `"Invalid value for parameter '<propertyName>'"`
  (même message que `handleTypeMismatch`), sans trace d'erreur.
- [ ] **Étape 3** : `./mvnw -B test` → `BUILD SUCCESS` ; commit `fix(errors): return 400 for out of bounds request
  parameters`.

### Tâche 13 : provisioning, secret vérifié avant le corps

**Fichiers** :

- Modifier : `IdentityProvisioningController.java`, `IdentityProvisioningServiceDefault.java`,
  `GlobalExceptionHandler.java`
- Tester : `IdentityProvisioningControllerTests`, `IdentityProvisioningServiceDefaultTests`

**Interfaces** : `IdentityProvisioningService.provision(String, IdentityUserProvisionRequestDTO)` inchangée ;
`ConstraintViolationException` → `400` `"Validation failed"` avec `errors` (champ → premier message).

- [ ] **Étape 1** : le controller retire `@Valid` du corps et rend l'en-tête du secret facultatif
  (`required = false`) : sans secret, le service répond `401` au lieu du `400` de Spring.
- [ ] **Étape 2** : le service vérifie le secret, puis valide le corps avec le `jakarta.validation.Validator` injecté
  et lève `ConstraintViolationException` s'il y a des violations.
- [ ] **Étape 3** : `GlobalExceptionHandler` traduit `ConstraintViolationException` au format des autres erreurs de
  validation.
- [ ] **Étape 4** : tests. Service : corps invalide + mauvais secret → `InvalidProvisioningSecretException`, aucune
  écriture ; corps invalide + bon secret → `ConstraintViolationException`, aucune écriture. Controller : sans en-tête →
  `401` ; `{}` sans secret → `401` sans `errors` ; violation levée par le service → `400` avec `$.errors.email`.
- [ ] **Étape 5** : `./mvnw -B test` → `BUILD SUCCESS` ; commit `fix(users): check the provisioning secret before the
  request body`.
