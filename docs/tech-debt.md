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
| `/api/v1/users` : corps et réponses de création et de modification en entité `Users` | `user_service/controller/UserController.java` | DTO `record` |
| `PUT /api/v1/users/{id}` sur un compte inconnu : `NullPointerException`, `500` | `UserServiceDefault.updateUser` | Lever `UserNotFoundException` |
| `POST /api/v1/users` sans `email` : `NullPointerException`, `500` | `UserController.createUser` | DTO `record` validé |
| `DELETE /api/v1/players/{id}` répond `409` pour tout joueur relié à une team, donc pour tout joueur créé normalement : les lignes `player_team` ne sont pas supprimées (confirmé sur l'API locale, `restrict-account-routes`) | `PlayerServiceDefault.deletePlayer` | Supprimer les `player_team` dans la même transaction ; décider du sort d'un joueur qui a des matchs ; test sur PostgreSQL |
| `POST /api/v1/players` ignore un `teamIds` inconnu : le joueur est créé sans team (`201`) | `PlayerServiceDefault.createPlayer` | Refuser une team inconnue (exception nommée) |
| Filtre `teamId` des joueurs : `root.get("teamId")` n'existe pas sur `Players`, la requête échoue en `500` (confirmé en vérification de `public-api-protection`) | `player_service/specification/PlayerSpecifications.byTeam` | Joindre `playerTeams.team.id` ; test `@DataJpaTest` |
| Saison d'un match calculée dans le fuseau de la JVM (UTC dans Docker) alors que les filtres de date utilisent `Europe/Paris` : un match du 1er avril à 0 h 30 compte pour le trimestre précédent. _À confirmer_. Les succès suivent la même frontière (écart accepté par le brief des succès) : fin de saison et date d'un podium (`KickerSeason.start` / `end`), passage horaire | `KickerSeason`, `KickerStatServiceDefault` (`Calendar`, `LocalDate.now()`), `KickerAchievementEvaluationServiceDefault` | Fuseau `Europe/Paris` explicite, `Clock` ; test aux frontières de trimestre ; les podiums suivront `KickerSeason` sans autre changement |
| Coupure « semaine dernière » construite avec `Calendar.getInstance()`, qui dépend de la locale de la JVM : avec une semaine qui commence le dimanche, un dimanche, la coupure tombe le lundi **suivant** et `rankLastWeek` / `eloLastWeek` valent les valeurs actuelles | `KickerStatServiceDefault.getGlobalStats`, `getSeasonStats` | `LocalDate` + `TemporalAdjusters.previousOrSame(MONDAY)` depuis le `Clock` ; test un dimanche |
| `lastMatches` d'un classement de saison non filtré par saison : `/season/{year}/{quarter}` renvoie les 5 derniers matchs tous temps confondus | `KickerStatServiceDefault.getSeasonStats` (`getLastFiveResultsByPlayerId`) | Filtrer par saison (requête groupée, voir la ligne N+1) |
| Filtre avancé des matchs jamais appliqué : `@ModelAttribute("filter")` ne lie que `operator` et `groups[i]...` sans préfixe, alors que kicker-app (`constructComplexPlayerFilter`) et la doc OpenAPI envoient `filter.operator`, `filter.groups[i]...`, ignorés en silence (bornes de `public-api-protection` testées sur les noms sans préfixe) | `kicker_match_service/controller/KickerMatchController.getMatches` | Lier le préfixe `filter.` (objet englobant ou résolveur), en coordination avec kicker-app, qui recevra alors des résultats filtrés |
| Chaque création ou suppression de match prend un verrou de table (`LOCK TABLE kicker_matches`) ; une suppression ou un recalcul refait tout l'historique (ELO, chances de victoire, succès) sous ce verrou. Pendant ce temps, toutes les saisies attendent, y compris la saisie publique par code, freinée seulement par nginx (revue de `public-api-protection`) | `KickerMatchServiceDefault.createMatch` / `deleteMatch`, `KickerEloRecalculationServiceDefault` | Mesurer la durée du verrou sur les données de production ; recalcul incrémental depuis la date du match supprimé si elle dépasse quelques secondes |
| En saisie classique, deux seconds joueurs inconnus donnent un 1 contre 1 enregistré sans erreur | `KickerMatchServiceDefault.createMatch` | Refuser tout joueur inconnu, comme `createLiveMatch` |
| Duo dont un joueur a disparu : `.get()` sur un `Optional` vide (`NoSuchElementException`, `500`) | `KickerStatServiceDefault.getDuoStats` | Pas de `.get()` : ignorer le duo ou lever `PlayerNotFoundException` |

## P2 : migration vers les conventions

| Sujet | Où | Action |
| --- | --- | --- |
| Entités JPA exposées dans l'API | `PlayerControllerV1` (liste, détail, `unlinked`), `MeResponseDTO`, `UserResponseDTO`, `UserController` | DTO `record` de réponse |
| `@Setter` de classe sur toutes les entités (modèle anémique : `setStatus(ACTIVE)` contourne `revoke()`, `setPlayer2A(null)` casse 1 contre 1 / 2 contre 2) | `*/entity/` | Méthodes d'intention, setters retirés au fil des PR |
| La création d'un match écrit `player_kicker_informations` par le repository de `player_service` | `GlobalKickerEloService.calculateElo`, `SeasonalKickerEloService.calculateElo` | Passer par `PlayerService` |
| `EntityNotFoundException` et `ResponseStatusException` au lieu d'exceptions nommées | `KickerMatchServiceDefault`, `KickerMatchAccessCodeServiceDefault`, `InvitationService`, controllers | Exceptions nommées, traduites par `GlobalExceptionHandler` |
| `open-in-view` actif (défaut), 13 relations `@ManyToOne` / `@OneToOne` en `EAGER` (5 sur `KickerMatches`), `readOnly` seulement sur `KickerStatServiceDefault.getGlobalStats` | `config/application.example.yml`, `*/entity/`, services | `open-in-view: false`, `LAZY`, `JOIN FETCH` ciblés, `readOnly = true` |
| Formats de date mélangés dans l'API : ISO (matchs, historique d'ELO) et millisecondes (codes d'accès, filtre `date`) ; `Date`, `Timestamp`, `Calendar` au lieu de `java.time` ; colonnes `TIMESTAMP` sans fuseau ; `Clock` injecté seulement dans `KickerStatServiceDefault.getGlobalStats` | `KickerMatchAccessCode*DTO`, `KickerMatchController.getMatches`, `KickerMatchResponseDTO`, `EloHistoryDTO`, migrations | ISO et `Instant`, en coordination avec kicker-app (`KickerMatchAccessCode.type.ts`) |
| DTO en classes Lombok (`@Getter @Setter`) | la plupart des `dto/` | `record` quand le DTO est touché |
| Requêtes natives mappées directement sur des DTO de l'API | `KickerMatchRepository`, `KickerEloRepository`, `KickerEloSeasonalRepository` | Projections dans `repository/projection/` |
| Controllers qui appellent un repository | `MeController`, `RoleController` | Passer par un service |
| Services sans interface ; HTTP dans un service (`ResponseStatusException`) | `InvitationService`, `IdentityUserSynchronizer` | Interface + `XxxServiceDefault`, exceptions nommées |
| Injection : `@Autowired` redondant, `@Value` sur des champs ; `identity.*` lu par `@Value` dans deux classes (seul `provisioning-secret` a son `record`, `IdentityProvisioningProperties`) ; pas de `@ConfigurationPropertiesScan` | `SecurityConfig`, `InvitationService`, `HubscoreApplication` | `record IdentityProperties` validé (fusionné avec `IdentityProvisioningProperties`), scan des propriétés |
| Bean instancié avec `new` ou injecté par sa classe concrète | `EloMatrixServiceDefault` | Injecter `EloCalculatorService` |
| `try/catch` qui transforme toute exception en `401` (`ResponseStatusException`) | `MeController.getCurrentUser` | Exception nommée, pas d'enveloppe |
| Seed de dev en migration versionnée `V9999` : toute nouvelle migration est ignorée sur une base locale qui l'a chargé | `src/main/resources/db/dev-data/V9999__seed_dev_data.sql` | `R__seed_dev_data.sql` idempotent (ou callback `afterMigrate`) |
| springdoc 2.5.0 annoncé incompatible avec Spring Boot 3.4 (`/v3/api-docs` en erreur dès qu'un `@RestControllerAdvice` existe) : confirmé, `NoSuchMethodError` sur `ControllerAdviceBean` (vérification de `match-code-2`) | `pom.xml` | springdoc 2.7 ou 2.8 |
| Requêtes dans des boucles (N+1) | `KickerStatServiceDefault` (`getLastFiveResultsByPlayerId` par joueur, `getPlayer` par duo) | Une requête groupée |
| Code dupliqué entre classement global et saisonnier, et dans le calcul de l'ELO d'un match à sa création (global et saisonnier) | `KickerStatServiceDefault`, `GlobalKickerEloService.calculateElo`, `SeasonalKickerEloService.calculateElo` | Factoriser le classement ; la création utilise `EloCalculatorService.calculateDeltas`, comme le recalcul |
| Annotations Jackson sur des entités ; constructeurs publics sans argument | `Players`, `PlayerTeam`, `KickerMatches`, `Teams`… | À retirer une fois les entités plus exposées |
| Tests : pas de test MockMvc pour `MeController`, `RoleController`, `InvitationController`, `TeamControllerV1` ; droits testés sur cinq controllers seulement | `src/test/` | Voir `conventions/testing.md` |
| Champs dépréciés `deltaElo`, `deltaEloSeasonal` dans les matchs | `KickerMatchResponseDTO` | Retirer quand kicker-app ne les lit plus |

## P3 : nettoyage et nommage

| Sujet | Où | Action |
| --- | --- | --- |
| **Nommage non standard Java, conservé volontairement** ([ADR 0004](decisions/0004-organisation-par-domaine.md)) : packages en snake_case (`kicker_match_service`, `controller_params`), entités au pluriel (`Players`, `KickerMatches`) | tout `src/` | Ne rien faire sans nouvel ADR ; si renommage, PR dédiée |
| Noms devenus trompeurs : préfixe `Kicker` inutile depuis le retrait du squash (classes et tables, succès compris) ; `KickerEloRecalculationService` gère aussi la création d'un match et les succès, pas seulement le recalcul de l'ELO | `kicker_match_service/`, tables `kicker_*` | Renommage global dans une PR dédiée, avec un ADR ([ADR 0004](decisions/0004-organisation-par-domaine.md)) |
| Restes du squash : flags `isSquash`, paramètre `sport=squash`, fichier `MatchesControllerTests.java~` suivi par Git | `Teams`, `TeamResponseDTO`, `PlayerSpecifications`, `src/test/java/com/leogouchon/squashapp/` | Supprimer (avec migration pour `is_squash`) |
| Action non CRUD en `PATCH` | `KickerMatchAccessCodeController` (`/{id}/revoke`) | `POST`, en coordination avec kicker-app |
| Création d'un code d'accès en `201` sans en-tête `Location` (écart accepté par le brief `match-code-2` : aucun `GET` d'un code par id) | `KickerMatchAccessCodeController.createCode` | Ajouter `Location` avec un `GET /api/v1/admin/kicker-match-codes/{id}` |
| Nommage des tests : `KickerMatchSpecificationsTest`, classe `EloCalculatorDefaultTest` dans `EloCalculatorDefaultTests.java` | `src/test/` | `<Classe>Tests` |
| OpenAPI : titre « SquashApp API », `@SecurityRequirement` répété par route, routes publiques affichées protégées, Swagger UI derrière l'authentification | `common/config/OpenAPIConfig.java`, controllers, `SecurityConfig` | Renommer ; `@SecurityRequirements()` sur les routes publiques ; doc ouverte en dev seulement |
| `401` / `403` des filtres de Spring Security hors du format `ApiErrorResponseDTO` | `SecurityConfig` (`sendError`) | `AuthenticationEntryPoint` et `AccessDeniedHandler` au format commun |
| Propriété `cookie.secure` sans usage | `config/application.example.yml` | Supprimer |
| `PlayerResponseDTO` échappe les noms avec un utilitaire de Tomcat dans un seul constructeur | `player_service/dto/PlayerResponseDTO.java` | Supprimer l'échappement (rôle du client) |
| `KickerMatchRequestDTO` : le score n'est pas validé : pour un score hors règle (11-7), la fiche joueur (`player_score = 10`) et le succès `WINS` (`PlayedMatch.won()`, score supérieur à l'adversaire) ne comptent pas les mêmes victoires | `kicker_match_service/dto/KickerMatchRequestDTO.java` | Valider un score à 10 |
| Branche inatteignable : `evaluatePlayersAfterCommit` évalue les succès tout de suite si aucune transaction n'est active, ce qui n'arrive jamais (`handleMatchCreated` est `@Transactional` et appelée par son proxy) ; elle n'est utilisée que par deux tests unitaires (revue des succès) | `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java` | Enregistrer la synchronisation sans condition ; supprimer `should_evaluate_players_immediately_when_no_transaction_is_active`, faire passer l'autre test par une transaction simulée |
| `package.json` avec description et script `test` factices (sert seulement à semantic-release) | `package.json` | Nettoyer |
| Pas d'index sur `player_id` dans `kicker_elo` et `kicker_elo_seasonal` (création d'un match, liste des matchs) | migrations `V7`, `V10` | Migration d'index dans une PR dédiée |
| Chance de victoire recalculée directement pour chaque match (`shortcut:`) : coût en O(n²) sur un recalcul complet, 0,22 s pour 1 502 matchs (mesuré le 2026-12-18) | `kicker_match_service/service/impl/WinChanceCalculatorServiceDefault.java` | Mise à jour incrémentale quand l'historique approche 10 000 matchs, ou si le recalcul complet dépasse 3 s |
| Statistiques publiques sans cache (`/kicker/stats/global`, `/season/...`, `/duo`) : routes les plus coûteuses à appeler en boucle, freinées seulement par la limite de débit de nginx (`public-api-protection`, Q11) | `KickerStatServiceDefault` | Cache en mémoire invalidé à chaque écriture de match (création, suppression, recalcul de l'ELO), avec un ADR, si la base sature malgré la limite |
| Formulaire de match de kicker-app limité aux 50 premiers joueurs (`page=0&size=50`, recherche dans le navigateur) : au-delà, les suivants n'apparaissent pas (`public-api-protection`, Q21) | kicker-app `MatchForm.tsx`, `GET /api/v1/players` | Recherche côté serveur (`GET /players?search=`) et recherche avec délai de frappe dans le front, quand la production approche 50 joueurs kicker |

## Outillage

| Sujet | Action |
| --- | --- |
| Tests sur H2 : la plupart des requêtes natives PostgreSQL et la vue matérialisée ne sont pas testées | Infrastructure Testcontainers en place ([ADR 0007](decisions/0007-tests-postgresql-testcontainers.md)) : couvrir les autres requêtes natives et la vue |
| `testcontainers.version` fixée à la main dans `pom.xml` (Spring Boot 3.4.2 gère 1.20.x, incompatible avec Docker Engine 29+) | Retirer la propriété à la montée de Spring Boot |
| `make test` ignore les tests PostgreSQL : le conteneur `tests` n'a pas accès à Docker | Monter le socket Docker dans le service `tests` (ou passer `make test` sur `./mvnw`) ; d'ici là, `./mvnw -B test` avec Docker démarré |
| Aucun formateur ni analyse statique | Spotless (ou Checkstyle) en CI |
| La CI ne construit pas l'image Docker sur les PR | Ajouter un `docker build` au workflow de tests |
| Limite de 200 lignes contrôlée uniquement pour les écritures de Claude Code | Le hook vit dans le plugin `gouchon` : ajouter un contrôle en CI pour `docs/**/*.md` |
