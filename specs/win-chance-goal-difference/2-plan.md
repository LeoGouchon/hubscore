# Plan : chance de victoire par l'écart de buts

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md)
- **Exécution** : dans la conversation (7 tâches)

**Objectif** : remplacer la chance de victoire calculée à la lecture d'après l'ELO par une chance « écart de buts »,
calculée à chaque écriture de match et au démarrage, stockée dans une table dédiée, et lue telle quelle par
l'historique.

**Approche** : un calculateur pur (`WinChanceCalculatorService`, sur le modèle d'`EloCalculatorService`) prend un
historique, deux équipes et une date. Un service de stockage (`KickerWinChanceService`) l'applique à un match créé ou
à tous les matchs ; la façade `KickerEloRecalculationService` l'appelle à la création, à la suppression, au recalcul
et, par un nouvel écouteur de démarrage, au lancement. La lecture remplace l'ancien calcul par un
`findAllById` groupé, comme pour l'ELO.

## Contraintes globales

- Contrat d'API inchangé : `winChanceTeamA` / `winChanceTeamB` (`Double`), même nom, mêmes endpoints, `B = 1 - A`,
  `null` / `null` si la ligne manque. Aucune route, aucun paramètre, aucun droit nouveau ; rien dans `SecurityConfig`.
- Chance publiée dans [0,01 ; 0,99], jamais `NaN`, bornée **une fois** avant l'écriture ; le calculateur rend la
  probabilité brute.
- Seulement les matchs **strictement antérieurs** (`playedAt < at`) ; écart de buts plafonné à ±20, soustraction en
  `long` ; aucun avantage à l'équipe A ; aucune remise à zéro par saison ; aucun seuil de 10 matchs.
- L'ELO (formules, `EloCalculatorService`, matrice, classements) ne change pas ; le test de référence de l'ELO
  (`KickerMatchServiceDefaultEloRecalculationTests`) reste inchangé et vert.
- Aucune nouvelle dépendance Maven ; aucune donnée de production dans le dépôt (le dossier `analysis/data/` est ignoré).
- Profil, règle de test : chaque tâche de logique ou de requête contient son test ; tests nommés
  `should_<comportement>_when_<condition>`, AssertJ, dans **le même package que la classe testée**
  (`docs/conventions/testing.md`), donc `service/impl/` pour les nouveaux tests de `service/impl/`.
- Preuve de chaque tâche Java : `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur, **Docker démarré** (les tests
  PostgreSQL doivent apparaître exécutés, pas `Skipped`).
- Code, logs et commentaires en anglais ; doc et `specs/` en français.

## Décisions du plan

- Clé primaire de `kicker_match_win_chances` = `match_id` (aussi clé étrangère), sans identifiant généré ; **écart
  accepté** à la convention « Identifiant UUID généré » : la clé garantit une ligne par match, comme celle de
  `kicker_elo`. L'exception est écrite dans `docs/conventions/persistence.md` (tâche 2).
- Une seule PR malgré environ 575 lignes de diff hors tests (dont 120 supprimées) ; validé : un seul comportement, une
  PR « stockage seul » livrerait des écritures que personne ne lit.
- Calcul **direct** : pour chaque match, somme pondérée de tout l'historique antérieur, plutôt qu'une mise à jour
  incrémentale. Un seul chemin de code pour la création, le recalcul et le futur endpoint ; « création = recalcul »
  par construction. Coût en O(n²) sur le recalcul (environ 1 500 × 750 lignes), marqué par un commentaire
  `shortcut:` ; la limite de 3 s est mesurée pendant Vérifier.
- Calculateur séparé du stockage : le test du service simule le calculateur pour prouver les bornes (0,999 → 0,99).
- L'historique est lu par une projection JPQL (date, scores, identifiants des joueurs), triée par `created_at` puis
  `id` (ordre de sommation stable). À la création, la date du match est celle **relue dans cette projection**, pas
  celle de l'entité en mémoire : création et recalcul partent de la même valeur.
- Écriture par lots JDBC (`insertAll`, lots de 500), aussi pour la ligne unique de la création ; le recalcul efface
  toute la table (`deleteAllInBatch`) puis réinsère, dans la transaction de l'appelant.
- Démarrage : nouvel écouteur `KickerWinChanceScheduler` (`ApplicationReadyEvent`, `@Profile("!test")`, comme
  `KickerAchievementScheduler`) qui appelle `KickerEloRecalculationService.recalculateWinChances()` : verrou des
  écritures de match, chances seules, échec journalisé.
- Loi normale : méthode de Marsaglia (série de Taylor, erreur absolue de l'ordre de 1e-15) ; système linéaire :
  Cholesky.
- Paramètres : grille étendue par `analysis/tune.py`, valeur de production = meilleur log-loss sur tout l'historique
  (le protocole « saisons passées » appliqué à la saison suivante).
- Rejeu de Vérifier : les matchs de production (sans noms) sont chargés dans la base locale de `make dev`, qui
  calcule les chances au démarrage ; la base locale est ensuite reconstruite (`make rebuild`).
- Le ticket « chance d'un match pas encore joué » (hors périmètre du brief) se crée à la PR, pas dans une tâche.
- `KickerMatchControllerTests` passe aux filtres de sécurité actifs (profil `test`, `SecurityConfig`), comme
  `KickerAchievementControllerTests` : c'est ce qui prouve le `200` sans jeton.

## Points de vigilance

1. Match créé pas encore écrit en base quand sa ligne de chance est insérée (clé étrangère) → la lecture JPQL de
   l'historique déclenche l'écriture en attente ; création réelle par `createMatch` dans le test PostgreSQL
   (tâche 5).
2. Date relue différente de la date en mémoire (fuseau de la JVM, heure d'été) → la date vient de la projection ;
   « création = recalcul » à 1e-9 sur PostgreSQL (tâche 5).
3. Base sans aucun match (premier démarrage, base de dev vide) → le recalcul n'écrit rien et ne lève rien (tâche 4).
4. Filtres de sécurité activés sur `KickerMatchControllerTests` → les deux tests existants (création publique,
   code invalide en `401`) restent verts (tâche 6).
5. Suppression d'un match → sa ligne part en cascade avant le recalcul ; les chances des matchs suivants changent,
   même sans joueur commun (tâches 2 et 5).

## Carte des fichiers

Préfixes : `main/` = `src/main/java/com/leogouchon/hubscore/kicker_match_service/`, `test/` =
`src/test/java/com/leogouchon/hubscore/`, `analysis/` = `specs/win-chance-goal-difference/analysis/`.

| Fichier | Action | Responsabilité |
| --- | --- | --- |
| `analysis/tune.py` | créer | grille étendue, choix des paramètres ; fonction `margin_strict` partagée |
| `analysis/reference.py` | créer | probabilités brutes du scénario figé (référence du test Java) |
| `analysis/load_local.py`, `analysis/check.py` | créer | rejeu de Vérifier sur la base locale |
| `analysis/fetch.mjs` | modifier | URL de base et fichier de sortie en arguments |
| `analysis/README.md` | modifier | paramètres retenus, nouveaux scripts |
| `src/main/resources/db/migration/V22__create_kicker_match_win_chances.sql` | créer | table, contrainte, cascade |
| `main/entity/KickerMatchWinChances.java` | créer | entité lue par la liste et le détail |
| `main/repository/KickerMatchWinChanceRepository.java` (+ `Custom`, `CustomImpl`) | créer | lecture, effacement, insertion par lots |
| `main/repository/projection/WinChanceMatchProjection.java` | créer | ligne d'historique (date, scores, joueurs) |
| `main/repository/KickerMatchRepository.java` | modifier | requête `findAllForWinChance` |
| `main/service/WinChanceMatch.java` | créer | match vu par le calcul (équipes, date, scores) |
| `main/service/WinChanceCalculatorService.java` + `impl/WinChanceCalculatorServiceDefault.java` | créer | calcul pur et constantes |
| `main/service/KickerWinChanceService.java` + `impl/KickerWinChanceServiceDefault.java` | créer | calcul d'un match créé, recalcul complet, borne, écriture |
| `main/service/KickerEloRecalculationService.java` + `impl/…Default.java` | modifier | appel à la création, au recalcul ; `recalculateWinChances()` |
| `main/scheduling/KickerWinChanceScheduler.java` | créer | recalcul des chances au démarrage |
| `main/service/impl/KickerMatchServiceDefault.java` | modifier | lecture de la chance stockée, ancien calcul supprimé |
| `test/testutil/TestWinChanceScenario.java` | créer | scénario figé, valeurs de référence, fabrique de projections |
| `test/kicker_match_service/repository/KickerMatchWinChanceRepositoryTests.java` | créer | migration, insertion, contrainte, cascade (PostgreSQL) |
| `test/kicker_match_service/repository/KickerMatchRepositoryTests.java` | modifier | requête `findAllForWinChance` |
| `test/kicker_match_service/service/impl/WinChanceCalculatorServiceDefaultTests.java` | créer | propriétés et valeurs de référence |
| `test/kicker_match_service/service/impl/KickerWinChanceServiceDefaultTests.java` | créer | service (Mockito) |
| `test/kicker_match_service/service/impl/KickerMatchServiceDefaultWinChanceTests.java` | créer | parcours complet sur PostgreSQL |
| `test/kicker_match_service/scheduling/KickerWinChanceSchedulerTests.java` | créer | démarrage, échec journalisé |
| `test/kicker_match_service/service/KickerEloRecalculationServiceDefaultTests.java` | modifier | appels de la façade |
| `test/kicker_match_service/service/KickerMatchServiceDefaultTests.java`, `…PublicCreateTests.java` | modifier | nouveau constructeur, lecture stockée |
| `test/kicker_match_service/controller/KickerMatchControllerTests.java` | modifier | filtres actifs, liste et détail sans jeton |
| `docs/architecture/elo-and-stats.md`, `persistence.md`, `api.md` | modifier | calcul, stockage, recalcul |
| `docs/conventions/persistence.md`, `docs/conventions/testing.md` | modifier | données dérivées et exception de clé ; état des tests de controller |
| `docs/tech-debt.md`, `docs/decisions/0009-chance-de-victoire-ecart-de-buts.md` | modifier | ordre des matchs de même instant ; ADR accepté |

---

### Tâche 1 : paramètres et valeurs de référence (scripts d'analyse)

**Fichiers** :

- Créer : `analysis/tune.py`, `analysis/reference.py`
- Modifier : `analysis/README.md`

**Interfaces** :

- Fournit : `tune.margin_strict(day, X, d, hl, tau, sig) -> np.ndarray` (probabilités brutes, matchs strictement
  antérieurs, écart plafonné à ±20) ; constantes `tune.HALF_LIFE_DAYS`, `tune.STRENGTH_PRIOR_SD`,
  `tune.GOAL_DIFFERENCE_NOISE_SD` (valeurs retenues) ; sortie de `reference.py` = une ligne `S<n> <p à 10 décimales>`
  par match du scénario.

- [ ] **Étape 1** : `tune.py`. `margin_strict` reprend `run(strict=True)` de `qa/edge.py` (incrémental, matchs du
  même instant ajoutés seulement quand la date change), avec `d` plafonné par `np.clip(d, -20, 20)`. Tout le reste
  sous `if __name__ == '__main__':` (pour que `reference.py` l'importe sans données) : données par
  `from variants import *` (comme `methods.py`), grille demi-vie {60, 90, 120, 180, 240, 480, 5000} × écart-type a
  priori {5, 7, 10, 14, 20} × bruit {2.5, 3, 3.5, 4, 4.5, 5, 6} ; protocole `walkp` de `methods.py` (choix sur les
  saisons passées, score sur les 5 dernières) ; valeur de production = combinaison de plus petit log-loss moyen sur
  tous les matchs. Si elle tombe au bord de la grille (hors 5000, « sans oubli »), étendre cet axe et relancer.
- [ ] **Étape 2** : lancer `node fetch.mjs` puis `python tune.py` depuis `analysis/`. Attendu : Brier du protocole
  sur les 5 dernières saisons ≤ 0,180. **Sinon, s'arrêter et demander à l'utilisateur** (critère du brief menacé).
  Écrire les trois valeurs dans les constantes de `tune.py`.
- [ ] **Étape 3** : `reference.py` : scénario figé ci-dessous, dates lues comme des instants UTC
  (`datetime.fromisoformat(s).replace(tzinfo=timezone.utc)`), équipes en vecteurs ±1/taille, appel de
  `margin_strict` avec les constantes de `tune.py`. Lancer `python reference.py` : S1 et S2 valent exactement 0,5.

  | Match | Date | Équipe A | Équipe B | Score |
  | --- | --- | --- | --- | --- |
  | S1 | 2026-04-01T12:00 | A | B | 10 – 4 |
  | S2 | 2026-04-01T12:00 | C | D | 10 – 8 |
  | S3 | 2026-04-03T18:00 | A, C | B, D | 10 – 6 |
  | S4 | 2026-04-08T12:30 | A | C | 7 – 10 |
  | S5 | 2026-04-15T12:00 | B, C | A, D | 10 – −3 |
  | S6 | 2026-04-22T09:15 | E | A | 10 – 9 |
  | S7 | 2026-05-06T12:00 | A, B | C, E | 10 – 5 |
  | S8 | 2026-05-06T12:00 | D | B | 10 – 7 |
  | S9 | 2026-10-15T12:00 | A | B | 10 – 2 |
  | S10 | 2026-10-16T12:00 | F, A | D, C | 4 – 10 |

  Couvre : même instant (S1/S2, S7/S8), 2 contre 2, score négatif, joueurs nouveaux (E, F), longue pause (S8 → S9).
  Toutes les dates sont dans la même période d'heure d'été de Paris (29 mars – 25 octobre 2026).
- [ ] **Étape 4** : `README.md` : section « Paramètres retenus » (trois valeurs, Brier du protocole, grille finale),
  lignes « Lancer » pour `tune.py` et `reference.py`.
- [ ] **Étape 5** : commit `docs(specs): tune win chance parameters for win-chance-goal-difference`.

### Tâche 2 : table, entité, repository et lecture de l'historique

**Fichiers** :

- Créer : `src/main/resources/db/migration/V22__create_kicker_match_win_chances.sql`,
  `main/entity/KickerMatchWinChances.java`, `main/repository/KickerMatchWinChanceRepository.java`,
  `main/repository/KickerMatchWinChanceRepositoryCustom.java`, `main/repository/KickerMatchWinChanceRepositoryCustomImpl.java`,
  `main/repository/projection/WinChanceMatchProjection.java`
- Modifier : `main/repository/KickerMatchRepository.java`, `docs/architecture/persistence.md`,
  `docs/conventions/persistence.md`
- Tester : `test/kicker_match_service/repository/KickerMatchWinChanceRepositoryTests.java`,
  `test/kicker_match_service/repository/KickerMatchRepositoryTests.java`

**Interfaces** :

- Fournit : `KickerMatchWinChances(UUID matchId, double winChanceTeamA)`, getters `getMatchId()`,
  `getWinChanceTeamA()` ; `KickerMatchWinChanceRepository extends JpaRepository<KickerMatchWinChances, UUID>,
  KickerMatchWinChanceRepositoryCustom` avec `void insertAll(List<KickerMatchWinChances> rows)` ;
  `WinChanceMatchProjection` : `UUID getMatchId()`, `Instant getPlayedAt()`, `Integer getScoreA()`,
  `Integer getScoreB()`, `UUID getPlayer1AId()`, `UUID getPlayer2AId()`, `UUID getPlayer1BId()`,
  `UUID getPlayer2BId()` ; `KickerMatchRepository.findAllForWinChance(): List<WinChanceMatchProjection>`.

- [ ] **Étape 1** : migration V22 (vérifier que V21 est toujours la dernière sur `origin/dev`) : table
  `kicker_match_win_chances (match_id UUID NOT NULL, win_chance_team_a DOUBLE PRECISION NOT NULL)`, contraintes
  `pk_kicker_match_win_chances` (`match_id`), `fk_kicker_match_win_chances_match` (`REFERENCES kicker_matches (id)
  ON DELETE CASCADE`), `chk_kicker_match_win_chances_win_chance_team_a` (`BETWEEN 0.01 AND 0.99`).
- [ ] **Étape 2** : entité `@Entity @Table(name = "kicker_match_win_chances") @Getter`, `@Id @Column(name =
  "match_id")`, aucune relation, constructeur `protected` sans argument et constructeur public ci-dessus, pas de
  setter.
- [ ] **Étape 3** : `insertAll` dans `…CustomImpl` (`JdbcTemplate.batchUpdate`, lots de 500), sur le modèle de
  `KickerEloRepositoryCustomImpl`.
- [ ] **Étape 4** : `findAllForWinChance` en JPQL avec la projection : `JOIN m.player1A`, `LEFT JOIN m.player2A`,
  `JOIN m.player1B`, `LEFT JOIN m.player2B` (comme `KickerEloRepository.findMatchHistoryByPlayerIdIn`),
  `ORDER BY m.createdAt, m.id`.
- [ ] **Étape 5** : `KickerMatchWinChanceRepositoryTests` (`@DataJpaTest` PostgreSQL, gabarit de
  `KickerMatchRepositoryTests`, données par `TestKickerMatchRows`) :
  `should_insert_and_read_win_chances` (deux lignes insérées par `insertAll`, relues par `findAllById` avec leurs
  valeurs) ; `should_reject_win_chance_out_of_bounds` (`insertAll` d'une ligne à 0,995 →
  `DataIntegrityViolationException`) ; `should_delete_win_chance_with_its_match` (suppression SQL du match → plus de
  ligne).
- [ ] **Étape 6** : dans `KickerMatchRepositoryTests`, `should_read_all_matches_for_win_chance_in_chronological_order` :
  un 1 contre 1 (seconds joueurs `null`) et un 2 contre 2, plus deux matchs au même instant, relus triés par date puis
  `id`, avec scores et joueurs exacts.
- [ ] **Étape 7** : doc. `docs/architecture/persistence.md` : ligne `kicker_match_win_chances` / `KickerMatchWinChances`
  dans le tableau du schéma (chance de l'équipe A par match, bornée, recalculée à chaque écriture de match et au
  démarrage). `docs/conventions/persistence.md`, section Entités : une table dérivée à une ligne par match a pour clé
  `match_id` (clé étrangère), sans identifiant généré.
- [ ] **Étape 8** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, nouveaux tests PostgreSQL exécutés.
- [ ] **Étape 9** : commit `feat(kicker): add kicker_match_win_chances table`.

### Tâche 3 : calculateur de la chance

**Fichiers** :

- Créer : `main/service/WinChanceMatch.java`, `main/service/WinChanceCalculatorService.java`,
  `main/service/impl/WinChanceCalculatorServiceDefault.java`, `test/testutil/TestWinChanceScenario.java`
- Tester : `test/kicker_match_service/service/impl/WinChanceCalculatorServiceDefaultTests.java`

**Interfaces** :

- Utilise : `WinChanceMatchProjection` (tâche 2) ; constantes et sortie de `reference.py` (tâche 1).
- Fournit : `record WinChanceMatch(UUID matchId, Instant playedAt, List<UUID> teamA, List<UUID> teamB, int scoreA,
  int scoreB)` avec `static WinChanceMatch from(WinChanceMatchProjection row)` (équipes sans les `null`) ;
  `double winChanceTeamA(List<WinChanceMatch> history, List<UUID> teamA, List<UUID> teamB, Instant at)` (brute,
  dans ]0 ; 1[) ; `TestWinChanceScenario` : joueurs `A`…`F`, matchs `S1`…`S10`,
  `record ScenarioMatch(UUID id, LocalDateTime playedAt, List<UUID> teamA, List<UUID> teamB, int scoreA, int scoreB,
  double expectedWinChanceTeamA)` avec `WinChanceMatch toWinChanceMatch()` (UTC), `List<ScenarioMatch> MATCHES`,
  `static WinChanceMatchProjection projection(WinChanceMatch match)`.

- [ ] **Étape 1** : `WinChanceCalculatorServiceDefault` (`@Service`), constantes privées `HALF_LIFE_DAYS`,
  `STRENGTH_PRIOR_SD`, `GOAL_DIFFERENCE_NOISE_SD` (valeurs de la tâche 1, commentaire qui renvoie à
  `analysis/tune.py`) et `MAX_GOAL_DIFFERENCE = 20`. Algorithme (que la signature ne fixe pas) :
    - joueurs = ceux de l'historique retenu et des deux équipes ; vecteur d'un match `z` : `+1/|A|` pour l'équipe A,
      `−1/|B|` pour l'équipe B ;
    - pour chaque `h` de l'historique avec `h.playedAt() < at` : poids `w = 0.5^(Δ / HALF_LIFE_DAYS)`,
      `Δ = (at − h.playedAt()) en ms / 86 400 000.0` ; écart `d = clamp((long) scoreA − scoreB, −20, 20)` ;
      `M += w·z·zᵀ / σ²`, `c += w·d·z / σ²` ;
    - `M += I / τ²` ; résoudre par Cholesky `M·μ = c` et `M·v = z` (`z` du match prédit) ;
    - `p = Φ((z·μ) / √(σ² + z·v))`.
  Commentaire `// shortcut: O(n²) over a full recalculation, fine for ~10k matches; switch to an incremental update
  beyond`.
- [ ] **Étape 2** : `static double normalCdf(double x)` (package) par Marsaglia : `|x| > 8` → `x > 0 ? 1 : 0` ;
  sinon `s = x, t = 0, b = x, q = x², i = 1 ; tant que s ≠ t : t = s ; i += 2 ; b *= q / i ; s = t + b` ; rendre
  `0.5 + s·exp(−q/2 − 0.91893853320467274178)`.
- [ ] **Étape 3** : `TestWinChanceScenario` : scénario de la tâche 1 (UUID `00000000-0000-0000-0000-00000000000a` à
  `…f` pour A à F, `00000000-0000-0000-0002-0000000000NN` pour SNN), valeurs attendues copiées de `reference.py`,
  commentaire : dates dans une seule période d'heure d'été de Paris.
- [ ] **Étape 4** : tests (`new WinChanceCalculatorServiceDefault()`, sans Spring) :
    - `should_match_reference_script_on_frozen_scenario` : chaque match de `MATCHES`, historique = tout le scénario,
      résultat à 1e-6 de `expectedWinChanceTeamA` ;
    - `should_return_half_when_history_is_empty` : exactement 0,5 ;
    - `should_return_half_when_all_players_are_new` : historique = tout le scénario, `[X]` contre `[Y]` (deux
      joueurs absents du scénario) → exactement 0,5 ;
    - `should_ignore_matches_played_at_same_instant_or_later` : historique `[S1]`, match à la date de S1 → 0,5 ; S3
      calculé avec tout le scénario `==` S3 calculé avec S1–S2 seulement ;
    - `should_swap_chances_when_teams_are_swapped` : pour chaque match, `p(A, B) + p(B, A)` = 1 à 1e-12 ;
    - `should_stay_finite_and_strictly_between_zero_and_one` : tous les matchs du scénario ;
    - `should_cap_goal_difference_at_twenty` : un passé `10 – −1000` et un passé `Integer.MAX_VALUE –
      Integer.MIN_VALUE` donnent exactement la chance d'un passé `10 – −10` ;
    - `should_weigh_each_player_of_a_pair_by_half` : passé `A` bat `B` 10 – 0 ; le lendemain,
      `p([A], [B]) > p([A, C], [B, D]) > 0,5` ;
    - `should_drift_back_to_half_after_a_long_break` : passé `A` bat `B` 10 – 2 ; `p` à 1 jour > à 365 jours > à
      3 650 jours > 0,5, et `p` à 3 650 jours − 0,5 < 0,01 ;
    - `should_approximate_normal_cdf_within_1e_7` : `normalCdf` à 1e-7 de Φ(0) = 0,5, Φ(0,5) = 0,6914624612740131,
      Φ(1) = 0,8413447460685429, Φ(1,96) = 0,9750021048517795, Φ(3) = 0,9986501019683699,
      Φ(6) = 0,9999999990134124, et `1 − Φ(x)` pour `−x`.
- [ ] **Étape 5** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 6** : commit `feat(kicker): add goal difference win chance calculator`.

### Tâche 4 : service de stockage de la chance

**Fichiers** :

- Créer : `main/service/KickerWinChanceService.java`, `main/service/impl/KickerWinChanceServiceDefault.java`
- Tester : `test/kicker_match_service/service/impl/KickerWinChanceServiceDefaultTests.java`

**Interfaces** :

- Utilise : `KickerMatchRepository.findAllForWinChance()`, `KickerMatchWinChanceRepository` (tâche 2),
  `WinChanceCalculatorService`, `WinChanceMatch.from` (tâche 3).
- Fournit : `void calculateWinChance(KickerMatches match)` (match déjà enregistré dans la transaction courante) ;
  `void recalculateAll()`.

- [ ] **Étape 1** : `KickerWinChanceServiceDefault` (`@Service`, injection des trois dépendances par constructeur),
  constantes `MIN_WIN_CHANCE = 0.01`, `MAX_WIN_CHANCE = 0.99`, borne par `Math.clamp`. Les deux méthodes en
  `@Transactional` et lisent l'historique par `findAllForWinChance()` mappé en `WinChanceMatch` :
    - `calculateWinChance` : retrouve le match dans cet historique par son `id` (sinon
      `IllegalStateException("match not found in win chance history: " + id)`), calcule avec ses équipes et **sa date
      relue**, insère une ligne par `insertAll(List.of(...))` ;
    - `recalculateAll` : `deleteAllInBatch()`, puis `insertAll` d'une ligne par match, chacun calculé sur tout
      l'historique.
- [ ] **Étape 2** : tests (Mockito, calculateur simulé, projections par `TestWinChanceScenario.projection`) :
    - `should_store_chance_of_created_match` : historique S1–S3, `calculateWinChance` de S3 → calculateur appelé avec
      tout l'historique, les équipes et la date de S3 ; une ligne `(S3, valeur)` insérée ;
    - `should_clamp_chance_between_one_and_ninety_nine_percent` : calculateur → 0,999 puis 0,001 ; lignes 0,99 puis
      0,01 ;
    - `should_fail_when_created_match_is_not_in_history` : `IllegalStateException`, rien d'inséré ;
    - `should_rewrite_all_chances_when_recalculating` : `deleteAllInBatch` avant `insertAll` (`InOrder`), une ligne par
      match de l'historique ;
    - `should_store_nothing_when_there_is_no_match` : historique vide → aucune exception, aucune ligne.
- [ ] **Étape 3** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`.
- [ ] **Étape 4** : commit `feat(kicker): store win chance of matches`.

### Tâche 5 : façade, démarrage et parcours PostgreSQL

**Fichiers** :

- Créer : `main/scheduling/KickerWinChanceScheduler.java`
- Modifier : `main/service/KickerEloRecalculationService.java`,
  `main/service/impl/KickerEloRecalculationServiceDefault.java`, `docs/architecture/elo-and-stats.md`,
  `docs/architecture/api.md`, `docs/conventions/persistence.md`, `docs/tech-debt.md`
- Tester : `test/kicker_match_service/service/KickerEloRecalculationServiceDefaultTests.java`,
  `test/kicker_match_service/scheduling/KickerWinChanceSchedulerTests.java`,
  `test/kicker_match_service/service/impl/KickerMatchServiceDefaultWinChanceTests.java`

**Interfaces** :

- Utilise : `KickerWinChanceService` (tâche 4) ; `TestWinChanceScenario`, `TestKickerMatchRows`.
- Fournit : `KickerEloRecalculationService.recalculateWinChances()` (javadoc : verrouille les écritures de match et
  recalcule les chances de tous les matchs, sans l'ELO, dans la transaction courante).

- [ ] **Étape 1** : façade. Constructeur + `KickerWinChanceService winChanceService`. `recalculateElo()` :
  `winChanceService.recalculateAll()` après les `KickerEloService`, avant les succès. `handleMatchCreated` :
  `winChanceService.calculateWinChance(match)` après les `KickerEloService`, avant l'enregistrement des succès.
  `recalculateWinChances()` (`@Transactional`) : `matchRepository.lockForEloRecalculation()` puis
  `winChanceService.recalculateAll()`. Javadoc de l'interface mise à jour (la chance fait partie des données
  dérivées).
- [ ] **Étape 2** : `KickerWinChanceScheduler` (`@Component`, `@Profile("!test")`, `@Slf4j`), méthode
  `recalculateOnStartup()` sur `@EventListener(ApplicationReadyEvent.class)` : appelle `recalculateWinChances()`,
  log `"Win chance recalculation finished"` ; attrape `RuntimeException`, log `error` `"Win chance recalculation
  failed"` avec l'exception, sans la relancer.
- [ ] **Étape 3** : tests Mockito de la façade : compléter
  `should_read_matches_once_and_recalculate_each_variant_then_evaluate_achievements_then_refresh` (`recalculateAll`
  entre les ELO et les succès dans l'`InOrder`) et `should_calculate_elo_in_order_and_evaluate_match_players_after_commit`
  (`calculateWinChance(match)` après les ELO) ; ajouter `should_lock_then_recalculate_only_win_chances`
  (`lockForEloRecalculation` puis `recalculateAll` ; aucun appel aux ELO, aux succès, à la vue, ni à
  `getAllByOrderByCreatedAtAsc`) et `should_propagate_failure_when_win_chance_calculation_fails_at_creation`
  (exception relancée, succès et vue non programmés).
- [ ] **Étape 4** : `KickerWinChanceSchedulerTests` (gabarit de `KickerAchievementSchedulerTests`) :
  `should_recalculate_win_chances_on_startup` (appel + log de fin) ;
  `should_log_and_swallow_failure_when_startup_recalculation_fails` (aucune exception, log d'échec).
- [ ] **Étape 5** : `KickerMatchServiceDefaultWinChanceTests` (`@SpringBootTest` PostgreSQL, gabarit de
  `KickerMatchServiceDefaultEloRecalculationTests`, sans `@Transactional`). Mise en place : `TRUNCATE kicker_matches,
  kicker_elo, kicker_elo_seasonal, kicker_match_win_chances, player_kicker_informations, players CASCADE`, joueurs A–F
  et matchs S1–S10 de `TestWinChanceScenario` insérés par `TestKickerMatchRows`. Tests :
    - `should_store_reference_win_chances_when_recalculating` : `recalculateElo()` → 10 lignes, chacune à 1e-6 de la
      valeur attendue bornée ;
    - `should_recalculate_following_matches_when_deleting_a_match` : recalcul, puis `deleteMatch(S4)` → plus de ligne
      S4 ; S1–S3 strictement égales à avant ; S5 et S8 (aucun joueur de S4) différentes de plus de 1e-12 ; un second
      `recalculateElo()` redonne exactement les mêmes lignes ;
    - `should_store_same_chance_at_creation_as_after_recalculation` : recalcul, `createMatch(A, null, B, null, 10, 5,
      null)` → une ligne pour le nouveau match, les 10 autres inchangées ; `recalculateElo()` → sa chance à 1e-9 de
      celle de la création ;
    - `should_recalculate_only_win_chances_at_startup` : recalcul, ligne S2 supprimée et S5 mise à 0,42 en SQL,
      `recalculateWinChances()` → 10 lignes aux valeurs de référence, `kicker_elo` identique à avant ;
    - `should_lock_matches_table_until_commit_when_recalculating_win_chances` : comme le test de verrou de l'ELO,
      avec `recalculateWinChances()`.
- [ ] **Étape 6** : doc. `docs/architecture/elo-and-stats.md` : fichiers clés (calculateur, service, scheduler),
  création / suppression / recalcul qui calculent aussi la chance, nouvelle section « Chance de victoire » (méthode,
  paramètres, matchs strictement antérieurs, plafond, bornes, démarrage, limite des créations simultanées sans joueur
  commun) ; `docs/architecture/api.md` : `recalculate-elo` « recalcule tout l'ELO et les chances de victoire » ;
  `docs/conventions/persistence.md`, « Données dérivées » : la chance de victoire dans la liste et dans la façade ;
  `docs/tech-debt.md` : l'ordre des matchs de même instant (tri par `created_at` seul dans le recalcul de l'ELO et la
  pagination) n'est pas garanti.
- [ ] **Étape 7** : vérifier : `./mvnw -B test` → `BUILD SUCCESS`, `KickerMatchServiceDefaultWinChanceTests` et
  `KickerMatchServiceDefaultEloRecalculationTests` exécutés et verts.
- [ ] **Étape 8** : commit `feat(kicker): recalculate win chances on match writes and at startup`.

### Tâche 6 : lecture de la chance stockée

**Fichiers** :

- Modifier : `main/service/impl/KickerMatchServiceDefault.java`, `docs/architecture/elo-and-stats.md`,
  `docs/conventions/testing.md`, `docs/decisions/0009-chance-de-victoire-ecart-de-buts.md`
- Tester : `test/kicker_match_service/service/KickerMatchServiceDefaultTests.java`,
  `test/kicker_match_service/service/KickerMatchServiceDefaultPublicCreateTests.java`,
  `test/kicker_match_service/service/impl/KickerMatchServiceDefaultWinChanceTests.java`,
  `test/kicker_match_service/controller/KickerMatchControllerTests.java`

**Interfaces** :

- Utilise : `KickerMatchWinChanceRepository.findAllById`, `findById` (tâche 2).

- [ ] **Étape 1** : `KickerMatchServiceDefault` : constructeur sans `EloCalculatorService`, avec
  `KickerMatchWinChanceRepository`. `getMatches` : une requête `findAllById(matchIds)` par page, carte
  `matchId → winChanceTeamA`. `getMatchResponseDTO` : `findById(id)`. `winChanceTeamB` par `getWinChanceTeamB`
  (gardée, `null` si A est `null`). Supprimer `getWinChanceTeamA`, `getTeamWeightedElo`, `getPlayerWeightedElo` et les
  cartes `raw…EloBeforeMatch…` ; garder les cartes visibles.
- [ ] **Étape 2** : tests unitaires (`KickerMatchServiceDefaultTests`, constructeurs des deux classes mis à jour) :
  `should_read_stored_win_chance_when_listing_matches` (0,73 stocké → 0,73 / 0,27 à 1e-12) ;
  `should_return_null_win_chances_when_row_is_missing` (liste) ; `should_read_stored_win_chance_for_match_detail` ;
  `should_return_same_win_chance_whatever_filter_page_and_order` (le même match renvoyé par deux appels avec page,
  taille, joueurs et ordre différents → même chance).
- [ ] **Étape 3** : `KickerMatchServiceDefaultWinChanceTests`, ajouter `should_list_match_without_win_chance_row`
  (recalcul, ligne S3 supprimée en SQL, `getMatches` sans filtre → S3 listé avec `null` / `null`, les autres avec
  leur chance) et `should_return_stored_win_chance_in_created_match_response` (`getMatchResponseDTO` du match créé →
  chance de sa ligne, `B = 1 − A`).
- [ ] **Étape 4** : `KickerMatchControllerTests` : retirer `@AutoConfigureMockMvc(addFilters = false)`, ajouter
  `properties = "spring.config.location=classpath:/"`, `@ActiveProfiles("test")`, `@Import(SecurityConfig.class)`,
  `@MockitoBean UserRepository` et `IdentityUserSynchronizer` (comme `KickerAchievementControllerTests`). Tests :
  `should_list_matches_without_token` (`GET /api/v1/kicker/matches` → `200`, `$.content[0].winChanceTeamA` 0,73,
  `winChanceTeamB` 0,27) ; `should_return_match_without_token` (`GET /api/v1/kicker/matches/{id}` → `200`, mêmes
  champs). Les deux tests existants restent verts.
- [ ] **Étape 5** : doc. `docs/architecture/elo-and-stats.md` : retirer le paragraphe « Chance de victoire » de
  « Visibilité de l'ELO » et y écrire que le seuil de 10 matchs ne s'applique pas à la chance ;
  `docs/conventions/testing.md` : état de `KickerMatchControllerTests` (filtres actifs) ; ADR 0009 : statut
  « Accepté », paramètres retenus.
- [ ] **Étape 6** : vérifier : `./mvnw -B test` → `BUILD SUCCESS` ; `grep -n "WeightedElo\|EloCalculatorService"
  src/main/java/com/leogouchon/hubscore/kicker_match_service/service/impl/KickerMatchServiceDefault.java` → aucune
  occurrence.
- [ ] **Étape 7** : commit `feat(kicker): read stored win chance in match history`.

### Tâche 7 : outillage du rejeu de Vérifier

**Fichiers** :

- Créer : `analysis/load_local.py`, `analysis/check.py`
- Modifier : `analysis/fetch.mjs`, `analysis/README.md`

**Interfaces** :

- Utilise : `tune.margin_strict` et ses constantes (tâche 1).

- [ ] **Étape 1** : `fetch.mjs [baseUrl] [outFile]`, défauts inchangés (API de production, `data/matches.json`).
- [ ] **Étape 2** : `load_local.py data/matches.json` écrit `data/load_local.sql` : `TRUNCATE players, kicker_matches
  CASCADE`, un joueur par identifiant (`firstname` `Player`, `lastname` = son numéro), un match par ligne
  (`created_at` = l'instant en UTC). Aucun nom réel.
- [ ] **Étape 3** : `check.py data/local.json` : rejoue `margin_strict` sur les matchs relus en local, borne par
  `np.clip(p, 0.01, 0.99)`, affiche l'écart max avec `winChanceTeamA` (attendu ≤ 1e-6), le nombre de chances `null`
  (attendu 0) et le Brier des chances publiées sur les 5 dernières saisons (trimestres civils ; attendu ≤ 0,180, 0,205
  pour l'ancienne).
- [ ] **Étape 4** : `README.md` : section « Rejeu (Vérifier) » : `make dev` ; `python load_local.py
  data/matches.json` ; `docker compose exec -T db psql … < data/load_local.sql` ; redémarrage de l'API (chances
  calculées au démarrage) ; `node fetch.mjs http://localhost:8080 data/local.json` ; `python check.py
  data/local.json` ; puis `make rebuild` pour retrouver la base de dev. Avertir que la base locale est écrasée.
- [ ] **Étape 5** : vérifier : `python check.py` sur un fichier produit par `fetch.mjs` contre l'API locale de la
  tâche 6 (écart ≤ 1e-6 attendu sur les données de dev).
- [ ] **Étape 6** : commit `docs(specs): add win chance replay scripts for win-chance-goal-difference`.
