# Dette technique

Écarts connus entre le code et les [conventions](conventions/README.md), bugs repérés et code mort. Relevé du
2026-11-24, par lecture du code et revue indépendante (les points « à confirmer » n'ont pas encore été reproduits).

**Règles** :

- on ne recopie jamais un pattern listé ici ;
- une PR qui corrige un point le retire de la liste ;
- une PR qui découvre un écart sans le corriger l'ajoute ;
- les chemins sont relatifs à `src/main/java/com/leogouchon/hubscore/` ;
- les correctifs de code se font dans des PR `fix` ou `refactor` dédiées, pas dans une PR de doc.

**Priorités** : **P1** = bug ou risque (sécurité, données), **P2** = écart de convention qui se propage, **P3** =
nettoyage.

## P1 : bugs et risques

| Sujet | Où | Action |
| --- | --- | --- |
| `/api/v1/users` (liste, détail, création, modification, suppression) ouvert à **tout utilisateur connecté** ; corps et réponses en entité `Users` | `user_service/controller/UserController.java` | Réserver à `ADMIN` (ou supprimer ce que kicker-app n'utilise pas), DTO `record` |
| `DELETE /api/v1/players/{id}` (et `POST`) ouvert à tout utilisateur connecté | `player_service/controller/PlayerControllerV1.java` | Décider du rôle requis, `@PreAuthorize` |
| Le refus d'un `@PreAuthorize` (`AuthorizationDeniedException`) est attrapé par le handler `RuntimeException` : `400` au lieu de `403`. Constaté en `make dev` le 2026-12-18 : `DELETE /api/v1/kicker/matches/{id}` et `POST …/recalculate-elo` avec un jeton `USER` → `400` `"Access Denied"` ; aucun test ne le couvre | `common/config/GlobalExceptionHandler.java` | Relancer `AccessDeniedException` et `AuthenticationException` ([ADR 0006](decisions/0006-format-des-erreurs.md)) |
| Toute `RuntimeException` inattendue (NPE, erreur SQL) sort en `400` avec son message brut ; un doublon concurrent (`DataIntegrityViolationException`) aussi, avec le texte SQL | `common/config/GlobalExceptionHandler.java`, `KickerMatchAccessCodeServiceDefault.resolveCode` | `500` générique et log ; `409` pour les conflits ; exceptions nommées |
| `@AuthenticationPrincipal Users` reçoit `null` (le principal est un `Jwt`) : `created_by` des matchs jamais rempli, création de code d'accès probablement en échec (`created_by NOT NULL`, NPE). _À confirmer_ | `KickerMatchController.createMatch`, `KickerMatchAccessCodeController.createCode` | Résoudre l'utilisateur depuis `jwt.getSubject()` ; test MockMvc avec `jwt()` |
| Un match enregistré par code d'accès ne compte pas l'utilisation du code : `usage_count` reste à 0 et `last_used_at` vide (constaté en `make dev` le 2026-12-10). Le calcul de l'ELO saisonnier vide le contexte de persistance (`entityManager.clear()`) entre le chargement du code et `markUsed()`, qui modifie alors une entité détachée ; le test unitaire, avec Mockito, ne le voit pas, et aucun test d'intégration ne couvre `createMatchWithCode` (évaluation des succès comprise) | `KickerMatchServiceDefault.createMatchWithCode`, `SeasonalKickerEloService.updatePlayerElo` | Marquer le code utilisé avant la création du match, ou recharger le code après ; test PostgreSQL de `createMatchWithCode` qui relit `usage_count` et les succès des joueurs |
| Filtre `teamId` des joueurs : `root.get("teamId")` n'existe pas sur `Players`, la requête échoue (400). _À confirmer_ | `player_service/specification/PlayerSpecifications.byTeam` | Joindre `playerTeams.team.id` ; test `@DataJpaTest` |
| Saison d'un match calculée dans le fuseau de la JVM (UTC dans Docker) alors que les filtres de date utilisent `Europe/Paris` : un match du 1er avril à 0 h 30 compte pour le trimestre précédent. _À confirmer_. Les succès suivent la même frontière (écart accepté par le brief des succès) : fin de saison et date d'un podium (`KickerSeason.start` / `end`), passage horaire | `KickerSeason`, `KickerStatServiceDefault` (`Calendar`, `LocalDate.now()`), `KickerAchievementEvaluationServiceDefault` | Fuseau `Europe/Paris` explicite, `Clock` ; test aux frontières de trimestre ; les podiums suivront `KickerSeason` sans autre changement |
| Coupure « semaine dernière » construite avec `Calendar.getInstance()`, qui dépend de la locale de la JVM : avec une semaine qui commence le dimanche, un dimanche, la coupure tombe le lundi **suivant** et `rankLastWeek` / `eloLastWeek` valent les valeurs actuelles | `KickerStatServiceDefault.getGlobalStats`, `getSeasonStats` | `LocalDate` + `TemporalAdjusters.previousOrSame(MONDAY)` depuis le `Clock` ; test un dimanche |
| `lastMatches` d'un classement de saison non filtré par saison : `/season/{year}/{quarter}` renvoie les 5 derniers matchs tous temps confondus | `KickerStatServiceDefault.getSeasonStats` (`getLastFiveResultsByPlayerId`) | Filtrer par saison (requête groupée, voir la ligne N+1) |
| Secret de provisioning comparé avec `String.equals` (comparaison non constante) | `user_service/controller/IdentityProvisioningController.java` | `MessageDigest.isEqual` |
| Ordre des matchs enregistrés au même instant non garanti : le recalcul de l'ELO et la pagination trient par `created_at` seul (98 matchs importés partagent le même instant), l'ELO de ces matchs peut changer d'un recalcul à l'autre, et la liste paginée peut renvoyer un match sur deux pages et en omettre un autre (constaté en `make dev` le 2026-12-18 : 1 475 identifiants uniques sur 1 502 matchs relus page à page). La chance de victoire n'est pas touchée (matchs du même instant sans effet mutuel) | `KickerMatchRepository.getAllByOrderByCreatedAtAsc`, `KickerMatchServiceDefault.getMatches` | Trier aussi par `id` ; test de deux recalculs identiques avec des matchs du même instant |
| Fiche ou duo d'un joueur introuvable : `RuntimeException` (400) ou `.get()` sur un `Optional` vide | `KickerStatServiceDefault.getPlayerStats`, `getDuoStats` | Lever `PlayerNotFoundException` (existe désormais, traduite en `404`) ; pas de `.get()` |

## P2 : migration vers les conventions

| Sujet | Où | Action |
| --- | --- | --- |
| Entités JPA exposées dans l'API | `PlayerControllerV1` (liste, détail, `unlinked`), `MeResponseDTO`, `UserResponseDTO`, `UserController` | DTO `record` de réponse |
| `@Setter` de classe sur toutes les entités (modèle anémique : `setStatus(ACTIVE)` contourne `revoke()`, `setPlayer2A(null)` casse 1 contre 1 / 2 contre 2) | `*/entity/` | Méthodes d'intention, setters retirés au fil des PR |
| La création d'un match écrit `player_kicker_informations` par le repository de `player_service` | `GlobalKickerEloService.calculateElo`, `SeasonalKickerEloService.calculateElo` | Passer par `PlayerService` |
| `@Validated` sur les controllers : validation par proxy, `ConstraintViolationException` sortie en `400` brut, sans `errors` | `KickerMatchController`, `KickerStatsController`, `PlayerControllerV1`, `UserController` | Retirer ; traduire `HandlerMethodValidationException` |
| Erreurs de Spring MVC (JSON illisible, paramètre manquant, `405`) sous trois formats ; paramètre mal typé traduit par un `@ExceptionHandler` ciblé (écart accepté par le brief des succès, message générique) ; `EntityNotFoundException` et `ResponseStatusException` au lieu d'exceptions nommées | `GlobalExceptionHandler`, services et controllers | Étendre `ResponseEntityExceptionHandler` ([ADR 0006](decisions/0006-format-des-erreurs.md)) et y fondre le handler de `MethodArgumentTypeMismatchException` (sinon handlers ambigus au démarrage) |
| `open-in-view` actif (défaut), 13 relations `@ManyToOne` / `@OneToOne` en `EAGER` (5 sur `KickerMatches`), `readOnly` seulement sur `KickerStatServiceDefault.getGlobalStats` | `config/application.example.yml`, `*/entity/`, services | `open-in-view: false`, `LAZY`, `JOIN FETCH` ciblés, `readOnly = true` |
| Formats de date mélangés dans l'API : ISO (matchs, historique d'ELO) et millisecondes (codes d'accès, filtre `date`) ; `Date`, `Timestamp`, `Calendar` au lieu de `java.time` ; colonnes `TIMESTAMP` sans fuseau ; `Clock` injecté seulement dans `KickerStatServiceDefault.getGlobalStats` | `KickerMatchAccessCode*DTO`, `KickerMatchController.getMatches`, `KickerMatchResponseDTO`, `EloHistoryDTO`, migrations | ISO et `Instant`, en coordination avec kicker-app (`KickerMatchAccessCode.type.ts`) |
| DTO en classes Lombok (`@Getter @Setter`) | la plupart des `dto/` | `record` quand le DTO est touché |
| Requêtes natives mappées directement sur des DTO de l'API | `KickerMatchRepository`, `KickerEloRepository`, `KickerEloSeasonalRepository` | Projections dans `repository/projection/` |
| Controllers qui appellent un repository | `MeController`, `RoleController`, `IdentityProvisioningController` | Passer par un service |
| Services sans interface ; HTTP dans un service (`ResponseStatusException`) | `InvitationService`, `IdentityUserSynchronizer` | Interface + `XxxServiceDefault`, exceptions nommées |
| Injection : `@Autowired` redondant, `@Value` sur des champs ; `identity.*` lu par `@Value` dans trois classes ; pas de `@ConfigurationPropertiesScan` | `SecurityConfig`, `InvitationService`, `IdentityProvisioningController`, `HubscoreApplication` | `record IdentityProperties` validé, scan des propriétés |
| Bean instancié avec `new` ou injecté par sa classe concrète | `EloMatrixServiceDefault` | Injecter `EloCalculatorService` |
| `try/catch` qui renvoie une `RuntimeException` générique ; `throws RuntimeException` | `UserServiceDefault.deleteUser`, `PlayerServiceDefault.createPlayer`, `MeController` | Exceptions nommées, pas d'enveloppe |
| Seed de dev en migration versionnée `V9999` : toute nouvelle migration est ignorée sur une base locale qui l'a chargé | `src/main/resources/db/dev-data/V9999__seed_dev_data.sql` | `R__seed_dev_data.sql` idempotent (ou callback `afterMigrate`) |
| springdoc 2.5.0 annoncé incompatible avec Spring Boot 3.4 (`/v3/api-docs` en erreur dès qu'un `@RestControllerAdvice` existe). _À confirmer_ | `pom.xml` | springdoc 2.7 ou 2.8 |
| Requêtes dans des boucles (N+1) | `KickerStatServiceDefault` (`getLastFiveResultsByPlayerId` par joueur, `getPlayer` par duo) | Une requête groupée |
| Code dupliqué entre classement global et saisonnier, et dans le calcul de l'ELO d'un match à sa création (global et saisonnier) | `KickerStatServiceDefault`, `GlobalKickerEloService.calculateElo`, `SeasonalKickerEloService.calculateElo` | Factoriser le classement ; la création utilise `EloCalculatorService.calculateDeltas`, comme le recalcul |
| Annotations Jackson sur des entités ; constructeurs publics sans argument | `Players`, `PlayerTeam`, `KickerMatches`, `Teams`… | À retirer une fois les entités plus exposées |
| Tests : un seul test de controller, filtres désactivés, aucun test de droit ; `spring-security-test` absent ; `@TestPropertySource` au lieu du profil `test` | `src/test/`, `pom.xml` | Voir `conventions/testing.md` |
| Champs dépréciés `deltaElo`, `deltaEloSeasonal` dans les matchs | `KickerMatchResponseDTO` | Retirer quand kicker-app ne les lit plus |

## P3 : nettoyage et nommage

| Sujet | Où | Action |
| --- | --- | --- |
| **Nommage non standard Java, conservé volontairement** ([ADR 0004](decisions/0004-organisation-par-domaine.md)) : packages en snake_case (`kicker_match_service`, `controller_params`), entités au pluriel (`Players`, `KickerMatches`) | tout `src/` | Ne rien faire sans nouvel ADR ; si renommage, PR dédiée |
| Noms devenus trompeurs : préfixe `Kicker` inutile depuis le retrait du squash (classes et tables, succès compris) ; `KickerEloRecalculationService` gère aussi la création d'un match et les succès, pas seulement le recalcul de l'ELO | `kicker_match_service/`, tables `kicker_*` | Renommage global dans une PR dédiée, avec un ADR ([ADR 0004](decisions/0004-organisation-par-domaine.md)) |
| Restes du squash : flags `isSquash`, paramètre `sport=squash`, fichier `MatchesControllerTests.java~` suivi par Git | `Teams`, `TeamResponseDTO`, `PlayerSpecifications`, `src/test/java/com/leogouchon/squashapp/` | Supprimer (avec migration pour `is_squash`) |
| Action non CRUD en `PATCH` | `KickerMatchAccessCodeController` (`/{id}/revoke`) | `POST`, en coordination avec kicker-app |
| Nommage des tests : `KickerMatchSpecificationsTest`, classe `EloCalculatorDefaultTest` dans `EloCalculatorDefaultTests.java` | `src/test/` | `<Classe>Tests` |
| CORS déclaré deux fois | `HubscoreApplication.addCorsMappings`, `SecurityConfig` | Garder la configuration de Spring Security |
| OpenAPI : titre « SquashApp API », `@SecurityRequirement` répété par route, routes publiques affichées protégées, Swagger UI derrière l'authentification | `common/config/OpenAPIConfig.java`, controllers, `SecurityConfig` | Renommer ; `@SecurityRequirements()` sur les routes publiques ; doc ouverte en dev seulement |
| `401` / `403` des filtres de Spring Security hors du format `ApiErrorResponseDTO` | `SecurityConfig` (`sendError`) | `AuthenticationEntryPoint` et `AccessDeniedHandler` au format commun |
| Propriété `cookie.secure` sans usage | `config/application.example.yml` | Supprimer |
| `PlayerResponseDTO` échappe les noms avec un utilitaire de Tomcat dans un seul constructeur | `player_service/dto/PlayerResponseDTO.java` | Supprimer l'échappement (rôle du client) |
| `KickerMatchRequestDTO` : getters inutiles, exemple de score `11` et mention de `pointHistory` obsolètes. Le score n'est pas validé : pour un score hors règle (11-7), la fiche joueur (`player_score = 10`) et le succès `WINS` (`PlayedMatch.won()`, score supérieur à l'adversaire) ne comptent pas les mêmes victoires | `kicker_match_service/dto/KickerMatchRequestDTO.java` | `record` validé (score à 10) |
| Branche inatteignable : `evaluatePlayersAfterCommit` évalue les succès tout de suite si aucune transaction n'est active, ce qui n'arrive jamais (`handleMatchCreated` est `@Transactional` et appelée par son proxy) ; elle n'est utilisée que par deux tests unitaires (revue des succès) | `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java` | Enregistrer la synchronisation sans condition ; supprimer `should_evaluate_players_immediately_when_no_transaction_is_active`, faire passer l'autre test par une transaction simulée |
| `package.json` avec description et script `test` factices (sert seulement à semantic-release) | `package.json` | Nettoyer |
| Pas d'index sur `player_id` dans `kicker_elo` et `kicker_elo_seasonal` (création d'un match, liste des matchs) | migrations `V7`, `V10` | Migration d'index dans une PR dédiée |
| Chance de victoire recalculée directement pour chaque match (`shortcut:`) : coût en O(n²) sur un recalcul complet, 0,22 s pour 1 502 matchs (mesuré le 2026-12-18) | `kicker_match_service/service/impl/WinChanceCalculatorServiceDefault.java` | Mise à jour incrémentale quand l'historique approche 10 000 matchs, ou si le recalcul complet dépasse 3 s |
| Calcul de la chance de victoire : la Javadoc promet une valeur « strictly between 0 and 1 » alors que `normalCdf` rend exactement 0 ou 1 au-delà de 8 écarts-types (la borne avant stockage protège la valeur publiée) ; le test `should_weigh_each_player_of_a_pair_by_half` passerait aussi avec un poids de 1 par joueur | `kicker_match_service/service/WinChanceCalculatorService.java`, `WinChanceCalculatorServiceDefaultTests` | Corriger la Javadoc avant l'endpoint de prédiction ; vérifier que `[A, A]` contre `[B, B]` vaut `[A]` contre `[B]` |

## Outillage

| Sujet | Action |
| --- | --- |
| Tests sur H2 : la plupart des requêtes natives PostgreSQL et la vue matérialisée ne sont pas testées | Infrastructure Testcontainers en place ([ADR 0007](decisions/0007-tests-postgresql-testcontainers.md)) : couvrir les autres requêtes natives et la vue |
| `testcontainers.version` fixée à la main dans `pom.xml` (Spring Boot 3.4.2 gère 1.20.x, incompatible avec Docker Engine 29+) | Retirer la propriété à la montée de Spring Boot |
| `make test` ignore les tests PostgreSQL : le conteneur `tests` n'a pas accès à Docker | Monter le socket Docker dans le service `tests` (ou passer `make test` sur `./mvnw`) ; d'ici là, `./mvnw -B test` avec Docker démarré |
| Les tests de couche H2 lisent le `config/application.yml` local (profil dev) : en local, `KickerMatchSpecificationsTest` tourne en `PostgreSQLDialect` sur H2 (erreurs de DDL dans les logs, sans échec) | `spring.config.location=classpath:/` sur ces tests, comme `HubscoreApplicationTests` et `KickerMatchRepositoryTests` |
| Aucun formateur ni analyse statique | Spotless (ou Checkstyle) en CI |
| La CI ne construit pas l'image Docker sur les PR | Ajouter un `docker build` au workflow de tests |
| Limite de 200 lignes contrôlée uniquement pour les écritures de Claude Code | Le hook vit dans le plugin `gouchon` : ajouter un contrôle en CI pour `docs/**/*.md` |
| Procédure de rejeu de `specs/win-chance-goal-difference/analysis/README.md` fausse dans un worktree : `make build && make dev` échoue sur une base antérieure à V22, `docker compose exec` sans `COMPOSE_PROJECT_NAME` ne trouve pas les conteneurs, la relecture paginée duplique les matchs du même instant | `make rebuild`, `COMPOSE_PROJECT_NAME` exporté, relecture de chaque match par son détail |
| Vérification par rôle manuelle faute de jeton de test en local | Documenter comment obtenir un jeton de test depuis l'identity server de dev |
