# Plan : Succès

- **Statut** : brouillon (cycle des statuts : `specs/README.md`)
- **Révision** : rouvert le 2026-12-13 par la révision du brief (part des joueurs par niveau) : tâche 10 ajoutée.
- **Révision** : rouvert le 2026-12-11 par la révision du brief (top 2 et top 3 de saison) : tâche 9 ajoutée. Les
  tâches 1 à 8, faites, restent écrites avec les anciens codes `SEASON_RUNNER_UP` et `SEASON_THIRD`, que la tâche 9
  remplace.
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : dans la conversation (10 tâches, mais seule la tâche 10 de la révision du 2026-12-13 reste à faire)

**Objectif** : attribuer automatiquement aux joueurs des succès à niveaux (7 premiers succès), enregistrer leurs niveaux
datés et leur valeur actuelle, et les exposer par `GET /api/v1/kicker/players/{playerId}/achievements`.

**Approche** : chaque succès est une règle du code (`AchievementRule`, un bean `@Component` + `@Order` par succès) qui
mesure l'historique d'un joueur et renvoie une suite de valeurs datées ; une mécanique commune en déduit les niveaux. Le
service d'évaluation charge les historiques et les podiums, applique le catalogue et aligne un agrégat par (joueur,
succès). La façade `KickerEloRecalculationService` devient le point d'entrée unique des écritures de match : création
(succès des joueurs du match après le commit), suppression et recalcul (tous les joueurs, dans la transaction). Un
rattrapage tourne au démarrage et un passage horaire attribue le podium de la dernière saison terminée. Réutilisé :
`KickerSeason` (étendu), `KickerEloVisibilityRules.MIN_RANKED_MATCHES`, le `Clock` de `ClockConfig`, le verrou
`lockForEloRecalculation`, `PlayerService.getPlayer`, le modèle Testcontainers de `KickerMatchRepositoryTests` et
`KickerMatchServiceDefaultEloRecalculationTests`.

**Révision du 2026-12-11** : les règles de saison comptent les saisons terminées à une place **ou mieux** au lieu
d'une place exacte, chacune avec ses seuils. Seules les règles de saison, leurs tests et la doc du catalogue changent :
ni migration (le code est un texte libre), ni changement de l'évaluation, du passage horaire ou de l'endpoint. Les
lignes des anciens codes disparaissent au premier rattrapage, par l'alignement sur le catalogue qui existe déjà.

**Révision du 2026-12-13** : la lecture ajoute à chaque niveau la part des joueurs qui l'ont obtenu. Deux comptages
JPQL à chaque lecture (joueurs avec au moins un match, joueurs par code et par niveau), une petite classe
`AchievementUnlockRatios` pour la division et ses cas à 0, un champ de plus dans le DTO de niveau. Ni migration, ni
changement de l'évaluation, du passage horaire, de la sécurité ou des statuts de l'endpoint.

## Contraintes globales

- Chemins Java relatifs à `src/main/java/com/leogouchon/hubscore/` (tests : `src/test/java/com/leogouchon/hubscore/`).
  Tout le code des succès vit dans le domaine `kicker_match_service`, sauf `PlayerNotFoundException` (`player_service`).
- **Catalogue** (code exact, `@Order`, seuils) : `MATCHES_PLAYED` (10) 10, 50, 100, 250, 500, 1000, 1500, 2000, 5000 ;
  `WINS` (20) 10, 25, 50, 100, 250, 500, 1000 ; `DISTINCT_PARTNERS` (30) 3, 5, 10, 15, 20, 30 ; `ELO_PEAK` (40) 1550,
  1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500 ; `SEASON_CHAMPION` (50, place 1) 1, 2, 3, 5, 8 ;
  `SEASON_TOP_TWO` (60, place 2 ou mieux) 1, 3, 5, 8, 12 ; `SEASON_TOP_THREE` (70, place 3 ou mieux) 1, 3, 5, 10, 15
  (révision du 2026-12-11 ; les tâches 1 à 8 ont livré `SEASON_RUNNER_UP` et `SEASON_THIRD` à 1, 2, 3, 5, 8).
- **Contrat JSON** du brief : `[{ code, level, currentValue, levels: [{ level, threshold, unlockedAt }] }]` ;
  `unlockedAt` `Instant` ISO 8601 UTC ou `null` (présent dans le JSON) ; `level` = 0 sans niveau ; `currentValue`
  `null` pour `ELO_PEAK` avant le 10e match. Révision du 2026-12-13 : chaque niveau gagne `unlockedRatio`, `double`
  entre 0 et 1, non arrondi, jamais `null`.
- Endpoint **public** par la règle `GET /api/v1/kicker/**` existante : `SecurityConfig` ne change pas,
  `@SecurityRequirements()` sur la route. Messages : `"Player not found"` (404),
  `"Invalid value for parameter 'playerId'"` (400, sans nom de classe ni valeur saisie).
- **Seuil de 10 matchs** : `MIN_RANKED_MATCHES` (Sommet d'ELO, podium), jamais un `10` en dur.
- **Frontière de saison** = `KickerSeason`, dans le fuseau de la JVM (écart accepté du brief) : date d'un podium =
  `season.end()`, saison en cours = `KickerSeason.of(clock.instant())`. Aucun `Europe/Paris` ici.
- **Verrou** : toute méthode qui écrit des succès appelle d'abord `matchRepository.lockForEloRecalculation()`
  (commentaire : « achievement writes wait for a running correction, like match writes »).
- `java.time` dans tout le nouveau code, aucun `Timestamp` ; « maintenant » vient du `Clock` injecté.
- `@Transactional` de Spring (`org.springframework.transaction.annotation`), `readOnly = true` sur la lecture ;
  injection par constructeur, sans `@Autowired`.
- Logs d'échec avec les seuls identifiants (match, joueurs, saison) et l'exception, jamais un nom.
- Tests : règle du profil, `should_<comportement>_when_<condition>`, AssertJ. Tests PostgreSQL :
  `spring.config.location=classpath:/`, `@ActiveProfiles({"test", "postgres"})`,
  `@Testcontainers(disabledWithoutDocker = true)`, aucune hypothèse sur le fuseau de la machine (une date locale se
  convertit par `ZoneId.systemDefault()` dans l'assertion).
- Preuve de chaque tâche : `./mvnw -B test` **Docker démarré** → `BUILD SUCCESS`, 0 échec, 0 erreur, tests
  Testcontainers exécutés (un `Skipped` ne compte pas).
- Vérification locale : une base qui a chargé le seed `V9999` refuse `V21` : `make rebuild` avant `make dev`.

## Décisions du plan

- **Écart accepté** : le `400` d'un paramètre mal typé passe par un `@ExceptionHandler(MethodArgumentTypeMismatchException.class)`
  ciblé, pas par `ResponseEntityExceptionHandler` (convention `api-design.md`) ; migrer maintenant changerait le corps
  de toutes les erreurs de Spring MVC, contre le « seul changement visible » du brief. Noté dans la dette P2.
- **Règles rangées dans `service/achievement/`** (accepté) : contrat, historique, catalogue et une classe
  `<Succès>AchievementRule` par succès, `@Component` + `@Order`, sans `@Qualifier` (toujours appelées ensemble). La
  convention « Plusieurs implémentations » est complétée dans `project-structure.md`.
- **Façade gardée sous son nom** (accepté) : `KickerEloRecalculationService` reçoit `handleMatchCreated`. Le renommage
  global (préfixe `Kicker` devenu inutile, façade qui ne fait plus seulement l'ELO) entre en dette P3. Les nouvelles
  classes et tables gardent le préfixe `Kicker` de leurs voisines : le renommage global les inclura.
- `AchievementCatalog` (`@Component`) enveloppe `List<AchievementRule>` et refuse au démarrage un code en double ou des
  seuils non strictement croissants : une règle ajoutée plus tard est contrôlée sans test à écrire.
- Agrégat `KickerPlayerAchievements` (joueur, code, valeur actuelle, `@Version`) et niveaux datés en
  `@ElementCollection` ; `achievement_code` en texte libre sans `CHECK` : ce n'est pas un enum, un nouveau succès
  n'exige aucune migration (brief).
- `PlayedMatch` porte scores, partenaire, adversaires et ELO global après match : les succès suivants (fanny, finish,
  adversaires, duo, série) s'écrivent sans toucher à la mécanique.
- Toutes les écritures de succès prennent le verrou des corrections (`SHARE ROW EXCLUSIVE` sur `kicker_matches`) :
  elles attendent une correction en cours, et deux évaluations ne se croisent jamais. Coût : une création de match
  attend quelques millisecondes pendant une évaluation.
- Après une création : la façade enregistre l'évaluation des joueurs du match en `afterCommit`, **avant** le
  rafraîchissement de la vue (dont un échec interromprait les callbacks suivants) ; `evaluatePlayers` ouvre sa propre
  transaction (`REQUIRES_NEW`), son échec est journalisé et jamais propagé.
- Après une correction : `recalculateElo` de la façade appelle `evaluateAllPlayers` dans sa transaction ; la suppression
  y passe déjà, le rechargement de dev aussi.
- Passage horaire : évalue les joueurs du podium (places 1 à 3) de la dernière saison terminée, seuls à pouvoir gagner
  un podium ; cron `0 0 * * * *` sans zone (une fois par heure, quel que soit le fuseau).
- Rattrapage et passage horaire dans `scheduling/KickerAchievementScheduler`, `@Profile("!test")` : ils ne tournent
  jamais dans les tests qui démarrent l'application (brief) et se testent unitairement.
- `@Order(1)` sur `GlobalKickerEloService`, `@Order(2)` sur `SeasonalKickerEloService` : la façade garde l'ordre de la
  création actuelle (le saisonnier vide le contexte de persistance après chaque joueur).
- Une règle de test `SwitchableTestAchievementRule` sert à la fois au critère « ajouter un succès = une règle » et aux
  tests d'échec de l'évaluation.
- Pas de fichier de convention « tâches planifiées » pour une seule tâche : elle est décrite dans
  `docs/architecture/achievements.md`.
- **Révision du 2026-12-11** :
    - `SeasonPodiumAchievementRule` garde son nom (elle lit les `PodiumFinish`, les places 1 à 3 du podium) et
      compte les saisons terminées à la place `maxPlace` **ou mieux** ; les seuils passent dans son constructeur, car
      les trois règles n'ont plus les mêmes ;
    - les deux classes sont renommées par `git mv` (`SeasonTopTwoAchievementRule`, `SeasonTopThreeAchievementRule`)
      et gardent leur `@Order` (60 et 70) : l'ordre du catalogue ne change pas ;
    - rien à changer dans `KickerAchievementEvaluationServiceDefault` : le passage horaire évalue déjà les joueurs des
      places 1 à 3, c'est-à-dire tout le top 3, et `evaluateAllPlayers` supprime déjà l'agrégat d'un code absent du
      catalogue ;
    - le test PostgreSQL du code retiré insère les vrais anciens codes (`SEASON_RUNNER_UP`, `SEASON_THIRD`, avec un
      niveau) au lieu de `REMOVED_ACHIEVEMENT` : il prouve directement le critère « plus aucune trace des anciens
      codes » ;
    - les ex æquo se prouvent de bout en bout sur PostgreSQL (requête de podium et règles ensemble) : pour une règle,
      une place partagée n'est qu'un numéro de place, déjà couvert par les tests de règle.
- **Révision du 2026-12-13** :
    - le dénominateur se compte sur `kicker_elo` (`COUNT(DISTINCT player_id)`), la source de l'historique des succès
      (`findAllMatchHistory`) : tout joueur qui a un niveau y figure, donc la part ne dépasse jamais 1. Un joueur dont
      tous les matchs sont supprimés garde des agrégats sans niveau mais sort du dénominateur ;
    - deux requêtes JPQL (convention `persistence.md` : JPQL avant le SQL natif), le comptage des niveaux par
      `KEY(l)` sur la collection `unlockedLevels`, lu par une projection de `repository/projection/` ;
    - la division et ses cas à 0 vivent dans `AchievementUnlockRatios` (`service/achievement/`), testée seule ; le DTO
      reçoit une fonction niveau → part (`IntToDoubleFunction`) et ne calcule rien ;
    - un code retiré du catalogue mais encore en base avant le rattrapage n'apparaît pas : seules les règles du
      catalogue sont lues ;
    - le comptage se fait après le contrôle du joueur : un `404` ne coûte aucune requête de plus ;
    - aucune mise en cache : moins d'une milliseconde sur la base de dev, et la part suit aussitôt une écriture.

## Points de vigilance

1. Match enregistré **par code d'accès** : `createMatch` tourne dans la transaction de `createMatchWithCode` ;
   l'évaluation part après le commit englobant, code marqué utilisé (tâche 6 : test de `createMatchWithCode`, puis
   `curl` en conditions réelles).
2. **Rafraîchissement de la vue en échec** après le commit (défaut existant) : l'évaluation des succès a déjà tourné
   (tâche 6 : `should_evaluate_players_before_view_refresh_after_commit`).
3. **Ordre global puis saisonnier** à la création, maintenant porté par la liste de la façade : l'ELO d'un match créé
   reste celui du recalcul (tâche 6 : `@Order` et `should_compute_same_elo_at_creation_as_full_recalculation`).
4. **Passage horaire pile à la frontière**, quel que soit le fuseau de la machine : la saison qui vient de finir est
   attribuée, datée de sa fin (tâche 5 : `should_award_podium_of_season_ending_at_current_instant`).
5. **Joueur à 9 matchs** qui consulte sa fiche : `ELO_PEAK.currentValue` à `null`, les autres valeurs à leur compte
   (tâches 4, 6 et 8).

Révision du 2026-12-11 :

1. **Base qui contient déjà les anciens codes** : celle de `make dev` (projet Docker `hubscore-feat-achievement`, 28
   lignes `SEASON_RUNNER_UP` et 28 `SEASON_THIRD` relevées le 2026-12-11) → elles disparaissent au redémarrage de
   l'API, par le rattrapage (tâche 9 : test PostgreSQL avec les anciens codes). **Ne pas lancer `make rebuild`** avant
   que la vérification ait constaté ce retrait sur cette base.
2. **Champion d'une saison** → la même saison avance `SEASON_CHAMPION`, `SEASON_TOP_TWO` et `SEASON_TOP_THREE`,
   chacun daté de la fin de saison, y compris par le passage horaire (tâche 9 :
   `should_count_first_place_for_every_season_achievement` et `should_award_last_finished_season_podium`).
3. **Ex æquo 1, 2, 2, 4** → les deux 2es avancent le top 2 et le top 3, le 4e rien ; **1, 1, 3** → les deux
   champions avancent les trois succès, le 3e le top 3 seul (tâche 9 :
   `should_count_tied_places_for_top_two_and_top_three`).
4. **Seuils relevés** : une valeur de 2 ne donne que le niveau 1 du top 2 et du top 3 ; une valeur de 3 donne le
   niveau 2 (tâche 9 : `should_count_seasons_at_place_or_better_with_raised_thresholds`).

Révision du 2026-12-13 :

1. **Joueur sans match consulté** (Elise Belleplace dans la base de dev) → il voit les mêmes parts que les autres,
   sans compter au dénominateur (tâche 10 : `should_return_empty_catalogue_when_player_has_no_achievement` et
   `should_return_share_of_players_with_match_for_each_level`, puis `curl` en conditions réelles).
2. **Joueur avec des agrégats sans niveau** (`ELO_PEAK` avant le 10e match, ou tous ses matchs supprimés) → aucune
   ligne de comptage pour lui (tâche 10 : `should_count_players_by_code_and_level`, agrégat `ELO_PEAK` vide).
3. **Base de dev à garder** : la reconstruction de l'API se fait par
   `docker compose -p hubscore-feat-achievement up -d --build backend`, jamais `make rebuild`, `make clean` ni
   `docker compose down -v` ; les parts renvoyées se comparent à un comptage SQL sur cette base.
4. **Part à 0** → le JSON porte `0.0`, pas `null` ni un champ absent (tâche 10 : test MockMvc, `levels[2]`).

## Carte des fichiers

| Fichier | Action | Responsabilité |
| ------- | ------ | -------------- |
| `src/main/resources/db/migration/V21__create_kicker_player_achievements.sql` | créer | tables des succès des joueurs et de leurs niveaux |
| `kicker_match_service/entity/KickerPlayerAchievements.java` | créer | agrégat (joueur, succès) : valeur actuelle, niveaux datés |
| `kicker_match_service/repository/KickerPlayerAchievementRepository.java` | créer | agrégats avec leurs niveaux |
| `kicker_match_service/service/KickerSeason.java` | modifier | début, fin, saisons voisines, saison d'un `Instant` |
| `kicker_match_service/repository/projection/PlayerMatchHistoryProjection.java` | créer | ligne d'historique d'un joueur |
| `kicker_match_service/repository/projection/SeasonPodiumProjection.java` | créer | place d'un joueur au podium d'une saison |
| `kicker_match_service/repository/KickerEloRepository.java` | modifier | historiques (JPQL) |
| `kicker_match_service/repository/KickerEloSeasonalRepository.java` | modifier | podiums des saisons terminées (natif) |
| `kicker_match_service/service/achievement/*.java` | créer | contrat, historique, catalogue, progression, 7 règles |
| `kicker_match_service/service/KickerAchievementEvaluationService.java` + `impl/…Default` | créer | évaluer et aligner les succès |
| `kicker_match_service/service/KickerEloRecalculationService.java` + `impl/…Default` | modifier | point d'entrée unique : création, correction, succès |
| `kicker_match_service/service/impl/KickerMatchServiceDefault.java` | modifier | création par la façade |
| `kicker_match_service/service/impl/GlobalKickerEloService.java`, `SeasonalKickerEloService.java` | modifier | `@Order` |
| `kicker_match_service/scheduling/KickerAchievementScheduler.java` | créer | rattrapage au démarrage, passage horaire |
| `player_service/exception/PlayerNotFoundException.java` | créer | joueur introuvable → `404` |
| `common/config/GlobalExceptionHandler.java` | modifier | `404` joueur, `400` paramètre mal typé |
| `kicker_match_service/dto/KickerAchievementResponseDTO.java`, `KickerAchievementLevelResponseDTO.java` | créer | réponse de l'endpoint |
| `kicker_match_service/service/KickerAchievementService.java` + `impl/…Default` | créer | lecture des succès d'un joueur |
| `kicker_match_service/controller/KickerAchievementController.java` | créer | `GET /api/v1/kicker/players/{playerId}/achievements` |
| `testutil/TestKickerMatchRows.java`, `TestPlayedMatches.java`, `SwitchableTestAchievementRule.java` | créer | données SQL, historiques, règle de test |
| `docs/architecture/achievements.md`, `docs/process/add-an-achievement.md` | créer | mécanique ; recette d'ajout d'un succès |
| `docs/architecture/{README,api,overview,persistence,elo-and-stats}.md`, `docs/conventions/{api-design,persistence,project-structure}.md`, `docs/process/README.md`, `docs/tech-debt.md` | modifier | doc à jour |

Révision du 2026-12-11 (tâche 9 ; chemins de `service/achievement/` dans `kicker_match_service/service/achievement/`) :

| Fichier | Action | Responsabilité |
| ------- | ------ | -------------- |
| `service/achievement/SeasonPodiumAchievementRule.java` | modifier | saisons terminées à une place ou mieux, seuils par règle |
| `service/achievement/SeasonChampionAchievementRule.java` | modifier | champion : place 1, seuils 1, 2, 3, 5, 8 |
| `service/achievement/SeasonRunnerUpAchievementRule.java` → `SeasonTopTwoAchievementRule.java` | renommer | top 2 : place 2 ou mieux, seuils 1, 3, 5, 8, 12 |
| `service/achievement/SeasonThirdAchievementRule.java` → `SeasonTopThreeAchievementRule.java` | renommer | top 3 : place 3 ou mieux, seuils 1, 3, 5, 10, 15 |
| `SeasonPodiumAchievementRuleTests.java`, `AchievementCatalogTests.java` (tests de `service/achievement/`) | modifier | règles de saison, ordre du catalogue |
| `kicker_match_service/service/KickerAchievementEvaluationServiceDefaultCatchUpTests.java` | modifier | podium de fin de saison, ex æquo, sur PostgreSQL |
| `kicker_match_service/service/KickerMatchServiceDefaultAchievementTests.java` | modifier | catalogue de l'endpoint, retrait des anciens codes |
| `docs/architecture/achievements.md` | modifier | tableau du catalogue, fin de saison |

Révision du 2026-12-13 (tâche 10 ; chemins relatifs à `kicker_match_service/`) :

| Fichier | Action | Responsabilité |
| ------- | ------ | -------------- |
| `service/achievement/AchievementUnlockRatios.java` | créer | part des joueurs d'un niveau, cas à 0 |
| `repository/projection/AchievementLevelUnlockCountProjection.java` | créer | nombre de joueurs par code et niveau |
| `repository/KickerEloRepository.java` | modifier | nombre de joueurs avec au moins un match (JPQL) |
| `repository/KickerPlayerAchievementRepository.java` | modifier | joueurs par code et niveau obtenu (JPQL) |
| `dto/KickerAchievementLevelResponseDTO.java`, `dto/KickerAchievementResponseDTO.java` | modifier | champ `unlockedRatio` |
| `service/KickerAchievementService.java`, `service/impl/KickerAchievementServiceDefault.java` | modifier | comptages et parts à la lecture |
| tests : `AchievementUnlockRatiosTests` (créer), `KickerAchievementServiceDefaultTests`, `KickerEloRepositoryTests`, `KickerPlayerAchievementRepositoryTests`, `KickerAchievementControllerTests`, `KickerMatchServiceDefaultAchievementTests` | modifier | preuves de la tâche 10 |
| `docs/architecture/achievements.md`, `docs/architecture/api.md` | modifier | contrat de lecture |

---

### Tâche 1 : Tables et entité des succès

**Fichiers** :

- Créer : `src/main/resources/db/migration/V21__create_kicker_player_achievements.sql`,
  `kicker_match_service/entity/KickerPlayerAchievements.java`,
  `kicker_match_service/repository/KickerPlayerAchievementRepository.java`
- Modifier : `docs/architecture/persistence.md`
- Tester : `kicker_match_service/entity/KickerPlayerAchievementsTests.java`,
  `kicker_match_service/repository/KickerPlayerAchievementRepositoryTests.java` (Testcontainers)

**Interfaces** :

- Fournit : `KickerPlayerAchievements(UUID playerId, String achievementCode)` ;
  `boolean applyEvaluation(Integer currentValue, Map<Integer, Instant> unlockedLevels)` ; `int level()` ;
  `Map<Integer, Instant> getUnlockedLevels()` (vue non modifiable) ; `getId()`, `getPlayerId()`,
  `getAchievementCode()`, `getCurrentValue()`, `getVersion()`. Repository : `findAllByPlayerIdIn(Collection<UUID>)` et
  `findAll()` redéclaré, tous deux `@EntityGraph(attributePaths = "unlockedLevels")`.

- [ ] **Étape 1** : migration `V21` :
    - `kicker_player_achievements` : `id UUID` (`pk_kicker_player_achievements`), `player_id UUID NOT NULL`
      (`fk_kicker_player_achievements_player` → `players(id)` `ON DELETE CASCADE`), `achievement_code VARCHAR(64) NOT
      NULL`, `current_value INTEGER` (nullable), `version BIGINT NOT NULL DEFAULT 0`,
      `uq_kicker_player_achievements_player_code UNIQUE (player_id, achievement_code)` ;
    - `kicker_player_achievement_levels` : `player_achievement_id UUID NOT NULL`
      (`fk_kicker_player_achievement_levels_player_achievement` → `kicker_player_achievements(id)` `ON DELETE
      CASCADE`), `level INTEGER NOT NULL` (`chk_kicker_player_achievement_levels_level CHECK (level >= 1)`),
      `unlocked_at TIMESTAMP WITH TIME ZONE NOT NULL`, `pk_kicker_player_achievement_levels (player_achievement_id,
      level)`.
- [ ] **Étape 2** : entité `@Table(name = "kicker_player_achievements")`, `@Getter`, sans setter, constructeur
  `protected` sans argument ; `playerId` et `achievementCode` `updatable = false` ; niveaux en `@ElementCollection`
  (`@CollectionTable(name = "kicker_player_achievement_levels", joinColumns = @JoinColumn(name =
  "player_achievement_id"))`, `@MapKeyColumn(name = "level")`, `@Column(name = "unlocked_at", nullable = false)`).
    - le constructeur refuse un joueur nul ou un code nul ou vide (`IllegalArgumentException`) ;
    - `applyEvaluation` refuse un niveau < 1 ou une date nulle (`IllegalArgumentException`) ; valeur et niveaux
      identiques → rien ne change, renvoie `false` ; sinon remplace la valeur et le contenu de la map existante
      (`clear` + `putAll`), renvoie `true` ;
    - `level()` : plus haut niveau obtenu, `0` si aucun.
- [ ] **Étape 3** : `KickerPlayerAchievementRepository extends JpaRepository<KickerPlayerAchievements, UUID>` avec les
  deux méthodes de **Interfaces**.
- [ ] **Étape 4** : test `KickerPlayerAchievementsTests` (sans Spring) :
    - `should_store_value_and_levels_when_evaluation_is_applied` : `applyEvaluation(37, {1: 2025-03-04T12:31:00Z, 2:
      2025-06-18T17:02:00Z})` → `true`, valeur 37, les deux dates, `level()` 2 ;
    - `should_return_false_when_evaluation_is_identical` ;
    - `should_remove_level_when_no_longer_unlocked` : niveaux 1 et 2 puis `applyEvaluation(99, {1: …})` → `true`,
      `level()` 1 ;
    - `should_return_level_zero_when_no_level_is_unlocked` ;
    - `should_reject_level_below_one_or_missing_date`, `should_reject_missing_player_or_code`.
- [ ] **Étape 5** : test `KickerPlayerAchievementRepositoryTests` (`@DataJpaTest`, modèle de
  `KickerMatchRepositoryTests`, joueur inséré en SQL) :
    - `should_reload_achievements_with_levels_and_null_value` : `WINS` (37, deux niveaux) et `ELO_PEAK` (`null`, aucun
      niveau), `flush` puis `clear`, `findAllByPlayerIdIn` → mêmes valeurs et mêmes `Instant` ;
    - `should_reject_second_achievement_with_same_code_for_player` : `DataIntegrityViolationException` ;
    - `should_delete_achievements_and_levels_when_player_is_deleted` : `DELETE FROM players` → les deux tables vides.
- [ ] **Étape 6** : `docs/architecture/persistence.md` : les deux tables dans le schéma.
- [ ] **Étape 7** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`.
- [ ] **Étape 8** : commit `feat(kicker): add player achievements tables and entity`.

### Tâche 2 : Bornes de saison, historiques et podiums

**Fichiers** :

- Créer : `kicker_match_service/repository/projection/PlayerMatchHistoryProjection.java`,
  `kicker_match_service/repository/projection/SeasonPodiumProjection.java`, `testutil/TestKickerMatchRows.java`
- Modifier : `kicker_match_service/service/KickerSeason.java`, `KickerEloRepository.java`,
  `KickerEloSeasonalRepository.java`
- Tester : `kicker_match_service/service/KickerSeasonTests.java`,
  `kicker_match_service/repository/KickerEloRepositoryTests.java` et `KickerEloSeasonalRepositoryTests.java`
  (Testcontainers, à créer)

**Interfaces** :

- Fournit :
    - `KickerSeason.of(Instant)`, `LocalDateTime start()`, `Instant end()`, `KickerSeason previous()`,
      `KickerSeason next()` ;
    - `PlayerMatchHistoryProjection` : `UUID getPlayerId()`, `UUID getMatchId()`, `Instant getPlayedAt()`,
      `Integer getScoreA()`, `Integer getScoreB()`, `UUID getPlayer1AId()`, `UUID getPlayer2AId()`,
      `UUID getPlayer1BId()`, `UUID getPlayer2BId()`, `Integer getGlobalEloAfter()` ;
    - `KickerEloRepository.findMatchHistoryByPlayerIdIn(Collection<UUID> playerIds)` et `findAllMatchHistory()` →
      `List<PlayerMatchHistoryProjection>` ;
    - `SeasonPodiumProjection` : `UUID getPlayerId()`, `Integer getSeasonYear()`, `Integer getSeasonQuarter()`,
      `Integer getPlace()` ;
    - `KickerEloSeasonalRepository.findSeasonPodiums(LocalDateTime currentSeasonStart, int minRankedMatches)` →
      `List<SeasonPodiumProjection>` ;
    - `TestKickerMatchRows` (méthodes statiques, premier paramètre `JdbcTemplate`) : `insertPlayer(UUID)`,
      `insertMatch(UUID matchId, LocalDateTime playedAt, UUID player1A, UUID player2A, UUID player1B, UUID player2B,
      int scoreA, int scoreB)`, `insertEloRows(UUID matchId, LocalDateTime playedAt, UUID playerId, int globalEloAfter,
      int seasonalEloAfter)` (saison déduite de `playedAt`), `insertRankedMatches(UUID playerId, int count,
      LocalDateTime lastPlayedAt, int eloAfterLast)` (victoires 10-5, un jour d'écart, contre un adversaire nouveau sans
      ligne d'ELO, comme `KickerMatchRepositoryTests.insertMatches`).

- [ ] **Étape 1** : `KickerSeason` : `of(Instant)` découpe `LocalDateTime.ofInstant(instant, ZoneId.systemDefault())`
  comme `of(Timestamp)` (même commentaire sur la dette de fuseau) ; `start()` = 1er jour du trimestre à 0 h ; `end()` =
  `next().start()` à `ZoneId.systemDefault()` ; `previous()` / `next()` changent d'année entre T4 et T1.
- [ ] **Étape 2** : historiques en **JPQL** sur `KickerElo` joint à son match, `LEFT JOIN` sur `player2A` et
  `player2B` (nuls en 1 contre 1 : aucune jointure interne implicite sur eux), tri `createdAt` puis `id` du match.
  `getPlayedAt()` en `Instant` (conversion de Spring Data, prouvée à l'étape 5).
- [ ] **Étape 3** : `findSeasonPodiums` en **SQL natif**, mêmes critères que `getSeasonPlayerStats` mais sur les
  tables (la vue est périmée pendant une correction) : `kicker_elo_seasonal` joint à `kicker_matches`, saison =
  `EXTRACT(YEAR / QUARTER FROM km.created_at)` castée en `INTEGER`, matchs `km.created_at < :currentSeasonStart`,
  ELO saisonnier après le dernier match du joueur dans la saison, au moins `:minRankedMatches` matchs dans la saison,
  `RANK() OVER (PARTITION BY saison ORDER BY elo DESC)`, lignes `place <= 3`.
- [ ] **Étape 4** : tests `KickerSeasonTests` :
    - `should_start_second_quarter_on_april_first_at_midnight` : `(2026, 2).start()` = `2026-04-01T00:00` ;
    - `should_end_season_at_start_of_next_one` : `of((2026, 4).end())` = `(2027, 1)` et
      `of((2026, 4).end().minusNanos(1))` = `(2026, 4)` ;
    - `should_change_year_between_fourth_and_first_quarter` : `(2026, 4).next()` = `(2027, 1)`,
      `(2027, 1).previous()` = `(2026, 4)` ;
    - `should_find_same_season_from_instant_and_timestamp`.
- [ ] **Étape 5** : test `KickerEloRepositoryTests` :
    - `should_return_history_in_order_with_teams_scores_and_global_elo` : A, B contre C, D (10-7) le
      `2026-01-05T12:00`, puis C contre A (6-10) le lendemain → deux lignes pour A dans l'ordre, joueurs, scores, ELO
      après match, `player2*` nuls au 2e, `playedAt` = `2026-01-05T12:00` à `ZoneId.systemDefault()` ;
    - `should_return_only_given_players` ; `should_return_history_of_all_players`.
- [ ] **Étape 6** : test `KickerEloSeasonalRepositoryTests` (`currentSeasonStart` = `2026-04-01T00:00`, vue
  rafraîchie avant chaque comparaison) :
    - `should_find_same_podium_as_displayed_season_ranking` : T1 2026 : A et B à 1600, C à 1550, D à 1500 (10 matchs
      chacun), E à 1700 avec 9 matchs ; T4 2025 : F avec 5 matchs → podiums `{A: 1, B: 1, C: 3}` pour T1 2026, aucun
      pour T4 2025, identiques aux rangs 1 à 3 de `getSeasonPlayerStats(…, 10)` ;
    - `should_share_second_place_and_skip_third_when_tied` : 1600, 1550, 1550, 1500 → 1, 2, 2, pas de 3e ;
    - `should_award_only_existing_places_when_less_than_three_ranked` : deux classés → places 1 et 2 ;
    - `should_rank_by_elo_after_last_match_of_season` ; `should_ignore_current_season` : matchs de T2 2026 → aucune
      ligne T2 2026.
- [ ] **Étape 7** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`.
- [ ] **Étape 8** : commit `feat(kicker): add season bounds and achievement history queries`.

### Tâche 3 : Mécanique des règles et succès de matchs

**Fichiers** :

- Créer, dans `kicker_match_service/service/achievement/` : `AchievementRule.java`, `AchievementCatalog.java`,
  `AchievementStep.java`, `AchievementProgress.java`, `PlayerHistory.java`, `PlayedMatch.java`, `PodiumFinish.java`,
  `MatchesPlayedAchievementRule.java`, `WinsAchievementRule.java`, `DistinctPartnersAchievementRule.java` ;
  `testutil/TestPlayedMatches.java`
- Modifier : `docs/conventions/project-structure.md`
- Tester, dans le même package : `AchievementProgressTests.java`, `AchievementCatalogTests.java`,
  `PlayedMatchTests.java`, `MatchesPlayedAchievementRuleTests.java`, `WinsAchievementRuleTests.java`,
  `DistinctPartnersAchievementRuleTests.java`

**Interfaces** :

- Utilise : `PlayerMatchHistoryProjection`, `KickerSeason` (tâche 2).
- Fournit :
    - `interface AchievementRule { String code(); List<Integer> thresholds(); AchievementProgress measure(PlayerHistory history); }` ;
    - `AchievementCatalog(List<AchievementRule> rules)`, `List<AchievementRule> rules()` (ordre `@Order`),
      `boolean contains(String code)` ;
    - `record AchievementStep(Instant reachedAt, int value)` ;
    - `record AchievementProgress(Integer currentValue, List<AchievementStep> steps)` et
      `Map<Integer, Instant> unlockedLevels(List<Integer> thresholds)` ;
    - `record PlayerHistory(UUID playerId, List<PlayedMatch> matches, List<PodiumFinish> podiumFinishes)` et
      `static PlayerHistory empty(UUID playerId)` ;
    - `record PlayedMatch(UUID matchId, Instant playedAt, int ownScore, int opponentScore, UUID partnerId,
      List<UUID> opponentIds, int globalEloAfter)`, `boolean won()` et `static PlayedMatch from(PlayerMatchHistoryProjection row)` ;
    - `record PodiumFinish(KickerSeason season, int place, Instant awardedAt)` ;
    - `TestPlayedMatches.playedMatch(int day, boolean won, UUID partnerId, int globalEloAfter)` et `at(int day)`
      (`2026-01-01T12:00:00Z` + `day` jours).

- [ ] **Étape 1** : contrat : `matches` et `steps` en ordre chronologique, valeurs des pas non décroissantes ;
  `unlockedLevels` : niveau n (depuis 1) → `reachedAt` du premier pas dont la valeur est `>= thresholds.get(n - 1)`,
  niveau absent sinon.
- [ ] **Étape 2** : `AchievementCatalog` (`@Component`) : trie une copie de la liste par
  `AnnotationAwareOrderComparator` ; `IllegalStateException` au démarrage si deux règles ont le même code ou si les
  seuils d'une règle sont vides ou pas strictement croissants.
- [ ] **Étape 3** : `PlayedMatch.from` : le joueur est en équipe A s'il est `player1A` ou `player2A` ; `ownScore` /
  `opponentScore` selon son équipe ; `won()` = `ownScore > opponentScore` ; `partnerId` = l'autre joueur de son équipe,
  `null` en 1 contre 1 ; `opponentIds` = joueurs non nuls de l'autre équipe ; `globalEloAfter` = ELO global après.
- [ ] **Étape 4** : règles `@Component` + `@Order` et seuils des **Contraintes globales** :
    - `MatchesPlayedAchievementRule` : un pas par match (valeur = rang du match) ; valeur actuelle = matchs joués ;
    - `WinsAchievementRule` : un pas par victoire ; valeur = victoires ;
    - `DistinctPartnersAchievementRule` : un pas par match qui apporte un partenaire jamais vu, gagné ou perdu, 1 contre
      1 ignoré ; valeur = partenaires distincts.
- [ ] **Étape 5** : tests :
    - `AchievementProgressTests` : `should_unlock_level_when_value_equals_threshold`,
      `should_date_each_level_from_first_step_reaching_its_threshold`,
      `should_date_two_levels_from_same_step_when_value_jumps_over_both`,
      `should_return_no_level_when_no_step_reaches_first_threshold` ;
    - `AchievementCatalogTests` : `should_list_rules_in_order`, `should_reject_duplicate_codes`,
      `should_reject_thresholds_not_strictly_increasing` ;
    - `PlayedMatchTests` : joueur de l'équipe A gagnante (partenaire, deux adversaires, `won()`), joueur de l'équipe B
      perdante, 1 contre 1 (partenaire `null`, un adversaire) ;
    - `MatchesPlayedAchievementRuleTests` : `should_date_level_one_from_tenth_match` (9 matchs → valeur 9, aucun
      niveau ; 10 → niveau 1 daté du 10e), `should_return_zero_when_no_match` ;
    - `WinsAchievementRuleTests.should_date_level_one_from_tenth_win_when_losses_are_interleaved` ;
    - `DistinctPartnersAchievementRuleTests` : `should_count_partner_once_whether_won_or_lost`,
      `should_ignore_singles_matches` (3e partenaire distinct → niveau 1 daté de ce match, valeur 3).
- [ ] **Étape 6** : `docs/conventions/project-structure.md` : `service/achievement/` dans l'arborescence ;
  « Plusieurs implémentations » : 3e cas, des règles sans état appelées toutes ensemble (`<Succès>AchievementRule`,
  `@Component` + `@Order`, injectées par `AchievementCatalog`, sans `@Qualifier`).
- [ ] **Étape 7** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 8** : commit `feat(kicker): add achievement rules for matches, wins and partners`.

### Tâche 4 : Sommet d'ELO et podiums de saison

**Fichiers** :

- Créer, dans `kicker_match_service/service/achievement/` : `EloPeakAchievementRule.java`,
  `SeasonPodiumAchievementRule.java` (abstraite), `SeasonChampionAchievementRule.java`,
  `SeasonRunnerUpAchievementRule.java`, `SeasonThirdAchievementRule.java`
- Modifier : `AchievementCatalogTests.java`
- Tester : `EloPeakAchievementRuleTests.java`, `SeasonPodiumAchievementRuleTests.java`

**Interfaces** :

- Utilise : `AchievementRule`, `PlayerHistory`, `PodiumFinish`, `TestPlayedMatches` (tâche 3).
- Fournit : `protected SeasonPodiumAchievementRule(String code, int place)` ; les quatre règles `@Component`.

- [ ] **Étape 1** : `EloPeakAchievementRule` : ignore les `MIN_RANKED_MATCHES - 1` premiers matchs ; à partir du 10e,
  un pas à chaque nouveau maximum de `globalEloAfter` (le 10e en est toujours un) ; valeur = ce maximum, `null` avant
  le 10e match.
- [ ] **Étape 2** : `SeasonPodiumAchievementRule` : un pas par `PodiumFinish` de sa `place`, daté de `awardedAt`, dans
  l'ordre des dates ; valeur = nombre de ces podiums. Sous-classes : places 1, 2 et 3.
- [ ] **Étape 3** : tests :
    - `EloPeakAchievementRuleTests` : `should_ignore_elo_before_tenth_match` (1600 au 5e match, 1540 au 10e → aucun
      niveau, valeur 1540), `should_date_level_from_tenth_match_when_threshold_already_exceeded` (1560 au 10e → niveau 1
      daté du 10e), `should_date_level_from_first_match_reaching_threshold_after_tenth`,
      `should_keep_peak_when_elo_goes_down`, `should_return_null_value_when_less_than_ten_matches` (9 matchs) ;
    - `SeasonPodiumAchievementRuleTests` : champion de deux saisons → valeur 2, niveaux 1 et 2 datés de la fin de
      chaque saison ; champion de 4 saisons → valeur 4, niveau 3 ; champion de 9 saisons → valeur 9, les 5 niveaux
      datés ; une 2e place ne compte que pour
      `SEASON_RUNNER_UP`, une 3e que pour `SEASON_THIRD` ; aucun podium → valeur 0, aucun niveau ;
    - `AchievementCatalogTests.should_list_catalogue_in_order` : les 7 règles réelles dans un ordre mélangé →
      `rules()` donne les 7 codes dans l'ordre du brief.
- [ ] **Étape 4** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 5** : commit `feat(kicker): add elo peak and season podium achievement rules`.

### Tâche 5 : Service d'évaluation des succès

**Fichiers** :

- Créer : `kicker_match_service/service/KickerAchievementEvaluationService.java`,
  `kicker_match_service/service/impl/KickerAchievementEvaluationServiceDefault.java`
- Tester : `kicker_match_service/service/KickerAchievementEvaluationServiceDefaultTests.java`,
  `kicker_match_service/service/KickerAchievementEvaluationServiceDefaultCatchUpTests.java` (Testcontainers,
  `@SpringBootTest`)

**Interfaces** :

- Utilise : repositories et projections des tâches 1 et 2, `AchievementCatalog` et records des tâches 3 et 4.
- Fournit : `void evaluatePlayers(Collection<UUID> playerIds)`, `void evaluateAllPlayers()`,
  `void evaluateLastFinishedSeasonPodium()`. Constructeur du `Default` : `(KickerMatchRepository, KickerEloRepository,
  KickerEloSeasonalRepository, KickerPlayerAchievementRepository, AchievementCatalog, Clock)`.

- [ ] **Étape 1** : transactions :
    - `evaluatePlayers` : `@Transactional(propagation = Propagation.REQUIRES_NEW)`, commentaire « called after the
      match commit: must not join the committed transaction, and its failure must not undo the match » ; ensemble vide
      → retour immédiat, aucune requête ;
    - `evaluateAllPlayers` et `evaluateLastFinishedSeasonPodium` : `@Transactional` (rejoint la transaction d'une
      correction : tout ou rien) ;
    - Javadoc de l'interface : qui appelle chaque méthode et dans quelle transaction.
- [ ] **Étape 2** : déroulé commun, dans une méthode privée (jamais un appel d'une méthode publique à une autre : proxy
  transactionnel) :
    - verrou, puis podiums : `findSeasonPodiums(KickerSeason.of(clock.instant()).start(), MIN_RANKED_MATCHES)` →
      `PodiumFinish(saison, place, saison.end())` par joueur ;
    - historiques groupés par joueur en `PlayedMatch.from` (ordre conservé), agrégats existants ;
    - par joueur évalué, pour chaque règle du catalogue : `measure`, puis
      `applyEvaluation(currentValue, unlockedLevels(thresholds))` sur l'agrégat existant ou un nouveau ; nouveaux
      agrégats par `saveAll` ; agrégat d'un code absent du catalogue supprimé.
- [ ] **Étape 3** : joueurs évalués et lectures :
    - `evaluatePlayers` : ceux reçus ; `findMatchHistoryByPlayerIdIn`, `findAllByPlayerIdIn` ;
    - `evaluateAllPlayers` : joueurs ayant un match ∪ joueurs ayant un agrégat ; `findAllMatchHistory`, `findAll` ;
    - `evaluateLastFinishedSeasonPodium` : joueurs du podium de `KickerSeason.of(clock.instant()).previous()` (aucun →
      rien d'autre) ; lectures de `evaluatePlayers`.
- [ ] **Étape 4** : test `KickerAchievementEvaluationServiceDefaultTests` (Mockito, catalogue réel de
  `MatchesPlayedAchievementRule` et `SeasonChampionAchievementRule`, `Clock.fixed(2026-05-15T12:00:00Z)`) :
    - `should_lock_before_reading` ;
    - `should_create_achievements_with_level_dated_from_tenth_match` : 10 lignes pour A → `saveAll` de
      `MATCHES_PLAYED` (10, niveau 1 daté du 10e match) et `SEASON_CHAMPION` (0, aucun niveau) ;
    - `should_remove_level_and_redate_when_history_is_corrected` : agrégat existant (niveaux 1 et 2) et 49 lignes →
      valeur 49, niveau 1 seul, daté du nouveau 10e match ;
    - `should_realign_levels_when_thresholds_change` (règle de test au code `MATCHES_PLAYED`) : seuil 25 → 50 avec 60
      matchs → niveau 2 redaté du 50e ; seuil 10 → 20 avec 12 matchs → niveau 1 retiré ;
    - `should_not_write_when_evaluated_twice` : agrégats déjà alignés → aucun nouvel agrégat, aucune suppression,
      `applyEvaluation` renvoie `false` ;
    - `should_load_only_given_players` et `should_not_query_when_no_player_is_given` ;
    - `should_evaluate_players_with_match_or_achievement_and_delete_unknown_codes_when_evaluating_all` ;
    - `should_award_last_finished_season_podium_dated_at_season_end` : podiums T1 2026 (A 1, B 1, C 3) et T4 2025
      (D 1) → seuls A, B et C évalués, `SEASON_CHAMPION` de A daté de `(2026, 1).end()` ;
    - `should_award_podium_of_season_ending_at_current_instant` : horloge à `(2026, 2).start()` à
      `ZoneId.systemDefault()` → podium de `(2026, 1)` ;
    - `should_exclude_current_season_from_podiums` : `findSeasonPodiums(2026-04-01T00:00, 10)`.
- [ ] **Étape 5** : test `KickerAchievementEvaluationServiceDefaultCatchUpTests` (PostgreSQL, sans `@Transactional`,
  `@TestConfiguration` avec un `@Primary Clock` fixé au `2026-04-15T12:00:00Z`, données par `TestKickerMatchRows`) :
    - `should_award_historical_levels_when_catching_up` : A, seul classé de T1 2026 (10 matchs, dernier le
      `2026-03-20T12:00`) → `MATCHES_PLAYED` niveau 1 daté du 10e match, `SEASON_CHAMPION` valeur 1 daté de
      `(2026, 1).end()`, `ELO_PEAK` renseigné ;
    - `should_change_nothing_when_catching_up_twice` : identifiants, valeurs, `version` et niveaux identiques ;
    - `should_award_last_finished_season_podium` : A (1600) et B (1550) classés en T1 2026, C à 9 matchs →
      `evaluateLastFinishedSeasonPodium()` : A champion, B vice-champion, aucun agrégat pour C ; un second passage
      ne change rien (`version` identique).
- [ ] **Étape 6** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`.
- [ ] **Étape 7** : commit `feat(kicker): evaluate player achievements from match history`.

### Tâche 6 : Point d'entrée unique des écritures de match

**Fichiers** :

- Modifier : `kicker_match_service/service/KickerEloRecalculationService.java`,
  `service/impl/KickerEloRecalculationServiceDefault.java`, `service/impl/KickerMatchServiceDefault.java`,
  `service/impl/GlobalKickerEloService.java`, `service/impl/SeasonalKickerEloService.java` ;
  `docs/architecture/elo-and-stats.md`, `docs/architecture/overview.md`, `docs/conventions/persistence.md`,
  `docs/conventions/project-structure.md`, `docs/tech-debt.md`
- Créer : `testutil/SwitchableTestAchievementRule.java`
- Tester : `KickerEloRecalculationServiceDefaultTests.java`, `KickerMatchServiceDefaultTests.java`,
  `KickerMatchServiceDefaultPublicCreateTests.java`, `KickerMatchServiceDefaultAchievementTests.java`
  (Testcontainers, `@SpringBootTest`, à créer)

**Interfaces** :

- Utilise : `KickerAchievementEvaluationService` (tâche 5).
- Fournit : `KickerEloRecalculationService.handleMatchCreated(KickerMatches match)` ; constructeur de la façade
  `(KickerMatchRepository, List<KickerEloService>, PlayerMatchFactsViewService, KickerAchievementEvaluationService)` ;
  constructeur de `KickerMatchServiceDefault` `(KickerMatchRepository, KickerEloRepository,
  KickerEloSeasonalRepository, PlayerService, EloCalculatorService, KickerMatchAccessCodeService,
  KickerEloRecalculationService)` ; `SwitchableTestAchievementRule` (code `TEST_ACHIEVEMENT`,
  `@Order(Ordered.LOWEST_PRECEDENCE)`, seuils 1 et 2, valeur = matchs joués, `setFailing(boolean)` : lève
  `IllegalStateException` tant qu'il vaut `true`).

- [ ] **Étape 1** : façade :
    - `recalculateElo()` : verrou, matchs, `recalculateAll` de chaque variante, puis `evaluateAllPlayers()`, puis
      `refreshAfterCommit()` ;
    - `handleMatchCreated(match)` (`@Transactional`) : identifiants des joueurs relevés d'abord, `calculateElo(match)`
      de chaque variante dans l'ordre de la liste, puis l'évaluation des joueurs en `afterCommit` (directe sans
      transaction active, comme `refreshAfterCommit`), puis `refreshAfterCommit()` ;
    - l'évaluation après commit attrape toute `RuntimeException` et journalise
      `"Achievement evaluation failed after match {} for players {}"` ; commentaire : enregistrée avant le
      rafraîchissement, dont l'échec interromprait les callbacks suivants.
- [ ] **Étape 2** : `@Order(1)` sur `GlobalKickerEloService`, `@Order(2)` sur `SeasonalKickerEloService` (commentaire :
  global first, the seasonal service clears the persistence context).
- [ ] **Étape 3** : `KickerMatchServiceDefault.createMatch` : `save`, puis `eloRecalculationService.handleMatchCreated(match)` ;
  retirer les deux services d'ELO qualifiés, `PlayerMatchFactsViewService` et l'`@Autowired` du constructeur.
  `deleteMatch` et `recalculateElo` inchangés.
- [ ] **Étape 4** : tests unitaires :
    - `KickerEloRecalculationServiceDefaultTests` : test existant complété (`evaluateAllPlayers` entre les recalculs et
      `refreshAfterCommit`) ; `should_propagate_failure_when_evaluation_fails_during_recalculation` ;
      `should_calculate_elo_in_order_and_evaluate_match_players_after_commit` (synchronisation de transaction simulée :
      rien avant `afterCommit`, puis `evaluatePlayers({A, B, C, D})`) ;
      `should_evaluate_players_immediately_when_no_transaction_is_active` ;
      `should_evaluate_players_before_view_refresh_after_commit` (le rafraîchissement enregistre un callback qui lève) ;
      `should_log_and_swallow_failure_when_evaluation_after_match_fails` ;
    - `KickerMatchServiceDefaultTests` : constructeur ; `should_create_match_through_facade` ;
    - `KickerMatchServiceDefaultPublicCreateTests` : `handleMatchCreated(match)` remplace les trois vérifications
      d'ELO et de vue ; le code est marqué utilisé.
- [ ] **Étape 5** : test `KickerMatchServiceDefaultAchievementTests` (modèle de
  `KickerMatchServiceDefaultEloRecalculationTests`, `@Import` d'une configuration qui déclare la règle de test,
  `TRUNCATE ... kicker_player_achievements, players CASCADE`, joueurs A, B, C, D en SQL, règle non défaillante) :
    - `should_unlock_level_dated_from_tenth_match_when_match_is_created` : 9 `createMatch(A, null, B, null, 10, 5,
      null)` → `ELO_PEAK` de A à `null` ; 10e → A : `MATCHES_PLAYED` 10 et niveau 1 daté du `created_at` du 10e match,
      `WINS` 10, `ELO_PEAK` renseigné ; B : `WINS` 0 sans niveau ;
    - `should_realign_every_player_when_match_is_deleted` : A contre B 10 fois, C contre D 3 fois, agrégat
      `MATCHES_PLAYED` de C faussé en SQL (valeur 99, niveau 3) → `deleteMatch(1er match de A)` → A : 9, sans niveau,
      `ELO_PEAK` `null` ; C : 3, sans niveau ;
    - `should_remove_unknown_code_when_elo_is_recalculated` : agrégat `REMOVED_ACHIEVEMENT` inséré en SQL → absent,
      les codes du catalogue présents ;
    - `should_keep_match_and_elo_when_evaluation_fails_after_creation` : règle défaillante → `createMatch` rend le
      match ; match et lignes d'ELO en base, aucun agrégat pour ses joueurs ;
    - `should_repair_achievements_at_next_match_after_failed_evaluation` : 1er match en échec, 2e sans → A :
      `TEST_ACHIEVEMENT` niveaux 1 et 2 datés des deux matchs, `MATCHES_PLAYED` 2 ;
    - `should_keep_match_when_evaluation_fails_during_deletion` : `deleteMatch` lève, match et ELO toujours là ;
    - `should_compute_same_elo_at_creation_as_full_recalculation` : A, B contre C, D (10-6), A contre C (10-8), B, D
      contre A, C (10-9), C contre D (4-10) créés par `createMatch` → `kicker_elo` et `kicker_elo_seasonal` identiques
      avant et après `recalculateElo()`.
- [ ] **Étape 6** : doc :
    - `elo-and-stats.md` (« Créer, supprimer, recalculer », fichiers clés) et `overview.md` (parcours d'une
      requête) : la création passe par la façade ; succès des joueurs du match après le commit, de tous les joueurs
      dans la transaction d'une correction ;
    - `conventions/persistence.md` (« Données dérivées ») et `project-structure.md` (« Plusieurs implémentations ») :
      la façade enchaîne aussi les succès ; « État » passé à ✅ ;
    - `tech-debt.md` : retirer la ligne P2 « La création d'un match appelle encore… » ; ajouter en P3 le renommage
      global (préfixe `Kicker` inutile depuis le retrait du squash, `KickerEloRecalculationService` qui gère aussi la
      création et les succès), PR dédiée avec ADR (lien ADR 0004).
- [ ] **Étape 7** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, tests existants de création et
  d'ELO verts.
- [ ] **Étape 8** : commit `feat(kicker): route match writes and achievement evaluation through the elo facade`.

### Tâche 7 : Rattrapage au démarrage et passage horaire

**Fichiers** :

- Créer : `kicker_match_service/scheduling/KickerAchievementScheduler.java`, `docs/architecture/achievements.md`
- Modifier : `docs/architecture/README.md`, `docs/conventions/project-structure.md`, `docs/tech-debt.md`
- Tester : `kicker_match_service/scheduling/KickerAchievementSchedulerTests.java`, `HubscoreApplicationTests.java`

**Interfaces** :

- Utilise : `KickerAchievementEvaluationService` (tâche 5).
- Fournit : `KickerAchievementScheduler(KickerAchievementEvaluationService)`,
  `public static final String HOURLY_CRON = "0 0 * * * *"`, `catchUpOnStartup()`, `awardLastFinishedSeasonPodium()`.

- [ ] **Étape 1** : `@Component`, `@Profile("!test")` (commentaire : never in tests that start the application),
  `@Slf4j` :
    - `@EventListener(ApplicationReadyEvent.class) catchUpOnStartup()` → `evaluateAllPlayers()`, puis
      `log.info("Achievement catch-up finished")` ; échec → `log.error("Achievement catch-up failed", e)`, jamais
      propagé ;
    - `@Scheduled(cron = HOURLY_CRON) awardLastFinishedSeasonPodium()` → `evaluateLastFinishedSeasonPodium()` ; échec →
      `log.error("Season podium evaluation failed", e)` ; commentaire : hourly whatever the time zone, the season end is
      judged by `KickerSeason`.
- [ ] **Étape 2** : tests `KickerAchievementSchedulerTests` (Mockito) : `should_catch_up_all_players_on_startup`,
  `should_log_and_swallow_failure_when_catch_up_fails`, `should_evaluate_last_finished_season_podium_every_hour`,
  `should_log_and_swallow_failure_when_podium_evaluation_fails`, `should_run_at_the_start_of_every_hour` :
  `CronExpression.parse(HOURLY_CRON).next(2026-03-31T23:30)` = `2026-04-01T00:00`, puis `01:00`.
- [ ] **Étape 3** : `HubscoreApplicationTests.should_not_register_achievement_scheduler_in_test_profile` : aucun bean
  `KickerAchievementScheduler`.
- [ ] **Étape 4** : doc :
    - `docs/architecture/achievements.md` (gabarit de la doc) : fichiers clés ; catalogue et règles (mesure → pas
      datés → niveaux) ; stockage (valeur actuelle et niveaux datés) ; évaluer un joueur ; tableau des déclencheurs
      (déclencheur, joueurs évalués, transaction, échec) ; verrou ; frontière de saison et dette de fuseau ;
      rattrapage ; profil `test`. Ligne au sommaire `docs/architecture/README.md` ;
    - `project-structure.md` : `scheduling/` dans l'arborescence (tâches planifiées et actions au démarrage, qui
      appellent un service comme un controller) ;
    - `tech-debt.md` : retirer « `@EnableScheduling` sans tâche » de la ligne P3 ; ligne P1 du fuseau : ajouter
      `KickerSeason.start` / `end` et le passage horaire (fin de saison jugée dans le fuseau de la JVM, écart accepté
      par le brief des succès).
- [ ] **Étape 5** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `feat(kicker): catch up achievements on startup and award season podium hourly`.

### Tâche 8 : Lecture des succès et endpoint

**Fichiers** :

- Créer : `player_service/exception/PlayerNotFoundException.java`,
  `kicker_match_service/dto/KickerAchievementResponseDTO.java`,
  `kicker_match_service/dto/KickerAchievementLevelResponseDTO.java`,
  `kicker_match_service/service/KickerAchievementService.java`,
  `kicker_match_service/service/impl/KickerAchievementServiceDefault.java`,
  `kicker_match_service/controller/KickerAchievementController.java`, `docs/process/add-an-achievement.md`
- Modifier : `common/config/GlobalExceptionHandler.java`, `docs/architecture/api.md`,
  `docs/architecture/achievements.md`, `docs/architecture/overview.md`, `docs/conventions/api-design.md`,
  `docs/process/README.md`, `docs/tech-debt.md`
- Tester : `kicker_match_service/service/KickerAchievementServiceDefaultTests.java`,
  `kicker_match_service/controller/KickerAchievementControllerTests.java`,
  `KickerMatchServiceDefaultAchievementTests.java`

**Interfaces** :

- Utilise : `KickerPlayerAchievementRepository` (tâche 1), `AchievementCatalog`, `PlayerHistory.empty` (tâche 3),
  `SwitchableTestAchievementRule` (tâche 6).
- Fournit :
    - `record KickerAchievementLevelResponseDTO(int level, int threshold, Instant unlockedAt)` ;
    - `record KickerAchievementResponseDTO(String code, int level, Integer currentValue, List<KickerAchievementLevelResponseDTO> levels)`
      et `static KickerAchievementResponseDTO of(String code, List<Integer> thresholds, Integer currentValue, Map<Integer, Instant> unlockedLevels)` ;
    - `List<KickerAchievementResponseDTO> getPlayerAchievements(UUID playerId)` ; constructeur du `Default` :
      `(PlayerService, KickerPlayerAchievementRepository, AchievementCatalog)` ;
    - `PlayerNotFoundException()`, message `"Player not found"`.

- [ ] **Étape 1** : `KickerAchievementResponseDTO.of` : un niveau par seuil, numéroté depuis 1, `unlockedAt` lu dans la
  map ou `null` ; `level` = plus haut niveau obtenu ou 0.
- [ ] **Étape 2** : `getPlayerAchievements` (`@Transactional(readOnly = true)`) : `PlayerNotFoundException` si
  `playerService.getPlayer` est vide ; sinon une entrée par règle du catalogue, dans l'ordre, depuis l'agrégat du
  joueur ou, sans agrégat, la valeur de `rule.measure(PlayerHistory.empty(playerId))` et aucun niveau.
- [ ] **Étape 3** : `GlobalExceptionHandler` : `PlayerNotFoundException` → `404` ;
  `MethodArgumentTypeMismatchException` → `400`, `"Invalid value for parameter '" + e.getName() + "'"` (commentaire :
  targeted handler until the handler extends `ResponseEntityExceptionHandler`, see tech debt).
- [ ] **Étape 4** : `KickerAchievementController` (`@RequestMapping("/api/v1/kicker/players")`, `@Tag(name =
  "Kicker")`, `@Tag(name = "Achievements")`, sans `@Validated`) : `@GetMapping("/{playerId}/achievements")`
  `ResponseEntity<List<KickerAchievementResponseDTO>> getPlayerAchievements(@PathVariable UUID playerId)`,
  `@Operation(summary = "Get the achievements of a player")`, `@ApiResponse` 200, 400 et 404,
  `@SecurityRequirements()`.
- [ ] **Étape 5** : test `KickerAchievementServiceDefaultTests` (Mockito, catalogue réel de
  `MatchesPlayedAchievementRule` et `EloPeakAchievementRule`) :
    - `should_return_catalogue_in_order_with_levels_and_dates` : agrégat `MATCHES_PLAYED` (37, niveau 1 daté) →
      `level` 1, `currentValue` 37, 9 niveaux dont le 1er daté, les autres `null` ; `ELO_PEAK` ensuite ;
    - `should_return_empty_catalogue_when_player_has_no_achievement` : `level` 0, `currentValue` 0 pour
      `MATCHES_PLAYED` et `null` pour `ELO_PEAK`, aucun `unlockedAt` ;
    - `should_throw_not_found_when_player_is_unknown`.
- [ ] **Étape 6** : test `KickerAchievementControllerTests` (`@WebMvcTest(controllers =
  KickerAchievementController.class, properties = "spring.config.location=classpath:/")`, `@ActiveProfiles("test")`,
  `@Import(SecurityConfig.class)`, filtres actifs, `@MockitoBean` du service, de `UserRepository` et
  d'`IdentityUserSynchronizer`), requêtes sans jeton :
    - `should_return_achievements_without_token` : exemple `WINS` du brief → `200`, `code`, `level` 2,
      `currentValue` 37, `levels[0].threshold` 10, `levels[0].unlockedAt` `"2025-03-04T12:31:00Z"`,
      `levels[2].unlockedAt` `null` ;
    - `should_return_not_found_when_player_is_unknown` → `404`, `message` `"Player not found"` ;
    - `should_return_bad_request_with_generic_message_when_player_id_is_malformed`
      (`/api/v1/kicker/players/not-a-uuid/achievements`) → `400`, `message`
      `"Invalid value for parameter 'playerId'"`, corps sans `not-a-uuid` ni `java.`, service jamais appelé.
- [ ] **Étape 7** : `KickerMatchServiceDefaultAchievementTests` (`@AutoConfigureMockMvc`) :
  `should_evaluate_store_and_return_rule_added_only_in_test` : 2 matchs de A → `GET` sans jeton → `200`, 8 entrées,
  les 7 codes du catalogue puis `TEST_ACHIEVEMENT` niveau 2, valeur 2, deux dates ; ligne `TEST_ACHIEVEMENT` en base,
  sans migration.
- [ ] **Étape 8** : doc :
    - `api.md` : ligne `GET /api/v1/kicker/players/{playerId}/achievements`, public, renvoi vers `achievements.md` ;
      `achievements.md` : section « Lecture » (contrat, joueur sans agrégat) ; `overview.md` : les deux exceptions
      dans le tableau des erreurs ;
    - `docs/process/add-an-achievement.md` (ligne au sommaire `process/README.md`) : une classe
      `<Succès>AchievementRule` `@Component @Order(n)` dans `service/achievement/`, son test avec `TestPlayedMatches`,
      son code dans `AchievementCatalogTests.should_list_catalogue_in_order`, pas de migration, prévenir kicker-app
      (libellé et icône) ; une donnée absente de `PlayerHistory` change la mécanique : à planifier ;
    - `api-design.md` (« Erreurs », État) et `tech-debt.md` (P2 des erreurs de Spring MVC) : handler ciblé du
      paramètre mal typé, écart accepté, à fondre dans la migration ; P1 « Fiche ou duo d'un joueur introuvable » :
      lever `PlayerNotFoundException`, qui existe désormais.
- [ ] **Étape 9** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`.
- [ ] **Étape 10** : commit `feat(kicker): expose player achievements endpoint`.

---

## Révision du 2026-12-11

### Tâche 9 : Top 2 et top 3 de saison

**Fichiers** (chemins de la carte de la révision) :

- Renommer (`git mv`) : `SeasonRunnerUpAchievementRule.java` → `SeasonTopTwoAchievementRule.java`,
  `SeasonThirdAchievementRule.java` → `SeasonTopThreeAchievementRule.java`
- Modifier : `SeasonPodiumAchievementRule.java`, `SeasonChampionAchievementRule.java`,
  `docs/architecture/achievements.md`
- Tester : `SeasonPodiumAchievementRuleTests.java`, `AchievementCatalogTests.java`,
  `KickerAchievementEvaluationServiceDefaultCatchUpTests.java`, `KickerMatchServiceDefaultAchievementTests.java`

**Interfaces** :

- Utilise : `PodiumFinish`, `PlayerHistory`, `AchievementProgress` (tâche 3), `TestKickerMatchRows` (tâche 2).
- Fournit : `protected SeasonPodiumAchievementRule(String code, int maxPlace, List<Integer> thresholds)` ;
  `SeasonTopTwoAchievementRule` et `SeasonTopThreeAchievementRule` (`@Component`, constructeur sans argument).

- [ ] **Étape 1** : `SeasonPodiumAchievementRule` : la constante `THRESHOLDS` disparaît, `thresholds()` renvoie ceux
  du constructeur ; `measure` garde son déroulé (un pas par saison comptée, dans l'ordre des dates, valeur = nombre de
  saisons) mais compte les `PodiumFinish` dont `place() <= maxPlace`. Javadoc : « Finished seasons ended at
  {@code maxPlace} or better in the season ranking. Each one is dated from the end of its season. »
- [ ] **Étape 2** : les trois règles (code, `maxPlace`, seuils, `@Order`, Javadoc) :
    - `SeasonChampionAchievementRule` : `"SEASON_CHAMPION"`, 1, `List.of(1, 2, 3, 5, 8)`, `@Order(50)`, Javadoc
      inchangée ;
    - `SeasonTopTwoAchievementRule` : `"SEASON_TOP_TWO"`, 2, `List.of(1, 3, 5, 8, 12)`, `@Order(60)`, « Finished
      seasons ended in 2nd place or better. » ;
    - `SeasonTopThreeAchievementRule` : `"SEASON_TOP_THREE"`, 3, `List.of(1, 3, 5, 10, 15)`, `@Order(70)`, « Finished
      seasons ended in 3rd place or better. ».
- [ ] **Étape 3** : tests `SeasonPodiumAchievementRuleTests` (champs `topTwo` et `topThree`) : les trois tests du
  champion et `should_return_zero_when_no_podium` restent ; `should_count_each_place_only_for_its_achievement` est
  remplacé par :
    - `should_count_first_place_for_every_season_achievement` : une 1re place → champion, top 2 et top 3 à la valeur
      1, chacun `{1: FIRST_SEASON.end()}` ;
    - `should_count_second_place_for_top_two_and_top_three` : une 2e place → champion 0 sans niveau ; top 2 et top 3
      à 1, `{1: FIRST_SEASON.end()}` ;
    - `should_count_third_place_only_for_top_three` : une 3e place → champion et top 2 à 0 sans niveau ; top 3 à 1 ;
    - `should_count_seasons_at_place_or_better_with_raised_thresholds` : places 1, 2 et 3 sur trois saisons qui se
      suivent → champion 1 ; top 2 valeur 2, `{1: fin de la 1re saison}` seul ; top 3 valeur 3, `{1: fin de la 1re,
      2: fin de la 3e}` ;
    - `should_use_thresholds_of_the_brief` : champion `[1, 2, 3, 5, 8]`, top 2 `[1, 3, 5, 8, 12]`, top 3
      `[1, 3, 5, 10, 15]`.
- [ ] **Étape 4** : `AchievementCatalogTests.should_list_catalogue_in_order` : les deux nouvelles classes dans la
  liste mélangée ; codes attendus `…, "SEASON_CHAMPION", "SEASON_TOP_TWO", "SEASON_TOP_THREE"`.
- [ ] **Étape 5** : tests PostgreSQL de `KickerAchievementEvaluationServiceDefaultCatchUpTests` (joueur D ajouté au
  `setUp`, constante `LAST_MATCH_OF_Q4_2025` = `2025-12-20T12:00`) :
    - `should_award_last_finished_season_podium` : A (champion du T1 2026) → `SEASON_CHAMPION`, `SEASON_TOP_TWO` et
      `SEASON_TOP_THREE` à `{1: Q1_2026.end()}` ; B (2e) → `SEASON_CHAMPION` à 0 sans niveau, `SEASON_TOP_TWO` et
      `SEASON_TOP_THREE` à `{1: Q1_2026.end()}` ; C toujours sans agrégat ; second passage sans changement ;
    - `should_count_tied_places_for_top_two_and_top_three` : 10 matchs par joueur et par saison
      (`insertRankedMatches`), T4 2025 : A 1600, B 1550, C 1550, D 1500 (places 1, 2, 2, 4) ; T1 2026 : A 1600,
      B 1600, C 1550, D 1500 (places 1, 1, 3, 4) ; `evaluateAllPlayers()` → valeurs (champion, top 2, top 3) :
      A (2, 2, 2), B (1, 2, 2), C (0, 1, 2), D (0, 0, 0) ; A, B et C : top 2 et top 3 à
      `{1: new KickerSeason(2025, 4).end()}` (valeur 2 sous le seuil 3) ; D : aucun niveau.
- [ ] **Étape 6** : `KickerMatchServiceDefaultAchievementTests` :
    - `CATALOGUE` : `SEASON_TOP_TWO` et `SEASON_TOP_THREE` à la place des anciens codes (l'endpoint renvoie toujours
      8 entrées avec la règle de test) ;
    - `should_remove_unknown_code_when_elo_is_recalculated` devient
      `should_remove_former_season_codes_when_elo_is_recalculated` : agrégats `SEASON_RUNNER_UP` et `SEASON_THIRD` de
      A insérés en SQL, chacun avec un niveau 1 daté → après `recalculateElo()`, `containsOnlyKeys(CATALOGUE)` et
      aucune ligne de `kicker_player_achievement_levels` pour ces deux agrégats.
- [ ] **Étape 7** : `docs/architecture/achievements.md` :
    - tableau du catalogue : `SEASON_TOP_TWO` (60, « saisons terminées à la 2e place ou mieux », 1, 3, 5, 8, 12) et
      `SEASON_TOP_THREE` (70, « saisons terminées à la 3e place ou mieux », 1, 3, 5, 10, 15) à la place des deux
      anciennes lignes ;
    - « Fin de saison », une puce : une saison fait avancer chaque succès de saison dont elle atteint la place (un
      champion avance les trois, un 2e le top 2 et le top 3, un 3e le top 3) ; des ex æquo partagent la place.
- [ ] **Étape 8** : vérifier :
    - `grep -rn "SEASON_RUNNER_UP\|SEASON_THIRD\|RunnerUp\|SeasonThird" src docs` → seulement le test
      `should_remove_former_season_codes_when_elo_is_recalculated` ;
    - `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 0 échec, 0 erreur, 0 ignoré ;
    - ne pas toucher à la base de `make dev` (point de vigilance 1 de la révision).
- [ ] **Étape 9** : commit `feat(kicker): turn runner-up and third into season top two and top three`.

---

## Révision du 2026-12-13

### Tâche 10 : Part des joueurs par niveau

**Fichiers** (chemins de la carte de la révision) :

- Créer : `service/achievement/AchievementUnlockRatios.java`,
  `repository/projection/AchievementLevelUnlockCountProjection.java`
- Modifier : `repository/KickerEloRepository.java`, `repository/KickerPlayerAchievementRepository.java`,
  `dto/KickerAchievementLevelResponseDTO.java`, `dto/KickerAchievementResponseDTO.java`,
  `service/KickerAchievementService.java`, `service/impl/KickerAchievementServiceDefault.java`,
  `docs/architecture/achievements.md`, `docs/architecture/api.md`
- Tester : `AchievementUnlockRatiosTests.java` (créer), `KickerAchievementServiceDefaultTests.java`,
  `KickerEloRepositoryTests.java`, `KickerPlayerAchievementRepositoryTests.java`,
  `KickerAchievementControllerTests.java`, `KickerMatchServiceDefaultAchievementTests.java`

**Interfaces** :

- Utilise : `KickerPlayerAchievementRepository`, `KickerEloRepository`, `AchievementCatalog`,
  `KickerAchievementResponseDTO.of` (tâches 1, 2, 3, 8), `SwitchableTestAchievementRule` (tâche 6),
  `TestKickerMatchRows` (tâche 2).
- Fournit :
    - `long countPlayersWithMatch()` dans `KickerEloRepository` ;
    - `List<AchievementLevelUnlockCountProjection> countUnlockedPlayersByCodeAndLevel()` dans
      `KickerPlayerAchievementRepository`, projection `String getAchievementCode()`, `Integer getLevel()`,
      `Long getPlayerCount()` ;
    - `record AchievementUnlockRatios(long playerCount, Map<String, Map<Integer, Long>> unlockedPlayerCounts)` et
      `double ratio(String code, int level)` ;
    - `record KickerAchievementLevelResponseDTO(int level, int threshold, Instant unlockedAt, double unlockedRatio)` ;
    - `static KickerAchievementResponseDTO of(String code, List<Integer> thresholds, Integer currentValue, Map<Integer, Instant> unlockedLevels, IntToDoubleFunction unlockedRatio)`
      (fonction du numéro de niveau vers sa part) ;
    - constructeur de `KickerAchievementServiceDefault` :
      `(PlayerService, KickerPlayerAchievementRepository, KickerEloRepository, AchievementCatalog)`.

- [ ] **Étape 1** : requêtes JPQL :
    - `countPlayersWithMatch` : `SELECT COUNT(DISTINCT ke.id.playerId) FROM KickerElo ke`. Commentaire : players with
      at least one match, read from the same rows as the achievement history ;
    - `countUnlockedPlayersByCodeAndLevel` :
      `SELECT a.achievementCode AS achievementCode, KEY(l) AS level, COUNT(a) AS playerCount FROM KickerPlayerAchievements a JOIN a.unlockedLevels l GROUP BY a.achievementCode, KEY(l)`.
      Un agrégat est unique par (joueur, code) et un niveau unique par agrégat : `COUNT(a)` compte des joueurs.
- [ ] **Étape 2** : `AchievementUnlockRatios` : constructeur compact qui copie la map (`Map.copyOf`, et chaque map
  interne) ; `ratio` renvoie le nombre de joueurs du code et du niveau divisé par `playerCount`, en `double` non
  arrondi, et `0` si `playerCount` vaut 0 ou si le code ou le niveau est absent. Javadoc : « Share of players with at
  least one match who unlocked each level of each achievement, between 0 and 1. Zero when nobody unlocked the level or
  when no player has a match. »
- [ ] **Étape 3** : `KickerAchievementResponseDTO.of` : chaque niveau reçoit `unlockedRatio.applyAsDouble(level)` ;
  Javadoc du record de niveau complétée (« … and the share of players with a match who unlocked it »).
- [ ] **Étape 4** : `getPlayerAchievements` : après le contrôle du joueur (un joueur inconnu ne lance aucun comptage),
  construit `AchievementUnlockRatios` à partir de `countPlayersWithMatch()` et de
  `countUnlockedPlayersByCodeAndLevel()` groupé par code puis niveau, puis passe
  `level -> ratios.ratio(rule.code(), level)` à `of`, avec ou sans agrégat du joueur. Javadoc de l'interface : chaque
  niveau porte la part des joueurs avec au moins un match qui l'ont obtenu.
- [ ] **Étape 5** : test `AchievementUnlockRatiosTests` :
    - `should_divide_unlocked_players_by_players_with_match` : 28 joueurs, `WINS` `{1: 17, 2: 12}` → `ratio("WINS", 1)`
      = `17d / 28`, `ratio("WINS", 2)` = `12d / 28` ;
    - `should_return_zero_when_nobody_unlocked_level` : même objet → `ratio("WINS", 3)` et `ratio("ELO_PEAK", 1)` à 0 ;
    - `should_return_zero_when_no_player_has_match` : 0 joueur, map vide → `ratio("WINS", 1)` à 0.
- [ ] **Étape 6** : test `KickerAchievementServiceDefaultTests` (mock de `KickerEloRepository` ; par défaut 4 joueurs
  avec match et une ligne `MATCHES_PLAYED` niveau 1 → 2 joueurs, projection construite par une petite fabrique du
  test) :
    - `should_return_catalogue_in_order_with_levels_and_dates` : `levels().get(0)` vaut
      `new KickerAchievementLevelResponseDTO(1, 10, TENTH_MATCH, 0.5)`, les 8 autres niveaux à `0.0` ;
    - `should_return_empty_catalogue_when_player_has_no_achievement` : en plus, `MATCHES_PLAYED` niveau 1 à `0.5` :
      un joueur sans match voit les mêmes parts ;
    - `should_return_zero_ratios_when_no_player_has_match` : 0 joueur, aucune ligne → toutes les parts à `0.0` ;
    - `should_throw_not_found_when_player_is_unknown` : `verifyNoInteractions(achievementRepository, eloRepository)`.
- [ ] **Étape 7** : tests PostgreSQL des requêtes :
    - `KickerEloRepositoryTests.should_count_players_with_at_least_one_match` : un 5e joueur inséré sans match → `4` ;
    - `KickerPlayerAchievementRepositoryTests.should_count_players_by_code_and_level` : joueur 1 `WINS` `{1, 2}`,
      joueur 2 `WINS` `{1}` et `ELO_PEAK` sans niveau, joueur 3 `MATCHES_PLAYED` `{1}` → lignes (code, niveau, nombre)
      exactement `(WINS, 1, 2)`, `(WINS, 2, 1)`, `(MATCHES_PLAYED, 1, 1)`, dans n'importe quel ordre ; aucune ligne
      `ELO_PEAK`.
- [ ] **Étape 8** : test `KickerAchievementControllerTests.should_return_achievements_without_token` : la réponse
  simulée passe `level -> level == 1 ? 0.5 : 0` → `levels[0].unlockedRatio` `0.5`, `levels[2].unlockedRatio` `0.0`
  (champ présent, jamais `null`).
- [ ] **Étape 9** : test de bout en bout `KickerMatchServiceDefaultAchievementTests`
  `should_return_share_of_players_with_match_for_each_level` : matchs A contre B, A contre B, A contre C (1 contre 1)
  → 3 joueurs avec match, D sans match ; `GET` sans jeton pour D puis pour A → `TEST_ACHIEVEMENT` à
  `[1.0, 2d / 3]` (niveau 1 : A, B, C ; niveau 2 : A, B) et `MATCHES_PLAYED` niveau 1 à `0.0`, identiques pour les
  deux joueurs.
- [ ] **Étape 10** : doc :
    - `achievements.md`, « Lecture » : `unlockedRatio` dans l'exemple JSON et une puce : part des joueurs avec au moins
      un match qui ont obtenu le niveau (deux comptages à chaque lecture, `countPlayersWithMatch` et
      `countUnlockedPlayersByCodeAndLevel`), entre 0 et 1, non arrondie, `0` si personne ne l'a ou si aucun joueur n'a
      de match, la même pour tous les joueurs consultés ; `AchievementUnlockRatios` dans « Fichiers clés » ;
    - `api.md` : ligne de l'endpoint complétée (« … tout le catalogue, part des joueurs par niveau »).
- [ ] **Étape 11** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 0 échec, 0 erreur, aucun test
  PostgreSQL ignoré.
- [ ] **Étape 12** : commit `feat(kicker): add share of players to each achievement level`.
