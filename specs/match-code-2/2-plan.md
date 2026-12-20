# Plan : création et compteur d'usages des codes d'accès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : dans la conversation (7 tâches, dont 1 de correction après vérification)

**Objectif** : un admin peut créer un code d'accès (créateur enregistré, `201`, doublon en `409`), un match enregistré
par code met à jour le compteur d'usages du code, et un match créé connecté garde son créateur.

**Approche** : on reproduit d'abord le bug du compteur par un test PostgreSQL, puis on retire le `flush()` / `clear()`
de `SeasonalKickerEloService.updatePlayerElo`, qui détache le code d'accès chargé avant la création du match. Ensuite,
l'utilisateur courant est résolu depuis le `Jwt` (`jwt.getSubject()` → `Users`) par une nouvelle méthode de
`UserService`, dans les deux controllers. Le doublon de code passe par une exception nommée traduite en `409`.

## Contraintes globales

- Message imposé du doublon : `"Access code already exists"` → `409`, format `ApiErrorResponseDTO`, sans texte SQL.
- Création d'un code : `201`, corps `KickerMatchAccessCodeResponseDTO` inchangé (dates en millisecondes), **sans**
  en-tête `Location` (écart accepté, Q4 du brief).
- Droits inchangés : `@PreAuthorize("hasRole('ADMIN')")` sur le controller des codes ; sans jeton `401`, `USER` `403`.
- Aucune migration, aucun changement de contrat de `POST /api/v1/kicker/matches` ni de `/public` (`201` inchangés).
- Règle de test du profil : chaque service modifié a son test unitaire, chaque endpoint modifié son test MockMvc
  (nominal, validation, droits). Noms `should_<comportement>_when_<condition>`, fabriques de `testutil/`.
- Preuve : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, **Docker démarré** (sinon le test PostgreSQL est ignoré).

## Décisions du plan

- **Refus de rôle en `403` (Q3)** : déjà en place sur `dev` (`GlobalExceptionHandler.rethrowSecurityException`, livré
  par #62). Aucun code à écrire : le `403` est seulement prouvé par le test MockMvc de la tâche 5.
- **Résolution de l'utilisateur courant dans le controller**, via `UserService.findByIdentityUserId(UUID)` : le
  controller n'appelle pas de repository, et le service métier reçoit un `Users` comme aujourd'hui (signatures
  `createMatch` et `createCode` inchangées sur ce point).
- **Jeton sans compte hubscore à la création d'un code** : `AccessDeniedException("No hubscore account")` levée dans le
  controller → `403` par Spring Security. Le brief dit que ce cas ne peut pas se produire ; ce choix évite de retomber
  sur l'erreur de contrainte `created_by` s'il se produisait quand même.
- **Date de dernière utilisation = date du match** (scénario 2 du brief) : `markUsed(Timestamp usedAt)` reçoit
  `match.getCreatedAt()`, au lieu de lire l'horloge système dans l'entité.
- **Doublon en concurrence** : `saveAndFlush` dans `createCode`, et `DataIntegrityViolationException` traduite en
  `KickerMatchAccessCodeAlreadyExistsException`. Le créateur étant toujours fourni, la seule contrainte qui peut alors
  échouer est l'unicité de `code` ; on ne lit pas le nom de la contrainte (différent entre H2 et PostgreSQL).
- **Retrait de l'`EntityManager`** de `SeasonalKickerEloService` (constructeur compris) avec le `flush()` / `clear()`
  (Q2). Repli prévu par le brief si le test PostgreSQL échoue pour une autre raison : appeler `markCodeUsed` avant
  `createMatch`, garder le vidage et laisser la ligne de dette.

## Points de vigilance

1. Match 2 contre 2 par code : quatre joueurs passent par `updatePlayerElo` sans vidage du contexte, dont des joueurs
   sans ligne `player_kicker_informations` → une seule ligne par joueur, ELO courant global et saisonnier justes
   (vérifié en tâche 1).
2. Création de match par code qui échoue (joueur inconnu) → transaction annulée, `usage_count` reste à 0 (vérifié en
   tâche 1, sur PostgreSQL, et par le test unitaire de la tâche 1).
3. Utilisateur connecté sans compte hubscore qui crée un match → `201`, `createdBy` à `null` (vérifié en tâche 3).
4. Code demandé en minuscules alors qu'il existe en majuscules → `409` (déjà couvert par la normalisation ; le test de
   doublon de la tâche 4 utilise un code en minuscules).
5. Un `USER` qui crée un code → `403` et service jamais appelé (vérifié en tâche 5).

## Carte des fichiers

Racine Java : `src/main/java/com/leogouchon/hubscore/` (abrégée `main/`) ; tests : `src/test/java/com/leogouchon/hubscore/` (`test/`).

| Fichier | Action | Responsabilité |
| ------- | ------ | -------------- |
| `main/kicker_match_service/service/impl/SeasonalKickerEloService.java` | modifier | retirer `flush()` / `clear()` et l'`EntityManager` |
| `main/kicker_match_service/entity/KickerMatchAccessCode.java` | modifier | `markUsed(Timestamp usedAt)` |
| `main/kicker_match_service/service/KickerMatchAccessCodeService.java` | modifier | `markCodeUsed(code, usedAt)` |
| `main/kicker_match_service/service/impl/KickerMatchAccessCodeServiceDefault.java` | modifier | `markCodeUsed` daté ; doublon → exception nommée |
| `main/kicker_match_service/service/impl/KickerMatchServiceDefault.java` | modifier | passer la date du match à `markCodeUsed` |
| `main/kicker_match_service/exception/KickerMatchAccessCodeAlreadyExistsException.java` | créer | conflit de code (`409`) |
| `main/common/config/GlobalExceptionHandler.java` | modifier | traduire le conflit de code en `409` |
| `main/user_service/service/UserService.java` et `impl/UserServiceDefault.java` | modifier | `findByIdentityUserId(UUID)` |
| `main/kicker_match_service/controller/KickerMatchController.java` | modifier | créateur depuis le `Jwt` |
| `main/kicker_match_service/controller/KickerMatchAccessCodeController.java` | modifier | créateur depuis le `Jwt`, `201`, OpenAPI |
| `test/kicker_match_service/service/KickerMatchServiceDefaultAccessCodeUsageTests.java` | créer | test PostgreSQL de bout en bout |
| `test/kicker_match_service/service/SeasonalKickerEloServiceTests.java` | modifier | constructeur sans `EntityManager` |
| `test/kicker_match_service/service/KickerMatchServiceDefaultPublicCreateTests.java` | modifier | date transmise ; échec sans usage |
| `test/kicker_match_service/service/KickerMatchAccessCodeServiceDefaultTests.java` | modifier | `markCodeUsed` daté ; doublons |
| `test/user_service/service/UserServiceDefaultTests.java` | créer | `findByIdentityUserId` |
| `test/kicker_match_service/controller/KickerMatchControllerTests.java` | modifier | créateur transmis, `401` |
| `test/kicker_match_service/controller/KickerMatchAccessCodeControllerTests.java` | créer | `201`, `400`, `409`, `401`, `403` |
| `docs/tech-debt.md` | modifier | retirer les deux lignes corrigées (l. 24 et 25) |
| `docs/conventions/api-design.md`, `docs/conventions/testing.md` | modifier | lignes « État » à jour |
| `docs/architecture/api.md`, `docs/architecture/elo-and-stats.md` | modifier | statuts de création d'un code, date d'usage |

---

### Tâche 1 : compteur d'usages d'un code (reproduction puis correctif)

**Fichiers** :

- Créer : `test/kicker_match_service/service/KickerMatchServiceDefaultAccessCodeUsageTests.java`
- Modifier : `SeasonalKickerEloService.java`, `KickerMatchAccessCode.java`, `KickerMatchAccessCodeService.java`,
  `KickerMatchAccessCodeServiceDefault.java`, `KickerMatchServiceDefault.java`, `docs/tech-debt.md`,
  `docs/architecture/elo-and-stats.md`
- Tester : `SeasonalKickerEloServiceTests.java`, `KickerMatchServiceDefaultPublicCreateTests.java`,
  `KickerMatchAccessCodeServiceDefaultTests.java`

**Interfaces** :

- Fournit : `KickerMatchAccessCode.markUsed(Timestamp usedAt)` ;
  `KickerMatchAccessCodeService.markCodeUsed(KickerMatchAccessCode accessCode, Timestamp usedAt)`.

- [ ] **Étape 1** : test PostgreSQL `KickerMatchServiceDefaultAccessCodeUsageTests`, même mise en place que
  `KickerMatchServiceDefaultAchievementTests` (`@SpringBootTest(properties = "spring.config.location=classpath:/")`,
  profils `test` + `postgres`, `@Testcontainers(disabledWithoutDocker = true)`, sans `@Transactional`, `TRUNCATE`
  des tables de match, d'ELO, de succès, `kicker_match_access_codes`, `players` et `users` en `@BeforeEach`, joueurs A,
  B, C, D par `insertPlayer`). Le code est créé par `KickerMatchAccessCodeService.createCode("PUBLIC1", 8, null, admin)`,
  `admin` enregistré par `UserRepository.save(new Users("admin@mail.com"))`.
    - `should_count_usage_when_match_is_created_with_code` : `createMatchWithCode("public1", 2 contre 2 A,B / C,D, 10-6)`
      → en base `usage_count = 1`, `last_used_at` = `created_at` du match ; 4 lignes `kicker_elo` et 4
      `kicker_elo_seasonal` pour le match ; pour chaque joueur (premier match de la saison), `elo_after_match` global
      = saisonnier, et `player_kicker_informations` (ELO courant global et saisonnier) = cet `elo_after_match` ;
      succès `MATCHES_PLAYED` à `1` pour les quatre joueurs (lecture comme dans le test des succès).
    - `should_count_two_usages_when_two_matches_use_the_same_code` : deux `createMatchWithCode` successifs → `usage_count = 2`.
    - `should_not_count_usage_when_match_creation_fails` : joueur 1 de l'équipe A inconnu → exception, `usage_count = 0`,
      `last_used_at` nul, aucun match en base.
- [ ] **Étape 2** : vérifier que le premier test **échoue** (`usage_count` à 0) avec Docker : `./mvnw -B test
  -Dtest=KickerMatchServiceDefaultAccessCodeUsageTests`. Noter le résultat dans le journal.
- [ ] **Étape 3** : `SeasonalKickerEloService` : supprimer `entityManager.flush()` / `entityManager.clear()` dans
  `updatePlayerElo`, le champ et le paramètre `EntityManager` du constructeur ; adapter `SeasonalKickerEloServiceTests.setUp`.
- [ ] **Étape 4** : `KickerMatchAccessCode.markUsed(Timestamp usedAt)` (incrémente `usageCount`, `lastUsedAt = usedAt`) ;
  `markCodeUsed(accessCode, usedAt)` dans l'interface et `Default` ; `createMatchWithCode` appelle
  `markCodeUsed(accessCode, match.getCreatedAt())` après `createMatch` (ordre inchangé).
- [ ] **Étape 5** : tests unitaires :
    - `KickerMatchAccessCodeServiceDefaultTests.should_mark_code_used` → `should_mark_code_used_at_given_date` :
      `usageCount` = 1, `lastUsedAt` = la date passée ;
    - `KickerMatchServiceDefaultPublicCreateTests` : le test existant vérifie `markCodeUsed(accessCode, match.getCreatedAt())` ;
      nouveau `should_not_mark_code_used_when_match_creation_fails` : `playerService.getPlayer` vide pour le joueur 1A →
      `IllegalArgumentException`, `verify(accessCodeService, never()).markCodeUsed(any(), any())`.
- [ ] **Étape 6** : doc : retirer la ligne 25 de `docs/tech-debt.md` ; dans `docs/architecture/elo-and-stats.md`
  (section « Codes d'accès »), préciser « son compteur d'usages augmente et sa date de dernière utilisation prend la
  date du match ».
- [ ] **Étape 7** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 0 échec, les 3 tests PostgreSQL
  exécutés (pas `Skipped`). Si un test d'ELO ou de succès échoue à cause du retrait du vidage : appliquer le repli
  (Décisions du plan) et s'arrêter pour en parler à l'utilisateur.
- [ ] **Étape 8** : commit `fix(kicker): count access code usage when a match is created`.

### Tâche 2 : retrouver un utilisateur par son identifiant d'identité

**Fichiers** :

- Modifier : `main/user_service/service/UserService.java`, `main/user_service/service/impl/UserServiceDefault.java`
- Tester : `test/user_service/service/UserServiceDefaultTests.java` (créer)

**Interfaces** :

- Fournit : `Optional<Users> UserService.findByIdentityUserId(UUID identityUserId)`, `@Transactional(readOnly = true)`
  (Spring), qui délègue à `UserRepository.findByIdentityUserId`.

- [ ] **Étape 1** : déclarer et implémenter la méthode.
- [ ] **Étape 2** : tests `should_return_user_when_identity_user_id_is_known` (repository mocké → l'`Optional`
  contient le même `Users`) et `should_return_empty_when_identity_user_id_is_unknown`.
- [ ] **Étape 3** : vérifier : `./mvnw -B test -Dtest=UserServiceDefaultTests` → 2 tests verts.
- [ ] **Étape 4** : commit `feat(user): find a user by identity user id`.

### Tâche 3 : créateur d'un match créé connecté

**Fichiers** :

- Modifier : `KickerMatchController.java`, `docs/tech-debt.md`, `docs/conventions/api-design.md`
- Tester : `KickerMatchControllerTests.java`

**Interfaces** :

- Utilise : `UserService.findByIdentityUserId(UUID)` (tâche 2).

- [ ] **Étape 1** : `createMatch(@Valid @RequestBody KickerMatchRequestDTO matchRequest, @AuthenticationPrincipal Jwt jwt)` ;
  créateur = `userService.findByIdentityUserId(UUID.fromString(jwt.getSubject())).orElse(null)`, passé à
  `matchService.createMatch(...)`. `UserService` injecté par le constructeur.
- [ ] **Étape 2** : tests MockMvc (`@MockitoBean UserService` ajouté) :
    - `should_pass_creator_when_signed_in_user_creates_match` : `jwt().jwt(j -> j.subject(<uuid>))` + `ROLE_USER`,
      `userService` renvoie un `Users` → `201`, `matchService.createMatch(..., sameInstance(user))` ;
    - `should_create_match_without_creator_when_token_has_no_hubscore_account` : `userService` vide → `201`, créateur `null` ;
    - `should_return_unauthorized_when_creating_match_without_token` : `401`, `verifyNoInteractions(matchService)`.
- [ ] **Étape 3** : doc : dans `docs/tech-debt.md`, ligne 24, retirer `KickerMatchController.createMatch` (la ligne
  disparaît en tâche 5) ; dans `docs/conventions/api-design.md`, « État » de la section droits : retirer
  `KickerMatchController`.
- [ ] **Étape 4** : vérifier : `./mvnw -B test -Dtest=KickerMatchControllerTests` → tous verts.
- [ ] **Étape 5** : commit `fix(kicker): record the creator of a match created by a signed-in user`.

### Tâche 4 : doublon de code d'accès en `409`

**Fichiers** :

- Créer : `main/kicker_match_service/exception/KickerMatchAccessCodeAlreadyExistsException.java`
- Modifier : `KickerMatchAccessCodeServiceDefault.java`, `GlobalExceptionHandler.java`
- Tester : `KickerMatchAccessCodeServiceDefaultTests.java`

**Interfaces** :

- Fournit : `KickerMatchAccessCodeAlreadyExistsException extends RuntimeException`, constructeur `(String message)` ;
  `GlobalExceptionHandler` la traduit en `409` `ApiErrorResponseDTO(e.getMessage())`.

- [ ] **Étape 1** : dans `resolveCode`, le doublon détecté à l'avance lève
  `new KickerMatchAccessCodeAlreadyExistsException("Access code already exists")` (au lieu d'`IllegalArgumentException`).
- [ ] **Étape 2** : dans `createCode`, `accessCodeRepository.saveAndFlush(...)` ; une `DataIntegrityViolationException`
  est traduite en la même exception, même message.
- [ ] **Étape 3** : handler dédié dans `GlobalExceptionHandler`, `HttpStatus.CONFLICT`.
- [ ] **Étape 4** : tests unitaires (le `when(repository.save…)` existant passe à `saveAndFlush`) :
    - `should_reject_duplicate_custom_code` : code demandé `"taken"`, `existsByCode("TAKEN")` vrai →
      `KickerMatchAccessCodeAlreadyExistsException`, message `"Access code already exists"`, jamais de `saveAndFlush` ;
    - `should_reject_duplicate_code_when_created_concurrently` : `existsByCode` faux, `saveAndFlush` lève
      `DataIntegrityViolationException` → même exception, même message.
- [ ] **Étape 5** : vérifier : `./mvnw -B test -Dtest=KickerMatchAccessCodeServiceDefaultTests` → tous verts.
- [ ] **Étape 6** : commit `fix(kicker): answer 409 when an access code already exists`.

### Tâche 5 : création d'un code par l'admin connecté, en `201`

**Fichiers** :

- Modifier : `KickerMatchAccessCodeController.java`, `docs/tech-debt.md`, `docs/conventions/api-design.md`,
  `docs/conventions/testing.md`, `docs/architecture/api.md`
- Tester : `test/kicker_match_service/controller/KickerMatchAccessCodeControllerTests.java` (créer)

**Interfaces** :

- Utilise : `UserService.findByIdentityUserId(UUID)` (tâche 2), `KickerMatchAccessCodeAlreadyExistsException` (tâche 4).

- [ ] **Étape 1** : `createCode(@Valid @RequestBody KickerMatchAccessCodeCreateRequestDTO request, @AuthenticationPrincipal Jwt jwt)` ;
  créateur = `userService.findByIdentityUserId(...)`, sinon `throw new AccessDeniedException("No hubscore account")` ;
  réponse `ResponseEntity.status(HttpStatus.CREATED).body(...)`, sans `Location`. `@Operation(summary = "Create an
  access code")` et un `@ApiResponse` par statut : `201`, `400`, `401`, `403`, `409`.
- [ ] **Étape 2** : `KickerMatchAccessCodeControllerTests`, même mise en place que `KickerMatchControllerTests`
  (`@WebMvcTest`, `@Import(SecurityConfig.class)`, `@MockitoBean` `KickerMatchAccessCodeService`, `UserService`,
  `UserRepository`, `IdentityUserSynchronizer`) :
    - `should_create_code_when_user_is_admin` : `ROLE_ADMIN` + sujet connu → `201`, `$.code` du DTO renvoyé, pas
      d'en-tête `Location`, `createCode(eq("PUBLIC1"), eq(8), isNull(), same(admin))` ;
    - `should_return_bad_request_when_code_is_not_alphanumeric` : code `"AB-12"` → `400`, `$.errors.code` présent, service non appelé ;
    - `should_return_conflict_when_code_already_exists` : service lève l'exception de la tâche 4 → `409`,
      `$.message` = `"Access code already exists"` ;
    - `should_return_unauthorized_when_creating_code_without_token` → `401` ;
    - `should_forbid_code_creation_when_user_is_not_admin` : `ROLE_USER` → `403`, `verifyNoInteractions(accessCodeService)` ;
    - `should_forbid_code_creation_when_token_has_no_hubscore_account` : `ROLE_ADMIN`, `userService` vide → `403`.
- [ ] **Étape 3** : doc : supprimer la ligne 24 de `docs/tech-debt.md` ; `api-design.md` « État » : retirer
  `KickerMatchAccessCodeController` (et la mention `@AuthenticationPrincipal Users` qui n'a plus d'occurrence) ;
  `testing.md` « État » : trois tests de controller, droits testés aussi sur les codes ; `api.md`, ligne
  `POST /api/v1/admin/kicker-match-codes` : « crée un code d'accès (`201`, `409` si le code existe) ».
- [ ] **Étape 4** : vérifier : `./mvnw -B test -Dtest=KickerMatchAccessCodeControllerTests` → 6 tests verts.
- [ ] **Étape 5** : commit `fix(kicker): create access codes for the signed-in admin`.

### Tâche 6 : preuve finale

- [ ] **Étape 1** : `grep -rn "AuthenticationPrincipal Users" src` → aucun résultat.
- [ ] **Étape 2** : `./mvnw -B test` avec Docker démarré → `BUILD SUCCESS`, 0 échec, 0 erreur ; les tests PostgreSQL
  exécutés (dont `KickerMatchServiceDefaultAccessCodeUsageTests`). Noter les compteurs dans le journal.
- [ ] **Étape 3** : pas de commit si rien ne change (les vérifications en conditions réelles relèvent de la phase Vérifier).

## Corrections après vérification

Constat de la revue de la phase Vérifier ([4-verification.md](4-verification.md)) : le test PostgreSQL ne couvre que
des joueurs neufs, donc ni le chemin « ligne `player_kicker_informations` existante » (sans vidage du contexte), ni un
mélange entre ELO global et saisonnier (égaux par construction dans le test actuel). Décision de l'utilisateur :
renforcer le test dans cette PR.

### Tâche 7 : test PostgreSQL avec des joueurs qui ont un historique

**Fichiers** :

- Modifier : `test/kicker_match_service/service/KickerMatchServiceDefaultAccessCodeUsageTests.java`

**Interfaces** :

- Utilise : `TestKickerMatchRows.insertMatch` et `insertEloRows` (`testutil/`).

- [ ] **Étape 1** : nouveau test `should_keep_global_and_seasonal_elo_apart_when_players_have_history` :
    - historique d'une **saison passée** pour A : `insertMatch` (date au trimestre précédent celui de l'horloge du
      test, contre un adversaire créé pour l'occasion) puis `insertEloRows(…, A, 1600, 1550)` ; ligne
      `player_kicker_informations` de A insérée (`1600`, `1550`, `version` 0) ;
    - un 1 contre 1 A contre B créé par `createMatchWithCode` (A et B ont alors une ligne existante dans la saison
      courante), puis le 2 contre 2 A, B contre C, D par code ;
    - vérifier : `usage_count = 2` ; une seule ligne `player_kicker_informations` par joueur ; pour chaque joueur,
      `player_current_elo` = dernier `kicker_elo.elo_after_match` et `player_current_seasonal_elo` = dernier
      `kicker_elo_seasonal.elo_after_match` de la saison courante ; pour A, l'`elo_before_match` global du 1 contre 1
      vaut `1600` et le saisonnier `1500` (nouvelle saison), donc ELO courant global ≠ saisonnier.
- [ ] **Étape 2** : prouver que le test protège : remettre temporairement `entityManager.flush()` / `clear()` dans
  `SeasonalKickerEloService.updatePlayerElo`, ou inverser l'écriture global / saisonnier, et constater l'échec ;
  annuler le changement. Noter le résultat dans le journal.
- [ ] **Étape 3** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 0 échec, 0 ignoré, les 4 tests de
  `KickerMatchServiceDefaultAccessCodeUsageTests` exécutés.
- [ ] **Étape 4** : commit `test(kicker): cover players with history in access code usage test`.
