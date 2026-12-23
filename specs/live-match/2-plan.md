# Plan : Match en direct

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : dans la conversation

**Objectif** : accepter un champ facultatif `live` dans `POST /api/v1/kicker/matches`, enregistrer un match ordinaire et
garder son déroulé dans deux nouvelles tables, sans l'exposer.

**Approche** : une classe de règles sans état valide les événements et en déduit les postes, avant tout verrou. Le service
de match existant enregistre ensuite, dans une seule transaction, le match, le déroulé et l'ELO par la façade
`KickerEloRecalculationService`, inchangée. On réutilise le verrou `lockForEloRecalculation`, le format d'erreur commun et
les fabriques de `testutil/`.

## Contraintes globales

- Sans `live` (absent ou `null`), le contrat, les statuts et le comportement de création ne changent pas ; les tests
  existants gardent leurs attentes (seule la construction des DTO y change).
- Bornes : 1 à 50 événements ; `elapsedMs` de 0 à 7 200 000 inclus ; fin au dixième but d'une équipe.
- Ordre des contrôles : contenu (`400`), **puis** verrou, **puis** identifiant connu (`409`). Un contenu invalide donne
  `400` même si l'identifiant est connu.
- Messages d'erreur en anglais, sans valeur reçue ni détail interne ; aucun log de nom de joueur ni de corps de requête.
- Aucune réponse de l'API ne contient le déroulé.
- L'auteur vient du jeton ; la date du match est celle du serveur.
- Pas de `@Setter` sur les nouvelles entités, relations `LAZY`, `@Transactional` de Spring, DTO en `record`.
- Chaque tâche contient ses tests. Preuve : `./mvnw -B test` avec **Docker démarré**, sinon les tests PostgreSQL sont
  ignorés (`Skipped`) et la tâche n'est pas prouvée.

Chemins abrégés : `kms/` = `src/main/java/com/leogouchon/hubscore/kicker_match_service/`, `kmsTest/` = le même package
sous `src/test/java/`, `testutil/` = `src/test/java/com/leogouchon/hubscore/testutil/`.

## Décisions du plan

- **Une seule PR**, environ 550 lignes hors tests et specs ; choix de l'utilisateur : un seul endpoint, et des tables
  inutiles sans lui.
- **`KickerMatchRequestDTO` et `PublicKickerMatchRequestDTO` deviennent des `record`** ; `docs/tech-debt.md` le demande
  quand un DTO est touché. Le JSON ne change pas.
- **`live` refusé sur la route par code par un groupe de validation** (`@ConvertGroup`), et non dans le service ; le corps
  est refusé avant toute lecture du code d'accès, avec l'erreur sur `match.live`.
- **Une méthode de service dédiée, `createLiveMatch`** ; `createMatch` garde sa signature et ses appelants.
- **Les événements sont une collection de l'entité du déroulé** (`@ElementCollection`), comme les niveaux de succès ; pas
  de repository pour eux, et 50 lignes au plus ne justifient pas une écriture en masse.
- **Le déroulé a un `id` généré et un `match_id` unique** ; la convention réserve `match_id` comme clé primaire aux tables
  dérivées, et le déroulé est une donnée saisie.
- **Joueurs du déroulé en `UUID`, avec clé étrangère en base**, sans relation JPA ; aucun code ne lit ces joueurs.
- **Les bornes 50 et 2 heures sont dans le DTO seulement**, pas en `CHECK` ; les changer ne demandera pas de migration.
- **Règle violée : `IllegalArgumentException`** (déjà traduite en `400`) ; **identifiant connu : exception nommée** (`409`).

## Points de vigilance

1. Deux seconds joueurs inconnus en 2 contre 2 → `400`, et non un 1 contre 1 enregistré (vérifié en tâche 4).
2. `live.id` connu et contenu invalide → `400`, pas `409` (vérifié en tâche 4).
3. Élément `null` dans `events` → `400` au format commun, pas `500` (vérifié en tâche 5).
4. `live` invalide ou vide (`{}`) sur la route par code → `400`, le service n'est jamais appelé (vérifié en tâche 5).
5. Échec de l'ELO après l'écriture du déroulé → tout est annulé, et le même envoi passe ensuite en `201` (vérifié en
   tâche 4).

## Carte des fichiers

| Fichier | Action | Responsabilité |
| --- | --- | --- |
| `src/main/resources/db/migration/V24__create_kicker_live_matches.sql` | créer | les deux tables et leurs contraintes |
| `kms/entity/KickerLiveMatches.java` | créer | déroulé d'un match et ses événements |
| `kms/entity/KickerLiveMatchEvent.java` | créer | un événement (`@Embeddable`) |
| `kms/entity/KickerLiveMatchEventType.java` | créer | enum `GOAL`, `OWN_GOAL`, `POSITION_SWAP` |
| `kms/entity/KickerTeam.java` | créer | enum `A`, `B` |
| `kms/entity/KickerPosition.java` | créer | enum `ATTACKER`, `DEFENDER` |
| `kms/repository/KickerLiveMatchRepository.java` | créer | enregistrement, recherche par identifiant d'envoi |
| `kms/dto/KickerLiveMatchRequestDTO.java` | créer | champ `live` et ses bornes |
| `kms/dto/KickerLiveMatchEventRequestDTO.java` | créer | un événement reçu |
| `kms/dto/AccessCodeCreation.java` | créer | groupe de validation de la création par code |
| `kms/service/LiveMatchTimeline.java` | créer | règles du déroulé, calcul des postes |
| `kms/exception/KickerLiveMatchAlreadyExistsException.java` | créer | identifiant d'envoi déjà enregistré |
| `kms/dto/KickerMatchRequestDTO.java` | modifier | `record`, puis champ `live` |
| `kms/dto/PublicKickerMatchRequestDTO.java` | modifier | `record`, puis refus de `live` |
| `kms/service/KickerMatchService.java` | modifier | `createLiveMatch` |
| `kms/service/impl/KickerMatchServiceDefault.java` | modifier | création d'un match en direct |
| `kms/controller/KickerMatchController.java` | modifier | aiguillage selon `live`, OpenAPI |
| `src/main/java/com/leogouchon/hubscore/common/config/GlobalExceptionHandler.java` | modifier | `409` |
| `docs/architecture/persistence.md`, `docs/architecture/api.md`, `docs/tech-debt.md` | modifier | tables, contrat, dette |
| `testutil/TestKickerMatchRequests.java` | modifier | fabriques des `record`, puis des matchs en direct |
| `kmsTest/entity/KickerLiveMatchesTests.java` | créer | invariants de l'entité |
| `kmsTest/repository/KickerLiveMatchRepositoryTests.java` | créer | schéma, contraintes, cascade (PostgreSQL) |
| `kmsTest/repository/KickerLiveMatchMigrationTests.java` | créer | V24 sur une base qui contient des matchs |
| `kmsTest/service/LiveMatchTimelineTests.java` | créer | règles du déroulé |
| `kmsTest/service/KickerMatchServiceDefaultLiveMatchTests.java` | créer | orchestration (Mockito) |
| `kmsTest/service/KickerMatchServiceDefaultLiveMatchPersistenceTests.java` | créer | bout en bout sur PostgreSQL |
| `kmsTest/controller/KickerMatchControllerTests.java` | modifier | contrat HTTP |
| `kmsTest/service/KickerMatchServiceDefaultTests.java`, `KickerMatchServiceDefaultPublicCreateTests.java`, `KickerMatchServiceDefaultAccessCodeUsageTests.java` (même dossier) | modifier | construction du service et des DTO |

---

### Tâche 1 : DTO de création en `record`

**Fichiers** :

- Modifier : `kms/dto/KickerMatchRequestDTO.java`, `kms/dto/PublicKickerMatchRequestDTO.java`,
  `kms/controller/KickerMatchController.java`, `kms/service/impl/KickerMatchServiceDefault.java`, `docs/tech-debt.md`
- Tester : `testutil/TestKickerMatchRequests.java`, `kmsTest/controller/KickerMatchControllerTests.java`,
  `kmsTest/service/KickerMatchServiceDefaultAccessCodeUsageTests.java`

**Interfaces** :

- Utilise : rien.
- Fournit :
    - `KickerMatchRequestDTO(UUID player1AId, UUID player2AId, UUID player1BId, UUID player2BId, Integer scoreA, Integer scoreB)` ;
    - `PublicKickerMatchRequestDTO(String code, KickerMatchRequestDTO match)` ;
    - `TestKickerMatchRequests.request(UUID player1A, UUID player2A, UUID player1B, UUID player2B, Integer scoreA, Integer scoreB)`
      → `KickerMatchRequestDTO`.

- [ ] **Étape 1** : convertir les deux DTO en `record`, avec les mêmes contraintes (`@NotNull`, `@NotBlank`,
      `@Size(max = 64)`, `@Valid`). Garder les `@Schema`, mais décrire les scores par `Final score of team A` et
      `Final score of team B`, exemples `10` et `7`. Supprimer getters et `toString`.
- [ ] **Étape 2** : adapter le controller et `createMatchWithCode` aux accesseurs (`player1AId()`, `match()`…).
- [ ] **Étape 3** : ajouter `request(...)` à la fabrique ; `singlesRequest` et `publicSinglesRequest` gardent leur
      signature. Les deux tests qui posent un score `null` et la méthode `request` de
      `KickerMatchServiceDefaultAccessCodeUsageTests` passent par la nouvelle fabrique. Les valeurs attendues ne
      changent pas, seulement les accesseurs (`getPlayer1AId()` devient `player1AId()`).
- [ ] **Étape 4** : dans `docs/tech-debt.md`, ligne `KickerMatchRequestDTO` : retirer « getters inutiles, exemple de score
      `11` et mention de `pointHistory` obsolètes » ; garder le score non validé, action « Valider un score à 10 ».
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur, mêmes tests qu'avant.
- [ ] **Étape 6** : commit `refactor(kickerMatch): turn match creation DTOs into records`.

### Tâche 2 : tables, entités et repository

**Fichiers** :

- Créer : `V24__create_kicker_live_matches.sql`, `KickerLiveMatches`, `KickerLiveMatchEvent`, `KickerLiveMatchEventType`,
  `KickerTeam`, `KickerPosition`, `KickerLiveMatchRepository`
- Modifier : `docs/architecture/persistence.md`
- Tester : `KickerLiveMatchesTests`, `KickerLiveMatchRepositoryTests`, `KickerLiveMatchMigrationTests`

**Interfaces** :

- Utilise : `KickerMatches`.
- Fournit :
    - `KickerTeam { A, B }` avec `KickerTeam opponent()` ;
    - `KickerLiveMatchEvent(KickerLiveMatchEventType type, KickerTeam team, UUID playerId, KickerPosition position, int elapsedMs)`,
      `@Embeddable`, `@Getter`, constructeur vide `protected` ;
    - `KickerLiveMatches(KickerMatches match, UUID submissionId, UUID startingAttackerAId, UUID startingAttackerBId, List<KickerLiveMatchEvent> events)`,
      `@Getter`, constructeur vide `protected` ;
    - `KickerLiveMatchRepository extends JpaRepository<KickerLiveMatches, UUID>` avec
      `boolean existsBySubmissionId(UUID submissionId)`.

- [ ] **Étape 1** : `git fetch origin` et vérifier que `V23` est toujours la dernière migration de `origin/dev` ; sinon
      prendre le numéro suivant.
- [ ] **Étape 2** : écrire la migration.

  `kicker_live_matches` :

  | Colonne | Type | Contraintes |
  | --- | --- | --- |
  | `id` | `UUID NOT NULL` | `pk_kicker_live_matches` |
  | `match_id` | `UUID NOT NULL` | `uq_kicker_live_matches_match_id` ; `fk_kicker_live_matches_match` → `kicker_matches (id) ON DELETE CASCADE` |
  | `submission_id` | `UUID NOT NULL` | `uq_kicker_live_matches_submission_id` |
  | `starting_attacker_a_id` | `UUID` | `fk_kicker_live_matches_starting_attacker_a` → `players (id)` |
  | `starting_attacker_b_id` | `UUID` | `fk_kicker_live_matches_starting_attacker_b` → `players (id)` |

  Plus `chk_kicker_live_matches_starting_attackers` : les deux attaquants sont vides ou les deux sont remplis.

  `kicker_live_match_events` :

  | Colonne | Type | Contraintes |
  | --- | --- | --- |
  | `live_match_id` | `UUID NOT NULL` | `fk_kicker_live_match_events_live_match` → `kicker_live_matches (id) ON DELETE CASCADE` |
  | `event_index` | `INTEGER NOT NULL` | `chk_kicker_live_match_events_event_index` : `>= 0` (premier événement : 0) |
  | `event_type` | `VARCHAR(16) NOT NULL` | `chk_kicker_live_match_events_event_type` : les trois types |
  | `team` | `VARCHAR(1) NOT NULL` | `chk_kicker_live_match_events_team` : `A` ou `B` |
  | `player_id` | `UUID` | `fk_kicker_live_match_events_player` → `players (id)` |
  | `player_position` | `VARCHAR(16)` | `chk_kicker_live_match_events_player_position` : `ATTACKER` ou `DEFENDER`, et seulement avec un joueur |
  | `elapsed_ms` | `INTEGER NOT NULL` | `chk_kicker_live_match_events_elapsed_ms` : `>= 0` |

  Plus `pk_kicker_live_match_events (live_match_id, event_index)` et `chk_kicker_live_match_events_player` : joueur
  obligatoire pour `OWN_GOAL`, interdit pour `POSITION_SWAP`, libre pour `GOAL`.
- [ ] **Étape 3** : écrire les enums et les entités. `match` : `@OneToOne(fetch = LAZY, optional = false)`,
      `@JoinColumn(name = "match_id")`. `events` : `@ElementCollection`,
      `@CollectionTable(name = "kicker_live_match_events", joinColumns = @JoinColumn(name = "live_match_id"))`,
      `@OrderColumn(name = "event_index")`, getter non modifiable. Enums en `EnumType.STRING`. Le constructeur de
      `KickerLiveMatches` refuse par `IllegalArgumentException` : match ou identifiant absent, un seul attaquant de
      départ, liste vide ou nulle ; il copie la liste.
- [ ] **Étape 4** : écrire le repository.
- [ ] **Étape 5** : `KickerLiveMatchesTests` (sans Spring) : `should_keep_events_in_order`,
      `should_reject_live_match_without_match`, `should_reject_live_match_without_submission_id`,
      `should_reject_live_match_with_a_single_starting_attacker`, `should_reject_live_match_without_events`,
      `should_not_expose_modifiable_events`.
- [ ] **Étape 6** : `KickerLiveMatchRepositoryTests` : `@DataJpaTest` PostgreSQL configuré comme
      `KickerMatchWinChanceRepositoryTests`, avec en plus la propriété `spring.jpa.hibernate.ddl-auto=validate`, qui prouve
      que les entités correspondent au schéma. Écriture par le repository et `flush`, relecture en SQL :
    - `should_store_live_match_and_events_in_order` : colonnes et `event_index` 0, 1, 2 ;
    - `should_find_live_match_by_submission_id` : `true` pour l'identifiant enregistré, `false` pour un autre ;
    - `should_reject_duplicate_submission_id`, `should_reject_second_live_match_for_the_same_match` :
      `DataIntegrityViolationException` ;
    - `should_reject_invalid_event_rows`, paramétré, par `INSERT` SQL : type inconnu, équipe `C`, `OWN_GOAL` sans joueur,
      `POSITION_SWAP` avec joueur, poste sans joueur, temps `-1` ;
    - `should_delete_live_match_and_events_with_the_match` : `DELETE` du match, 0 ligne dans les deux tables.
- [ ] **Étape 7** : `KickerLiveMatchMigrationTests`, sans Spring, avec son propre `PostgreSQLContainer` et l'API Flyway sur
      `classpath:db/migration` : `should_keep_existing_matches_when_migrating` migre jusqu'à `23`, insère deux joueurs et un
      match par `TestKickerMatchRows`, migre jusqu'au bout, puis vérifie que la ligne du match est inchangée et que les
      deux tables sont vides.
- [ ] **Étape 8** : `docs/architecture/persistence.md` : une ligne par table dans le schéma ; préciser que le déroulé est
      une donnée saisie, supprimée avec son match et jamais recalculée.
- [ ] **Étape 9** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, tests PostgreSQL non ignorés.
- [ ] **Étape 10** : commit `feat(kickerMatch): add live match tables and entities`.

### Tâche 3 : DTO `live` et règles du déroulé

**Fichiers** :

- Créer : `KickerLiveMatchRequestDTO`, `KickerLiveMatchEventRequestDTO`, `LiveMatchTimeline`
- Modifier : `KickerMatchRequestDTO`, `TestKickerMatchRequests`
- Tester : `LiveMatchTimelineTests`

**Interfaces** :

- Utilise : enums et `KickerLiveMatchEvent` (tâche 2), `KickerMatchRequestDTO` (tâche 1).
- Fournit :
    - `KickerLiveMatchEventRequestDTO(@NotNull KickerLiveMatchEventType type, @NotNull KickerTeam team, UUID playerId, @NotNull @Min(0) @Max(7_200_000) Integer elapsedMs)` ;
    - `KickerLiveMatchRequestDTO(@NotNull UUID id, UUID startingAttackerAId, UUID startingAttackerBId, @NotEmpty @Size(max = 50) List<@NotNull @Valid KickerLiveMatchEventRequestDTO> events)` ;
    - `KickerMatchRequestDTO` reçoit un septième composant, `@Valid KickerLiveMatchRequestDTO live` ;
    - `LiveMatchTimeline`, classe `final` à constructeur privé :
      `static List<KickerLiveMatchEvent> resolveEvents(KickerMatchRequestDTO matchRequest)` ;
    - fabriques `goal(KickerTeam team, UUID playerId, int elapsedMs)`, `ownGoal(...)` (mêmes paramètres),
      `swap(KickerTeam team, int elapsedMs)` et
      `liveRequest(KickerMatchRequestDTO match, UUID liveId, UUID attackerA, UUID attackerB, List<KickerLiveMatchEventRequestDTO> events)`
      → `KickerMatchRequestDTO`.

- [ ] **Étape 1** : écrire les deux DTO, avec un `@Schema` par champ, et ajouter `live` à `KickerMatchRequestDTO`.
- [ ] **Étape 2** : écrire `resolveEvents`. Précondition, garantie par l'appelant : `live` présent, joueurs connus,
      distincts, 2 ou 4. Le match est un 2 contre 2 si `player2AId` est rempli. Les événements sont lus dans l'ordre, avec
      le score, l'attaquant courant de chaque équipe et le temps précédent. Première règle violée →
      `IllegalArgumentException` avec le message imposé :

  | Règle | Message |
  | --- | --- |
  | 1 contre 1 avec un attaquant de départ | `A 1v1 live match has no starting attacker` |
  | 2 contre 2 sans les deux attaquants de départ | `A 2v2 live match needs a starting attacker in each team` |
  | attaquant de départ hors de son équipe | `A starting attacker must play in their team` |
  | événement après le dixième but d'une équipe | `No event is allowed after the tenth goal of a team` |
  | temps inférieur au précédent | `Event times must not decrease` |
  | `GOAL` avec un joueur hors de `team` | `A scorer must play in the team that gets the goal` |
  | `OWN_GOAL` sans joueur, ou joueur hors de l'équipe adverse | `An own goal needs a player of the opposing team` |
  | `POSITION_SWAP` en 1 contre 1 | `A 1v1 live match has no position swap` |
  | `POSITION_SWAP` avec un joueur | `A position swap must not name a player` |
  | aucune équipe à 10 à la fin | `The last event must be the tenth goal of a team` |
  | `scoreA` ou `scoreB` différent des événements | `The score does not match the events` |

  Poste résolu : vide en 1 contre 1, sans joueur ou pour un échange ; sinon `ATTACKER` si le joueur est l'attaquant courant
  de **sa** équipe (l'équipe adverse de `team` pour un `OWN_GOAL`), `DEFENDER` sinon. Un échange fait de l'autre joueur de
  `team` l'attaquant courant.
- [ ] **Étape 3** : ajouter les fabriques à `TestKickerMatchRequests`.
- [ ] **Étape 4** : `LiveMatchTimelineTests`, avec le message exact pour chaque refus :
    - acceptés : `should_accept_10_9_after_9_9`, `should_accept_10_0`, `should_accept_tenth_goal_as_own_goal`,
      `should_accept_tenth_goal_without_scorer`, `should_accept_equal_times`,
      `should_accept_three_goals_without_scorer_at_time_zero` (score 10-0),
      `should_accept_swap_before_first_goal_and_consecutive_swaps` ;
    - postes : `should_resolve_position_before_and_after_a_swap` (le même joueur passe d'`ATTACKER` à `DEFENDER`, son
      partenaire fait l'inverse), `should_not_change_the_other_team_when_a_team_swaps`,
      `should_resolve_own_goal_position_in_the_team_of_the_player`, `should_resolve_no_position_in_singles` ;
    - refusés : un test par ligne du tableau. S'y ajoutent `should_reject_score_off_by_one_goal` (10-7 annoncé pour 10-6
      joué), `should_reject_swap_after_the_tenth_goal` et `should_reject_own_goal_by_a_player_of_the_scoring_team`.
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `feat(kickerMatch): add live match rules`.

### Tâche 4 : enregistrement d'un match en direct

**Fichiers** :

- Créer : `KickerLiveMatchAlreadyExistsException`
- Modifier : `KickerMatchService`, `KickerMatchServiceDefault`, `GlobalExceptionHandler`, `docs/tech-debt.md`
- Tester : `KickerMatchServiceDefaultLiveMatchTests`, `KickerMatchServiceDefaultLiveMatchPersistenceTests`,
  `KickerMatchServiceDefaultTests`, `KickerMatchServiceDefaultPublicCreateTests`

**Interfaces** :

- Utilise : `KickerLiveMatches`, `KickerLiveMatchRepository` (tâche 2) ; `LiveMatchTimeline.resolveEvents` et les
  fabriques (tâche 3).
- Fournit : `KickerMatches createLiveMatch(KickerMatchRequestDTO matchRequest, Users createdByUser)` dans
  `KickerMatchService`, avec une Javadoc qui dit ses deux exceptions ;
  `KickerLiveMatchAlreadyExistsException(String message)`, traduite en `409`.

- [ ] **Étape 1** : dans `KickerMatchServiceDefault`, injecter `KickerLiveMatchRepository` (dernier paramètre du
      constructeur) et extraire de `createMatch`, sans changer son comportement ni ses messages, la résolution des quatre
      joueurs (avant le verrou) et la création du match (après le verrou), pour que les deux méthodes les partagent.
- [ ] **Étape 2** : écrire `createLiveMatch`, `@Transactional`, dans cet ordre :
    1. chaque identifiant de joueur non nul est connu, sinon `IllegalArgumentException("Unknown player")` ;
    2. résolution des joueurs (2 ou 4, distincts) ;
    3. `LiveMatchTimeline.resolveEvents` ;
    4. `lockForEloRecalculation()` ;
    5. `existsBySubmissionId(live.id())` → `KickerLiveMatchAlreadyExistsException("Live match already recorded")`. Un
       commentaire dit pourquoi la recherche suit le verrou : un envoi simultané est alors déjà commité ;
    6. enregistrement du match, puis du déroulé ;
    7. `eloRecalculationService.handleMatchCreated(match)`.
- [ ] **Étape 3** : ajouter l'exception et son `@ExceptionHandler` (`409`, message de l'exception, sans log).
- [ ] **Étape 4** : `KickerMatchServiceDefaultLiveMatchTests` (Mockito) :
    - `should_save_match_then_live_match_then_update_elo` : `InOrder` verrou, `existsBySubmissionId`, match, déroulé,
      façade ; `ArgumentCaptor` sur le déroulé (identifiant, attaquants, événements) ; auteur transmis ;
    - `should_reject_unknown_second_players` : les deux seconds joueurs inconnus → `Unknown player`, ni verrou ni
      enregistrement ;
    - `should_reject_known_live_id` : exception nommée, aucun enregistrement, façade non appelée ;
    - `should_reject_invalid_content_before_checking_live_id` : score décalé → `IllegalArgumentException`, repository du
      déroulé jamais appelé.
- [ ] **Étape 5** : `KickerMatchServiceDefaultLiveMatchPersistenceTests`, `@SpringBootTest` PostgreSQL configuré comme
      `KickerMatchServiceDefaultAccessCodeUsageTests` (sans `@Transactional`, `TRUNCATE` avant chaque test) :
    - `should_store_doubles_live_match` : un échange par équipe, un but contre son camp, un but sans buteur ; relecture SQL
      de chaque événement (ordre, type, équipe, joueur, poste, temps) ;
    - `should_store_singles_live_match_without_position` ;
    - `should_store_match_starting_with_three_goals_without_scorer` : score et événements ;
    - `should_reject_resend_and_keep_first_match` : même identifiant, renvoyé à l'identique, puis avec un autre buteur et un
      autre compte ; exception nommée, et match, auteur, déroulé et lignes d'ELO inchangés ;
    - `should_record_one_match_when_sent_twice_at_the_same_time` : deux threads libérés ensemble ; un succès, une exception
      nommée, un match, un déroulé, un effet sur l'ELO ;
    - `should_not_store_anything_when_content_is_invalid` : 0 ligne, puis le même `live.id` corrigé est accepté ;
    - `should_roll_back_everything_when_elo_fails` : `@MockitoSpyBean KickerWinChanceService` qui échoue une fois ; 0 ligne
      dans les tables de match, de déroulé et d'ELO, puis le même envoi réussit ;
    - `should_give_same_elo_as_a_classic_match` : même historique et même score, saisie classique puis, après remise à
      zéro, match en direct ; avant, après et variation égaux pour chaque joueur, ELO global et saisonnier ;
    - `should_delete_live_match_with_the_match_and_recalculate_elo` : 0 ligne de déroulé, plus d'effet sur l'ELO, et le même
      `live.id` peut être renvoyé ;
    - `should_keep_live_match_when_recalculating_elo` : lignes de déroulé identiques avant et après.
- [ ] **Étape 6** : adapter les deux tests qui construisent `KickerMatchServiceDefault` ; leurs assertions ne changent pas.
- [ ] **Étape 7** : `docs/tech-debt.md`, P1, nouvelle ligne : en saisie classique, deux seconds joueurs inconnus donnent un
      1 contre 1 enregistré sans erreur (`KickerMatchServiceDefault.createMatch`) ; action : refuser tout joueur inconnu,
      comme `createLiveMatch`.
- [ ] **Étape 8** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, tests PostgreSQL non ignorés.
- [ ] **Étape 9** : commit `feat(kickerMatch): record live matches`.

### Tâche 5 : contrat HTTP

**Fichiers** :

- Créer : `AccessCodeCreation`
- Modifier : `KickerMatchRequestDTO`, `PublicKickerMatchRequestDTO`, `KickerMatchController`, `docs/architecture/api.md`
- Tester : `KickerMatchControllerTests`

**Interfaces** :

- Utilise : `createLiveMatch`, `KickerLiveMatchAlreadyExistsException` (tâche 4), fabriques (tâche 3).
- Fournit : le contrat du brief.

- [ ] **Étape 1** : créer l'interface `AccessCodeCreation extends jakarta.validation.groups.Default`. Sur `live` :
      `@Null(groups = AccessCodeCreation.class, message = "A live match cannot be recorded with an access code")`. Sur
      `match` de `PublicKickerMatchRequestDTO` : `@ConvertGroup(from = Default.class, to = AccessCodeCreation.class)`.
- [ ] **Étape 2** : dans `KickerMatchController.createMatch`, appeler `createLiveMatch(matchRequest, createdByUser)` si
      `live` est présent, sinon `createMatch` comme aujourd'hui. `Location` et corps inchangés. Ajouter la réponse `409`
      « Live match already recorded » à l'`@Operation`.
- [ ] **Étape 3** : tests MockMvc :
    - `should_create_live_match_when_user_is_signed_in` : `ROLE_USER` qui ne joue pas dans le match ; `201`, `Location`,
      `createLiveMatch` appelé avec le DTO reçu et l'auteur, `createMatch` jamais appelé, `$.live` absent ;
    - `should_create_classic_match_when_live_is_null` : `"live": null` → `createMatch`, jamais `createLiveMatch` ;
    - `should_return_409_when_live_match_is_already_recorded` : message `Live match already recorded`, `$.live` absent ;
    - `should_return_400_when_live_rule_is_violated` : le service lève `IllegalArgumentException` → `400`, son message ;
    - `should_return_400_when_live_event_is_invalid`, paramétré : `type` absent, `team` absent, `elapsedMs` absent, `-1` et
      `7200001` → `Validation failed`, erreur sur `live.events[0].<champ>`, service non appelé ;
    - `should_return_400_when_live_event_is_null`, `should_return_400_when_live_event_type_is_unknown`,
      `should_return_400_when_live_id_is_missing`, `should_return_400_when_live_events_are_empty` ;
    - `should_accept_50_events_and_two_hours_in_less_than_16_kb` : 2 contre 2, 19 buts avec buteur et 31 échanges, dernier
      temps `7200000` ; corps de moins de 16 384 octets, `201` ;
    - `should_return_400_when_live_has_51_events` : erreur sur `live.events` ;
    - `should_return_unauthorized_when_creating_live_match_without_token` : `401`, service non appelé ;
    - `should_return_400_when_live_is_sent_with_access_code`, paramétré : `live` valide, puis `{}` ; erreur sur
      `match.live` pour le premier, `400` pour les deux, service non appelé.
- [ ] **Étape 4** : compléter `should_list_matches_without_token` et `should_return_match_without_token` par une assertion :
      `live` absent de la réponse.
- [ ] **Étape 5** : `docs/architecture/api.md` : `live` facultatif et `409` sur `POST /api/v1/kicker/matches`, refus en
      `400` sur la route par code, puis un court paragraphe « Match en direct » (sens de `team` et de `playerId`, bornes,
      déroulé jamais renvoyé, lien vers l'ADR 0011). L'ADR reste `Proposé` : il passe `Accepté` au merge.
- [ ] **Étape 6** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur, tests PostgreSQL non ignorés.
- [ ] **Étape 7** : commit `feat(kickerMatch): accept live matches on match creation`.
