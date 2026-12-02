# Plan : accélérer le recalcul de l'ELO

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : un sous-agent par tâche (9 tâches, plus 2 corrections après vérification) ; les tâches 1 et 9
  (Docker, jeton éventuel) restent dans la conversation.

**Objectif** : recalculer l'ELO global et saisonnier en mémoire, dans une seule transaction, en quelques secondes,
avec des résultats identiques à l'implémentation actuelle.

**Approche** : on fige d'abord les résultats actuels dans un test PostgreSQL (valeurs de référence) et on mesure la
durée actuelle. La façade `KickerEloRecalculationService` lit les matchs une fois et les passe à chaque
implémentation de `KickerEloService`. Chacune fait sa passe en mémoire avec les formules existantes, efface sa table
en une requête, réinsère par lots JDBC et écrit ses ELO courants par `PlayerService`. Le recalcul complet et la
suppression d'un match passent par la façade ; le recalcul partiel disparaît. La création d'un match ne change pas.

## Contraintes globales

- Résultats identiques : mêmes formules, même ordre (`KickerMatchRepository.getAllByOrderByCreatedAtAsc`), même
  découpage des saisons (fuseau de la JVM, `Timestamp.toLocalDateTime()`), valeur de départ
  `EloCalculatorService.getInitialELo()` (1500).
- Une seule transaction Spring (`org.springframework.transaction.annotation.Transactional`, propagation par défaut)
  pour ELO global, ELO saisonnier et ELO courants. Aucun `REQUIRES_NEW` ne reste dans le recalcul.
- Contrats inchangés : `POST /api/v1/kicker/matches/recalculate-elo` (`ADMIN`, `200`, corps
  `ELO recalculated for all matches`), `DELETE /api/v1/kicker/matches/{id}` (`ADMIN`, `204`, `404`). Aucun controller
  ni `SecurityConfig` modifié.
- Pas de migration. Un index ne s'ajoute (tâche 9) que si la mesure montre un gain sur le recalcul.
- Le domaine `kicker_match_service` n'écrit `player_kicker_informations` que par `PlayerService` dans le nouveau
  code. Dans `PlayerServiceDefault`, les setters `setPlayerCurrentElo` / `setPlayerCurrentSeasonalElo` sont acceptés
  (champs sans règle, `persistence.md`).
- Tests : chaque tâche de logique contient son test (profil). Nommage `should_<comportement>_when_<condition>`,
  AssertJ, fabriques `TestPlayers` et `TestKickerMatches`.
- Preuve : `./mvnw -B test` → `BUILD SUCCESS`, Docker démarré pour que les tests PostgreSQL tournent.

## Décisions du plan

Aucun écart à une convention. Les choix que l'implémenteur ne peut pas deviner :

1. **Façade qui délègue** à `List<KickerEloService>` (convention « Plusieurs implémentations ») : une lecture des
   matchs, une passe en mémoire par variante. Décision de l'utilisateur, reportée dans le brief.
2. **ELO courants par `PlayerService`** (convention « un domaine en appelle un autre par son service »). Décision de
   l'utilisateur, reportée dans le brief. La création d'un match, hors périmètre, garde son accès direct au
   repository : ligne de dette.
3. **Insertion par lots** : `JdbcTemplate.batchUpdate` dans un fragment Spring Data par repository, nommé
   `<Repository>Custom` / `<Repository>CustomImpl`. Validé par l'utilisateur ; la règle est écrite dans
   `persistence.md`.
4. **`calculateDeltas` dans `EloCalculatorService`**, utilisé par le recalcul seulement. La création d'un match n'est
   pas modifiée (hors périmètre, confirmé par l'utilisateur).
5. **`SeasonalKickerEloService` reçoit `EloCalculatorService` par injection** au lieu de `new EloCalculatorDefault()` :
   son constructeur change de toute façon, la convention d'injection s'applique. Même calcul.
6. **`PlayerServiceDefault` passe de `jakarta.transaction.Transactional` à l'annotation de Spring** : les nouvelles
   méthodes en ont besoin sans nom pleinement qualifié ; la méthode existante n'a aucun attribut, son comportement ne
   change pas.
7. **`created_at` des lignes d'ELO posé par la base** (`DEFAULT NOW()`), plus par le code.
8. **Pas de découpage** : environ 350 lignes de code et de doc hors tests, sous le seuil de ~400 (tests exclus,
   décision de l'utilisateur).

## Points de vigilance

1. Suppression : le `DELETE` du match reste en attente dans Hibernate et la relecture des matchs le recalcule (lignes
   réinsérées pour un match supprimé) → `matchRepository.flush()` avant le recalcul (tâche 8 : test unitaire `InOrder`
   et test PostgreSQL « plus aucune ligne pour le match supprimé »).
2. Joueur dont le dernier match est dans une saison passée → son ELO saisonnier courant est celui de cette saison, pas
   1500 (tâche 7 : test unitaire ; tâche 2 : joueur présent dans le jeu de référence).
3. Suppression du dernier match d'un joueur → son ELO courant revient à sa valeur après son match précédent (l'ancien
   recalcul partiel le laissait périmé) (tâche 8 : test PostgreSQL).
4. Joueur avec des matchs mais sans fiche → fiche créée par la première variante qui passe, avec 1500 dans l'autre
   colonne (`player_current_elo` est `NOT NULL`) ; résultat identique quel que soit l'ordre des variantes (tâche 6 :
   tests unitaires ; tâche 2 : joueur présent dans le jeu de référence).
5. Échec en cours de recalcul pendant une suppression → le match n'est pas supprimé : les variantes rejoignent la
   transaction de la façade (tâche 8 : contrôle `grep REQUIRES_NEW`, à confirmer en revue).

Limite connue, non testée : deux matchs avec le même `created_at` gardent un ordre indéfini, comme aujourd'hui.

## Carte des fichiers

Chemins Java relatifs à `src/main/java/com/leogouchon/hubscore/` (tests : même chemin sous `src/test/java/...`).

**Ajoutés**

| Fichier | Tâche | Responsabilité |
| --- | --- | --- |
| `specs/elo-recalculation/measurement-dataset.sql` | 1 | ~900 matchs fictifs pour la mesure (base de dev) |
| `kicker_match_service/service/KickerSeason.java` | 3 | saison d'une date (déplacée de `SeasonalKickerEloService`) |
| `kicker_match_service/repository/KickerEloRow.java`, `KickerEloSeasonalRow.java` | 5 | une ligne d'ELO à insérer |
| `kicker_match_service/repository/KickerEloRepositoryCustom.java` (+ `Impl`) | 5 | insertion par lots dans `kicker_elo` |
| `kicker_match_service/repository/KickerEloSeasonalRepositoryCustom.java` (+ `Impl`) | 5 | insertion par lots dans `kicker_elo_seasonal` |
| `kicker_match_service/service/KickerEloRecalculationService.java` | 8 | façade : contrat du recalcul |
| `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java` | 8 | lecture des matchs, variantes, vue |
| Tests : `kicker_match_service/service/KickerMatchServiceDefaultEloRecalculationTests.java` | 2, 8 | PostgreSQL : référence et suppression |
| Tests : `KickerSeasonTests`, `GlobalKickerEloServiceTests`, `SeasonalKickerEloServiceTests`, `KickerEloRecalculationServiceDefaultTests`, `KickerMatchServiceDefaultTests` (`kicker_match_service/service/`) | 3, 7, 8 | unitaires |
| Tests : `player_service/service/PlayerServiceDefaultTests.java` | 6 | unitaires |

**Modifiés**

| Fichier | Tâche | Changement |
| --- | --- | --- |
| `kicker_match_service/service/EloCalculatorService.java`, `impl/EloCalculatorDefault.java` | 4 | `calculateDeltas` |
| `kicker_match_service/repository/KickerEloRepository.java`, `KickerEloSeasonalRepository.java` | 5, 8 | étendent leur fragment ; perdent `deleteByMatchCreatedAtAfter` |
| `player_service/service/PlayerService.java`, `impl/PlayerServiceDefault.java` | 6 | mise à jour des ELO courants |
| `kicker_match_service/service/KickerEloService.java` | 7, 8 | `recalculateAll(List)` remplace `recalculateAllElo` et `recalculateFromDate` |
| `kicker_match_service/service/impl/GlobalKickerEloService.java`, `SeasonalKickerEloService.java` | 3, 7, 8 | `recalculateAll` ; `KickerSeason` ; injections |
| `kicker_match_service/service/impl/KickerMatchServiceDefault.java` | 8 | recalcul et suppression par la façade |
| `kicker_match_service/repository/KickerMatchRepository.java` | 8 | perd `findAllByCreatedAtAfterOrderByCreatedAtAsc` |
| Tests : `EloCalculatorDefaultTests.java`, `KickerMatchServiceDefaultPublicCreateTests.java` | 4, 8 | deux tests ; constructeur |
| `docs/architecture/elo-and-stats.md`, `docs/conventions/persistence.md`, `docs/conventions/project-structure.md`, `docs/tech-debt.md`, `docs/glossary.md` | 3, 5, 6, 7, 8 | doc à jour |

**Supprimés** : aucun fichier (seulement du code mort, tâche 8).

---

### Tâche 1 : jeu de mesure et mesure « avant »

**Fichiers** :

- Créer : `specs/elo-recalculation/measurement-dataset.sql`

**Interfaces** :

- Fournit : la durée « avant » dans `3-execution.md`, comparée en tâche 9.

- [ ] **Étape 1** : écrire le script. En-tête : « à lancer une fois sur la base de dev locale, jamais en migration ».
      Un seul `INSERT INTO kicker_matches (id, final_score_team_a, final_score_team_b, created_at,
      player_one_team_a_id, player_two_team_a_id, player_one_team_b_id, player_two_team_b_id) SELECT
      gen_random_uuid(), …, m.created_at - k * INTERVAL '240 days', … FROM kicker_matches m CROSS JOIN
      generate_series(1, 2) AS k ORDER BY k, m.created_at LIMIT 900`, puis `SELECT COUNT(*) FROM kicker_matches`.
      Le seed couvre 223 jours : le décalage de 240 jours évite tout chevauchement.
- [ ] **Étape 2** : `make install` si besoin, `make dev`, attendre `GET /api/v1/ping` → `pong` (ports 5432 et 8080 :
      règle du profil). Vérifier le seed (`SELECT COUNT(*) FROM kicker_matches` ≈ 623).
- [ ] **Étape 3** : `docker compose exec -T db psql -U hubscore -d hubscore < specs/elo-recalculation/measurement-dataset.sql`
      → environ 1 523 matchs.
- [ ] **Étape 4** : `docker compose restart backend`, puis `make logs` : la durée est l'écart entre
      `[DEV] Running ELO recalculation at startup` et `[DEV] ELO recalculation finished` (vue comprise). Noter la
      durée et le nombre de matchs dans le journal.
- [ ] **Étape 5** : commit `chore(specs): add dataset script to measure elo recalculation`.

### Tâche 2 : figer les résultats actuels (test PostgreSQL)

À faire **avant** toute modification du code de production.

**Fichiers** :

- Tester : `kicker_match_service/service/KickerMatchServiceDefaultEloRecalculationTests.java`

**Interfaces** :

- Utilise : `KickerMatchService.recalculateElo()` (point d'entrée stable avant et après la réécriture).
- Fournit : le jeu de données et l'instantané (`snapshot()`) réutilisés par le test de suppression (tâche 8).

- [ ] **Étape 1** : classe `@SpringBootTest(properties = "spring.config.location=classpath:/")`,
      `@ActiveProfiles({"test", "postgres"})`, `@Testcontainers(disabledWithoutDocker = true)`, conteneur
      `postgres:17` en `@ServiceConnection` (comme `KickerMatchRepositoryTests`). **Pas** de `@Transactional` sur le
      test : l'implémentation actuelle ouvre des transactions `REQUIRES_NEW` qui ne verraient pas des données non
      commitées. `@BeforeEach` : `TRUNCATE kicker_matches, kicker_elo, kicker_elo_seasonal,
      player_kicker_informations, players CASCADE`, puis insertion du jeu en SQL (`JdbcTemplate`).
- [ ] **Étape 2** : jeu de données, dates fixes en `LocalDateTime` à midi, loin des bornes de trimestre :
    - 6 joueurs ; des matchs 1 contre 1 et 2 contre 2 au T1 2026 (mars) et au T2 2026 (avril) ;
    - joueur D : ne joue qu'au T1 (ELO saisonnier courant d'une saison passée) ;
    - joueur E : fiche à `1234` / `1234`, aucun match (retour à 1500) ;
    - joueur F : des matchs, pas de fiche (fiche créée) ;
    - joueur X : son dernier match est un match du milieu, `M_X`, suivi d'autres matchs, dont au moins un de son
      adversaire de `M_X` (sa suppression change donc des lignes postérieures, utilisé en tâche 8) ;
    - fiches des autres joueurs à des valeurs périmées (`999`).
- [ ] **Étape 3** : méthode privée `snapshot()` : lit en SQL `kicker_elo` (match, joueur, avant, après, variation),
      `kicker_elo_seasonal` (idem + année, trimestre) et `player_kicker_informations` (joueur, ELO courant, ELO
      saisonnier courant) dans un `record` comparable par `equals`. Test
      `should_match_reference_elos_when_recalculating_all_matches` : appelle `recalculateElo()` et compare chaque
      table avec `containsExactlyInAnyOrder(tuple(...))` à des valeurs écrites en dur.
- [ ] **Étape 4** : relever les valeurs de référence en lançant le test sur le code actuel (message d'échec d'AssertJ),
      les reporter en dur, relancer → vert. Les relire : D a un ELO saisonnier courant ≠ 1500, E vaut 1500 / 1500, F a
      une fiche.
- [ ] **Étape 5** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, le nouveau test exécuté (pas
      `Skipped`).
- [ ] **Étape 6** : commit `test(kicker): pin elo recalculation results on postgres`.

### Tâche 3 : extraire la saison dans `KickerSeason`

**Fichiers** :

- Créer : `kicker_match_service/service/KickerSeason.java`
- Modifier : `kicker_match_service/service/impl/SeasonalKickerEloService.java`, `docs/glossary.md`,
  `docs/tech-debt.md`
- Tester : `kicker_match_service/service/KickerSeasonTests.java`

**Interfaces** :

- Fournit : `public record KickerSeason(int year, int quarter)` et `public static KickerSeason of(Timestamp date)`.

- [ ] **Étape 1** : créer `KickerSeason` avec la logique actuelle de `SeasonalKickerEloService.getSeason`, inchangée
      (`date.toLocalDateTime()`, `(month - 1) / 3 + 1`). Commentaire d'une ligne : fuseau de la JVM, voir la dette.
- [ ] **Étape 2** : dans `SeasonalKickerEloService`, supprimer le record `Season` et `getSeason`, utiliser
      `KickerSeason.of(match.getCreatedAt())` et ses accesseurs `year()` / `quarter()`.
- [ ] **Étape 3** : tests `should_return_first_quarter_when_date_is_march_31` (`2026-03-31T23:59` → `(2026, 1)`),
      `should_return_second_quarter_when_date_is_april_1` (`2026-04-01T00:00` → `(2026, 2)`),
      `should_return_fourth_quarter_when_date_is_in_december` (`2026-12-15T12:00` → `(2026, 4)`), dates construites par
      `Timestamp.valueOf(LocalDateTime)`.
- [ ] **Étape 4** : doc : `glossary.md`, entrée **Saison**, ajouter `KickerSeason` aux noms dans le code ;
      `tech-debt.md`, ligne P1 du fuseau des saisons, remplacer `SeasonalKickerEloService.getSeason` par
      `KickerSeason.of`.
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS` (test de référence toujours vert).
- [ ] **Étape 6** : commit `refactor(kicker): extract season computation into KickerSeason`.

### Tâche 4 : variations d'ELO d'un match (`calculateDeltas`)

**Fichiers** :

- Modifier : `kicker_match_service/service/EloCalculatorService.java`,
  `kicker_match_service/service/impl/EloCalculatorDefault.java`
- Tester : `kicker_match_service/service/EloCalculatorDefaultTests.java`

**Interfaces** :

- Fournit : `Map<UUID, Integer> calculateDeltas(KickerMatches match, Map<UUID, Integer> currentElos)` : la variation
  de chaque joueur du match (2 ou 4 entrées), à partir de l'ELO courant de chaque joueur.

- [ ] **Étape 1** : implémenter avec exactement l'enchaînement de `GlobalKickerEloService.calculateElo` :
      `K = calculateK(|scoreA - scoreB|)`, `expectedA = expectedResult(averageElo(1A, 2A), averageElo(1B, 2B))`,
      variation A = `calculateDeltaElo(K, getScore(scoreA, scoreB), expectedA)`, variation B =
      `calculateDeltaElo(K, getScore(scoreB, scoreA), 1 - expectedA)` (calculée à part, pas `-A` : arrondis). Chaque
      joueur reçoit la variation de son équipe. La création d'un match n'est pas modifiée.
- [ ] **Étape 2** : tests `should_return_opposite_deltas_when_1v1_between_equal_elos` (1500 contre 1500, 10-5 → A
      `+13`, B `-13`) et `should_use_team_average_when_2v2` (A1 1600 et A2 1400 contre B1 et B2 à 1500, 10-5 → A1 et
      A2 `+13`, B1 et B2 `-13`).
- [ ] **Étape 3** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 4** : commit `refactor(kicker): add per-match elo deltas to EloCalculatorService`.

### Tâche 5 : insertion des lignes d'ELO par lots

**Fichiers** :

- Créer : `kicker_match_service/repository/KickerEloRow.java`, `KickerEloSeasonalRow.java`,
  `KickerEloRepositoryCustom.java`, `KickerEloRepositoryCustomImpl.java`, `KickerEloSeasonalRepositoryCustom.java`,
  `KickerEloSeasonalRepositoryCustomImpl.java` (même package)
- Modifier : `kicker_match_service/repository/KickerEloRepository.java`, `KickerEloSeasonalRepository.java`,
  `docs/conventions/persistence.md`

**Interfaces** :

- Fournit :
    - `public record KickerEloRow(UUID matchId, UUID playerId, int eloBeforeMatch, int eloAfterMatch)` et
      `public record KickerEloSeasonalRow(UUID matchId, UUID playerId, int eloBeforeMatch, int eloAfterMatch,
      int seasonYear, int seasonQuarter)` ;
    - `void insertAll(List<KickerEloRow> rows)` sur `KickerEloRepository` ;
    - `void insertAll(List<KickerEloSeasonalRow> rows)` sur `KickerEloSeasonalRepository`.

- [ ] **Étape 1** : fragments Spring Data : chaque `...Custom` déclare `insertAll`, chaque `...CustomImpl` reçoit
      `JdbcTemplate` par constructeur et appelle `jdbcTemplate.batchUpdate(sql, rows, 500, setter)`. SQL :
      `INSERT INTO kicker_elo (match_id, player_id, elo_before_match, elo_after_match, elo_change) VALUES (?, ?, ?, ?, ?)`
      et, pour la table saisonnière, les colonnes `season_year, season_quarter` en plus. `elo_change` =
      `eloAfterMatch - eloBeforeMatch` ; `created_at` laissé à la base. Les deux repositories étendent leur fragment.
- [ ] **Étape 2** : doc : `persistence.md`, section **Requêtes** :
    - une écriture en masse passe par `JdbcTemplate.batchUpdate` dans un fragment de repository, pas par un `save`
      par ligne ;
    - règle de nommage : un seul fragment `<Repository>Custom` par repository, implémenté par
      `<Repository>CustomImpl` dans le même package. Le suffixe `Impl` est imposé par Spring Data : mal nommée, la
      classe n'est pas trouvée et l'application ne démarre pas (« No property insertAll found »).
- [ ] **Étape 3** : vérifier : `./mvnw -B test` → `BUILD SUCCESS` (le contexte démarre avec les fragments ; le SQL
      est prouvé sur PostgreSQL par le test de référence en tâche 8).
- [ ] **Étape 4** : commit `perf(kicker): add batch insert of elo rows`.

### Tâche 6 : ELO courants par `PlayerService`

**Fichiers** :

- Modifier : `player_service/service/PlayerService.java`, `player_service/service/impl/PlayerServiceDefault.java`,
  `docs/conventions/persistence.md`
- Tester : `player_service/service/PlayerServiceDefaultTests.java`

**Interfaces** :

- Fournit, sur `PlayerService` :
    - `void updateKickerCurrentElos(Map<UUID, Integer> currentElos, int defaultElo)` ;
    - `void updateKickerCurrentSeasonalElos(Map<UUID, Integer> currentSeasonalElos, int defaultElo)`.

- [ ] **Étape 1** : implémenter, `@Transactional` de Spring. Chaque méthode ne touche que sa colonne : chaque fiche
      existante (`PlayerKickerInformationsRepository.findAll()`) prend la valeur de la map, ou `defaultElo` si son
      joueur n'y est pas ; pour chaque joueur de la map sans fiche, `new PlayerKickerInformations(
      playerRepository.getReferenceById(id))` avec les deux colonnes à `defaultElo`, puis sa colonne à la valeur de la
      map ; `saveAll` des nouvelles fiches. `PlayerServiceDefault` reçoit `PlayerKickerInformationsRepository` par son
      constructeur et importe `org.springframework.transaction.annotation.Transactional` à la place de
      `jakarta.transaction.Transactional`.
- [ ] **Étape 2** : tests (repositories simulés par Mockito) :
    - `should_set_current_elos_and_reset_absent_players_when_updating_kicker_current_elos` : fiches A `999` / `999` et
      E `1234` / `1234`, map `{A: 1513}`, défaut `1500` → A `1513` / `999`, E `1500` / `1234` ;
    - `should_set_current_seasonal_elos_and_reset_absent_players_when_updating_kicker_current_seasonal_elos` : mêmes
      fiches, map `{A: 1487}` → A `999` / `1487`, E `1234` / `1500` ;
    - `should_create_kicker_informations_with_default_seasonal_elo_when_player_has_none` : aucune fiche, map
      `{F: 1487}` → `saveAll` reçoit F `1487` / `1500` ;
    - `should_create_kicker_informations_with_default_elo_when_player_has_none_for_seasonal_update` : aucune fiche,
      map `{F: 1513}` → `saveAll` reçoit F `1500` / `1513`.
- [ ] **Étape 3** : doc : `persistence.md`, section **Transactions**, retirer `PlayerServiceDefault` de l'**État**
      (`jakarta.transaction.Transactional`).
- [ ] **Étape 4** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 5** : commit `refactor(player): update kicker current elos through PlayerService`.

### Tâche 7 : recalcul en mémoire de chaque variante

**Fichiers** :

- Modifier : `kicker_match_service/service/KickerEloService.java`,
  `kicker_match_service/service/impl/GlobalKickerEloService.java`,
  `kicker_match_service/service/impl/SeasonalKickerEloService.java`, `docs/tech-debt.md`
- Tester : `kicker_match_service/service/GlobalKickerEloServiceTests.java`,
  `kicker_match_service/service/SeasonalKickerEloServiceTests.java`

**Interfaces** :

- Utilise : `KickerSeason.of` (tâche 3), `calculateDeltas` et `getInitialELo` (tâche 4), `insertAll` (tâche 5),
  `updateKickerCurrentElos` et `updateKickerCurrentSeasonalElos` (tâche 6).
- Fournit : `void recalculateAll(List<KickerMatches> matches)` sur `KickerEloService` (matchs déjà triés par date).
  Les anciennes méthodes `recalculate*` restent jusqu'à la tâche 8.

- [ ] **Étape 1** : `GlobalKickerEloService.recalculateAll` : pour chaque match, ELO courant de ses joueurs
      (`Map<UUID, Integer>`, défaut 1500) lu **avant** toute mise à jour, `calculateDeltas`, une `KickerEloRow` par
      joueur, mise à jour de la map ; puis `kickerEloRepository.deleteAllInBatch()`, `insertAll(rows)`,
      `playerService.updateKickerCurrentElos(map, getInitialELo())`. Le constructeur reçoit `PlayerService`.
- [ ] **Étape 2** : `SeasonalKickerEloService.recalculateAll` : idem avec l'ELO courant par saison
      (`Map<KickerSeason, Map<UUID, Integer>>`, défaut 1500 dans chaque nouvelle saison), une `KickerEloSeasonalRow`
      par joueur, et le dernier ELO saisonnier de chaque joueur toutes saisons confondues (`Map<UUID, Integer>`) passé à
      `updateKickerCurrentSeasonalElos`. Le constructeur reçoit `PlayerService` et `EloCalculatorService` (fin du
      `new EloCalculatorDefault()`).
- [ ] **Étape 3** : tests (repositories et `PlayerService` simulés par Mockito, `EloCalculatorDefault` réel, lignes
      capturées par `ArgumentCaptor`) :
    - global, `should_start_at_initial_elo_when_player_has_no_history` : A contre B, 10-5, le 2026-03-10 → avant
      `1500`, après A `1513`, B `1487` ;
    - global, `should_continue_global_elo_when_season_changes` : le même match le 2026-03-10 puis le 2026-04-10 →
      second match : avant A `1513`, B `1487` ; `updateKickerCurrentElos` reçoit l'ELO après ce second match ;
    - global, `should_clear_rows_and_reset_current_elos_when_there_is_no_match` : liste vide → `deleteAllInBatch`,
      `updateKickerCurrentElos(Map.of(), 1500)` ;
    - global, `should_delete_old_rows_before_inserting_new_ones` : `InOrder` `deleteAllInBatch` → `insertAll` ;
    - saisonnier, `should_restart_seasonal_elo_when_season_changes` : mêmes deux matchs → second match : avant `1500`
      pour les deux, saison `(2026, 2)` ; premier : saison `(2026, 1)` ;
    - saisonnier, `should_keep_last_seasonal_elo_when_last_match_is_in_a_past_season` : A contre B (10-5) le
      2026-03-10, A contre C le 2026-04-10 → `updateKickerCurrentSeasonalElos` reçoit B `1487` ;
    - saisonnier, `should_clear_rows_and_reset_current_seasonal_elos_when_there_is_no_match` : liste vide →
      `deleteAllInBatch`, `updateKickerCurrentSeasonalElos(Map.of(), 1500)`.
- [ ] **Étape 4** : doc : `tech-debt.md`, ligne « Bean instancié avec `new` » : retirer `SeasonalKickerEloService`
      (`EloMatrixServiceDefault` reste).
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `perf(kicker): recalculate each elo variant in memory`.

### Tâche 8 : façade, branchement du recalcul et de la suppression

**Fichiers** :

- Créer : `kicker_match_service/service/KickerEloRecalculationService.java`,
  `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java`
- Modifier : `kicker_match_service/service/impl/KickerMatchServiceDefault.java`,
  `kicker_match_service/service/KickerEloService.java`, `GlobalKickerEloService.java`,
  `SeasonalKickerEloService.java`, `kicker_match_service/repository/KickerEloRepository.java`,
  `KickerEloSeasonalRepository.java`, `KickerMatchRepository.java`, `docs/architecture/elo-and-stats.md`,
  `docs/conventions/persistence.md`, `docs/conventions/project-structure.md`, `docs/tech-debt.md`
- Tester : `KickerMatchServiceDefaultEloRecalculationTests.java`, `KickerEloRecalculationServiceDefaultTests.java`,
  `KickerMatchServiceDefaultTests.java` (créé), `KickerMatchServiceDefaultPublicCreateTests.java`

**Interfaces** :

- Utilise : `KickerEloService.recalculateAll` (tâche 7), jeu et `snapshot()` du test de référence (tâche 2).
- Fournit : `void recalculateElo()` sur `KickerEloRecalculationService`.

- [ ] **Étape 1** : test PostgreSQL `should_recalculate_following_matches_when_deleting_a_match` : `recalculateElo()`,
      puis `deleteMatch(M_X)` → aucune ligne pour `M_X` dans les deux tables ; au moins une ligne d'un match postérieur
      différente de la référence ; ELO courant de X = son ELO après son match précédent ; l'instantané est égal à celui
      obtenu en relançant `recalculateElo()` juste après. Il échoue sur le recalcul partiel actuel.
- [ ] **Étape 2** : façade `KickerEloRecalculationServiceDefault`, `@Transactional` : injecte `KickerMatchRepository`,
      `List<KickerEloService>` et `PlayerMatchFactsViewService` ; lit les matchs une fois
      (`getAllByOrderByCreatedAtAsc`), appelle `recalculateAll(matches)` sur chaque variante, puis
      `refreshAfterCommit()`. Test `should_read_matches_once_and_recalculate_each_variant_then_refresh` : deux
      variantes simulées reçoivent la même liste, `getAllByOrderByCreatedAtAsc` appelé une fois, `refreshAfterCommit`
      une fois, après les variantes.
- [ ] **Étape 3** : `KickerMatchServiceDefault` : injecter la façade par le constructeur. `recalculateElo()` appelle
      seulement la façade. `deleteMatch(UUID)` : `findById` (sinon `EntityNotFoundException`, inchangé),
      `matchRepository.delete(match)`, `matchRepository.flush()`, façade. `createMatch` ne change pas.
- [ ] **Étape 4** : supprimer le code mort : `recalculateAllElo` et `recalculateFromDate` (interface et deux
      implémentations), `KickerMatchRepository` dans le constructeur des deux variantes, `deleteByMatchCreatedAtAfter`
      (deux repositories), `findAllByCreatedAtAfterOrderByCreatedAtAsc`.
- [ ] **Étape 5** : tests unitaires `KickerMatchServiceDefaultTests` :
      `should_flush_deletion_before_recalculating_elo_when_match_exists` (`InOrder` `delete` → `flush` →
      `recalculateElo`) et `should_throw_not_found_and_not_recalculate_when_match_is_missing`
      (`EntityNotFoundException`, façade jamais appelée). Ajouter la façade simulée au constructeur dans
      `KickerMatchServiceDefaultPublicCreateTests`.
- [ ] **Étape 6** : doc :
    - `elo-and-stats.md` : fichiers clés (façade) ; « Suppression » et « Recalcul complet » : une lecture des matchs,
      une passe en mémoire par variante, une transaction, la vue rafraîchie après le commit, la suppression relance le
      recalcul complet ;
    - `persistence.md` et `project-structure.md` : sections **État** à jour (la façade existe et délègue à
      `List<KickerEloService>` pour le recalcul et la suppression ; `createMatch` appelle encore les deux qualifiers ;
      plus de `REQUIRES_NEW`) ;
    - `tech-debt.md` : retirer la ligne P1 « Recalcul complet de l'ELO non atomique » ; ajouter en P1 « Match créé
      pendant un recalcul : peut partir d'un ELO périmé (fenêtre de quelques secondes) » ; en P2 « La création d'un
      match écrit `player_kicker_informations` par le repository de `player_service` » ; en P3 « Pas d'index sur
      `player_id` dans `kicker_elo` et `kicker_elo_seasonal` (création d'un match, liste des matchs) » ; lignes
      « façade » et « code dupliqué » : la création peut passer par la façade et `EloCalculatorService.calculateDeltas`.
- [ ] **Étape 7** : vérifier :
    - `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, le test de référence de la tâche 2 inchangé et vert ;
    - `grep -rn "REQUIRES_NEW\|recalculateFromDate\|recalculateAllElo" src/main docs` → plus rien sur l'ELO.
- [ ] **Étape 8** : commit `perf(kicker): recalculate elo in one transaction for recalculation and deletion`.

### Tâche 9 : mesure « après » et décision sur l'index

**Fichiers** : aucun, sauf migration si l'étape 3 la justifie.

- [ ] **Étape 1** : `make build` puis `make dev` (`make dev` seul ne reconstruit pas l'image ; pas de `make rebuild`,
      dont le `down -v` efface la base et le jeu de mesure), la base garde les ~1 523 matchs de la tâche 1 ;
      `docker compose restart backend`, durée lue dans `make logs` comme en tâche 1 → **moins de 3 s**. Noter avant et
      après dans le journal.
- [ ] **Étape 2** : suppression : si l'utilisateur fournit un jeton `ADMIN`,
      `curl -s -o /dev/null -w "%{http_code} %{time_total}" -X DELETE -H "Authorization: …" http://localhost:8080/api/v1/kicker/matches/<id>`
      → `204` en moins de 3 s ; sinon, à mettre dans la checklist de l'utilisateur.
- [ ] **Étape 3** : sous 3 s, pas d'index (le recalcul ne lit plus l'ELO par joueur) : le noter dans le journal. Au-
      dessus, chercher l'étape lente (logs SQL) avant toute migration ; une migration
      `V21__add_player_index_on_kicker_elo.sql` n'est ajoutée que si une mesure montre le gain, et la ligne P3 de la
      dette est alors retirée.
- [ ] **Étape 4** : commit seulement si l'étape 3 a créé une migration :
      `perf(kicker): add player index on elo tables`.

## Corrections après vérification

Constats de la revue de la phase Vérifier ([4-verification.md](4-verification.md)), à corriger avant la PR. Les
contraintes globales restent valables.

### Tâche 10 : verrou sur `kicker_matches` pendant le recalcul

**Problème** : la façade lit les matchs, calcule en mémoire, puis chaque variante efface toute sa table
(`deleteAllInBatch`). Un match validé par un autre utilisateur entre la lecture et l'effacement perd ses lignes d'ELO
jusqu'au recalcul suivant. Décision de l'utilisateur : verrouiller `kicker_matches` (voir les **Décisions** du brief).

**Fichiers** :

- Modifier : `kicker_match_service/repository/KickerMatchRepository.java`,
  `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java`,
  `kicker_match_service/service/impl/KickerMatchServiceDefault.java`, `docs/architecture/elo-and-stats.md`,
  `docs/architecture/persistence.md`, `docs/tech-debt.md`
- Tester : `KickerMatchServiceDefaultEloRecalculationTests.java` (PostgreSQL),
  `KickerEloRecalculationServiceDefaultTests.java`, `KickerMatchServiceDefaultTests.java`

**Interfaces** :

- Fournit : `void lockForEloRecalculation()` sur `KickerMatchRepository` :
  `@Modifying @Query(value = "LOCK TABLE kicker_matches IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)`.
  Ce mode bloque les `INSERT`, `UPDATE` et `DELETE` des autres transactions sur `kicker_matches` jusqu'au commit, et
  un second recalcul (il entre en conflit avec lui-même) ; il ne bloque pas les lectures. PostgreSQL refuse un
  `LOCK TABLE` hors transaction : la méthode n'est appelée que sous `@Transactional`.

- [ ] **Étape 1** : test PostgreSQL `should_lock_matches_table_until_commit_when_recalculating_elo` : dans un
      `TransactionTemplate`, appeler `recalculateElo()`, puis lire par `JdbcTemplate` (même connexion que la
      transaction) `SELECT mode FROM pg_locks WHERE relation = 'kicker_matches'::regclass AND pid =
      pg_backend_pid()` → contient `ShareRowExclusiveLock`. Le lancer avant le correctif : il échoue.
- [ ] **Étape 2** : `KickerEloRecalculationServiceDefault.recalculateElo` appelle
      `matchRepository.lockForEloRecalculation()` avant `getAllByOrderByCreatedAtAsc`. Test unitaire : compléter
      `should_read_matches_once_and_recalculate_each_variant_then_refresh` avec un `InOrder` verrou → lecture.
- [ ] **Étape 3** : `KickerMatchServiceDefault.deleteMatch` prend le verrou **avant** `delete` (après `findById`),
      avec un commentaire d'une ligne : pris après le `DELETE`, deux suppressions simultanées s'attendraient l'une
      l'autre (interblocage). La façade le reprend ensuite dans la même transaction, sans effet. Test unitaire :
      `should_flush_deletion_before_recalculating_elo_when_match_exists` vérifie `lockForEloRecalculation` →
      `delete` → `flush` → `recalculateElo` ; `should_throw_not_found_and_not_recalculate_when_match_is_missing`
      vérifie aussi que le verrou n'est pas pris.
- [ ] **Étape 4** : doc :
    - `elo-and-stats.md`, « Recalcul complet » : le recalcul verrouille `kicker_matches` jusqu'au commit ; une
      création ou une suppression concurrente attend la fin du recalcul, les lectures continuent ;
    - `architecture/persistence.md`, mécanisme 2 : ajouter le verrou de table (`lockForEloRecalculation`, SQL natif
      `LOCK TABLE`) à côté du verrou pessimiste des codes d'accès ;
    - `tech-debt.md` : retirer la ligne P1 « Match créé pendant un recalcul ».
- [ ] **Étape 5** : vérifier : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, tests PostgreSQL exécutés ; puis
      `docker compose build backend` et `docker compose up -d db backend` (`COMPOSE_PROJECT_NAME=hubscore-dev`), durée
      du recalcul au démarrage dans les logs `[DEV]` → toujours sous 3 s. Aucun test H2 n'exécute la vraie façade ni
      `deleteMatch` (`KickerMatchControllerTests` simule le service) : le SQL propre à PostgreSQL n'y casse rien.
- [ ] **Étape 6** : commit `fix(kicker): lock matches table during elo recalculation`.

### Tâche 11 : `refresh()` de la vue privé

**Problème** : `PlayerMatchFactsViewService.refresh()` n'a plus d'appelant externe ; le laisser dans l'interface
invite à rafraîchir la vue en pleine transaction, ce que la feature a supprimé.

**Fichiers** :

- Modifier : `kicker_match_service/service/PlayerMatchFactsViewService.java`,
  `kicker_match_service/service/impl/PlayerMatchFactsViewServiceDefault.java`
- Tester : `KickerEloRecalculationServiceDefaultTests.java`

- [ ] **Étape 1** : retirer `refresh()` de l'interface ; dans l'implémentation, la méthode devient `private` (sans
      `@Override`), appelée seulement par `refreshAfterCommit`.
- [ ] **Étape 2** : retirer `verify(playerMatchFactsViewService, never()).refresh()` de
      `KickerEloRecalculationServiceDefaultTests` (la méthode n'existe plus dans l'interface simulée).
- [ ] **Étape 3** : vérifier : `grep -rn "refresh()" src docs` → seulement l'implémentation ; `./mvnw -B test` →
      `BUILD SUCCESS`.
- [ ] **Étape 4** : commit `refactor(kicker): make materialized view refresh private`.
