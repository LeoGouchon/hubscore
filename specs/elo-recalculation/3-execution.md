# Journal d'exécution : accélérer le recalcul de l'ELO

- **Statut** : à valider (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

Le diff de la feature se calcule par `git diff origin/dev...HEAD` (depuis la base commune avec `dev`) : il reste
juste après un rebase, contrairement à un SHA noté ici.

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `e0a9163`. Vérification : script chargé sur la base de dev (623 → 1 523 matchs), durée
  relevée dans les logs `[DEV]`. Pas de code Java, `./mvnw -B test` non concerné.
- **Tâche 2** : faite. Commit `0b1207c`. Vérification : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 67
  tests, 0 échec ; le test de référence a tourné (`skipped="0"`). Jeu : joueurs A…F et X, matchs M1…M5, `M_X`
  (X contre A, 13 avril), M7, M8 ; X : ELO après M5 = 1511 / 1507 (attendus après suppression de `M_X`).
- **Tâche 3** : faite. Commit `51b1de1`. Vérification : `./mvnw -B test` → `BUILD SUCCESS`, 70 tests, 0 échec ;
  test de référence et `KickerSeasonTests` (3) exécutés et verts.
- **Tâche 4** : faite. Commit `193d587`. Vérification : `./mvnw -B test` → `BUILD SUCCESS`, 72 tests, 0 échec ; les
  deux tests de `calculateDeltas` (+13 / -13, valeurs du plan) et le test de référence exécutés et verts.
- **Tâche 5** : faite. Commit `3426cfa`. Vérification : `./mvnw -B test` → `BUILD SUCCESS`, 72 tests, 0 échec (le
  contexte démarre avec les fragments) ; SQL d'`insertAll` pas encore exécuté, prouvé en tâche 8.
- **Tâche 6** : faite. Commit `1f87eaa`. Vérification : `./mvnw -B test` → `BUILD SUCCESS`, 76 tests, 0 échec ; les
  4 tests de `PlayerServiceDefaultTests` et le test de référence exécutés et verts.
- **Tâche 7** : faite. Commit `b60dfcd`. Vérification : `./mvnw -B test` → `BUILD SUCCESS`, 83 tests, 0 échec ;
  `GlobalKickerEloServiceTests` (4), `SeasonalKickerEloServiceTests` (3) et le test de référence exécutés et verts.
  `REQUIRES_NEW` ne reste que sur les anciennes `recalculateAllElo` (retirées en tâche 8).
- **Tâche 8** : faite. Commit `5fe18df`. Vérification : le test de suppression échouait sur l'ancien code (X gardait
  1526 / 1522 au lieu de 1511 / 1507 : le recalcul partiel ne touchait pas un joueur sans match postérieur) ;
  `./mvnw -B test` → `BUILD SUCCESS`, 87 tests, 0 échec ; test de référence (valeurs inchangées depuis `0b1207c`) et
  test de suppression exécutés sur PostgreSQL et verts ; `grep -rn "REQUIRES_NEW\|recalculateFromDate\|recalculateAllElo"
  src/main docs` → seule la règle générale de `docs/conventions/persistence.md:84`.
- **Tâche 9** : faite, sans commit (aucune migration). Image reconstruite (`make build`), base gardée (1 523 matchs ;
  5 900 lignes dans `kicker_elo`, `kicker_elo_seasonal` et `mv_player_match_facts`) : recalcul en 1,17 s puis 0,77 s,
  sous les 3 s → pas d'index. Suppression d'un match non mesurée : aucun jeton `ADMIN` fourni → checklist de
  l'utilisateur.
- **Tâche 10** : faite. Commit `530d6df`.
  Vérification : le test `should_lock_matches_table_until_commit_when_recalculating_elo` échouait avant le correctif
  (`["AccessShareLock", "RowShareLock"]` sans `ShareRowExclusiveLock`) ; `./mvnw -B test` (Docker démarré) →
  `BUILD SUCCESS`, 88 tests, 0 échec, 0 erreur, 0 ignoré ; `KickerMatchServiceDefaultEloRecalculationTests` : 3 tests,
  `skipped="0"`. Image reconstruite, base gardée (1 523 matchs, 5 900 lignes par table d'ELO et dans la vue) :
  recalcul au démarrage en 2,09 s puis 2,00 s, sous les 3 s.
- **Tâche 11** : faite. Commit : `refactor(kicker): make materialized view refresh private` (SHA dans `git log`).
  Vérification : `grep -rn "\.refresh()\|void refresh()" src docs` → seulement `private void refresh()` dans
  `PlayerMatchFactsViewServiceDefault` (aucune doc ne cite la méthode) ; `./mvnw -B test` (Docker démarré) →
  `BUILD SUCCESS`, 88 tests, 0 échec, 0 erreur, 0 ignoré ; tests PostgreSQL exécutés (`skipped="0"`).

## Mesures

| Moment | Matchs | Durée du recalcul (logs `[DEV]`, vue comprise) |
| ------ | ------ | ---------------------------------------------- |
| Avant  | 1 523  | **30,9 s** (13:29:39,139 → 13:30:10,026)       |
| Après (1er démarrage de la nouvelle image) | 1 523 | **1,17 s** (14:15:24,510 → 14:15:25,680) |
| Après (redémarrage)                        | 1 523 | **0,77 s** (14:19:44,033 → 14:19:44,807) |
| Après le verrou, tâche 10 (1er démarrage)  | 1 523 | **2,09 s** (16:07:47,878 → 16:07:49,971) |
| Après le verrou, tâche 10 (redémarrage)    | 1 523 | **2,00 s** (16:08:27,054 → 16:08:29,050) |

L'écart avec la tâche 9 ne vient pas du verrou (une instruction, sans attente en l'absence d'écriture concurrente) : les mesures
de la vérification, sans verrou, donnaient déjà 2,06 s et 1,76 s. La durée varie avec la charge de la machine.

La vue est comprise dans les deux cas : `DevBootstrapRunner` appelle `recalculateElo()` hors transaction, la façade
valide sa transaction puis rafraîchit la vue (`afterCommit`) avant de rendre la main.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 1** : les commandes `docker compose` hors `make` exigent `COMPOSE_PROJECT_NAME=hubscore-dev` (le Makefile
  le dérive du nom du worktree, `dev`) ; sans lui, elles visent un autre projet. Le conteneur `tests`, démarré aussi
  par `make dev` (`docker compose up -d`), a été arrêté avant la mesure pour ne pas lui prendre de CPU.
- **Tâche 2** : 7 joueurs (A…F et X) au lieu de 6 : le plan donne à X un rôle distinct des cinq autres ; rien ne
  change ailleurs. `snapshot()` lit les lignes en `Tuple` AssertJ triées en SQL, sans `record` de ligne : le
  `record Snapshot` reste comparable par `equals`, comme le plan le demande.
- **Tâche 5** : `created_at` des lignes d'ELO vient de `DEFAULT NOW()` (V7, V10) : toutes les lignes d'un recalcul
  ont le même horodatage (début de transaction) et le fuseau de la session PostgreSQL. La colonne ne sert qu'au
  départage final de `getEloHistory`, après `m.created_at` : sans effet hors matchs simultanés (limite déjà connue).
  Sous H2 (schéma par Hibernate, sans défaut), un test qui appellerait `insertAll` aurait `created_at` à `NULL`.
- **Tâche 6** : les deux méthodes passent par un helper privé `updateKickerElos(map, defaultElo, setter)` (corps
  identique à la colonne près). La ligne de dette « `jakarta.transaction.Transactional` au lieu de celui de Spring »
  est retirée de `docs/tech-debt.md` (non listé par le plan pour cette tâche) : la tâche corrige cette dette.
- **Tâche 7** : `recalculateAll` porte `@Transactional` de Spring (propagation par défaut), comme `calculateElo` :
  il rejoint la transaction de la façade. Valeurs du second match global, non données par le plan : A 1513 → 1525,
  B 1487 → 1475 (calculées à la main puis confirmées par le test).
- **Tâche 8** : la transaction de la suppression est le `@Transactional` déjà posé sur `deleteMatch` ; façade,
  variantes et `PlayerService` la rejoignent (propagation par défaut). `docs/architecture/persistence.md` et
  `docs/architecture/api.md`, non listés par le plan, sont aussi mis à jour (ils citaient `REQUIRES_NEW`,
  `deleteByMatchCreatedAtAfter`, un `refresh()` immédiat et « recalcule l'ELO suivant »). Colonnes « Où » et
  « Action » des trois nouvelles lignes de dette rédigées à l'implémentation (le plan ne les donnait pas). Le
  rafraîchissement de la vue après le commit a été contrôlé une fois par une assertion temporaire (vue sans `M_X`),
  non gardée dans le test. `PlayerMatchFactsViewService.refresh()` n'a plus d'appelant externe mais reste : utilisé par
  `refreshAfterCommit`.
- **Tâche 9** : `docker compose up -d db backend` au lieu de `make dev`, pour ne pas relancer le conteneur `tests`
  pendant la mesure. Mesure sous 3 s → pas de migration d'index ; la ligne P3 de dette sur l'index reste.
- **Tâche 10** : un commentaire d'une ligne sur `lockForEloRecalculation()` (non demandé par le plan) dit ce que bloque
  ce mode de verrou (écritures et second recalcul, pas les lectures). Dans `architecture/persistence.md`, le verrou est
  décrit au mécanisme 2, comme le plan le demande (à côté du verrou des codes d'accès), en précisant « SQL natif ».
  Test du verrou : `TransactionTemplate` de Spring Boot, terminé par `setRollbackOnly()` (aucune donnée laissée).
  Interblocage avec `createMatch` écarté à la lecture : sa première écriture est l'`INSERT` du match (verrou de table
  pris avant tout verrou de ligne), et le recalcul prend le sien avant toute écriture. L'attente réelle entre deux
  transactions n'est pas testée : le test vérifie que le verrou est tenu jusqu'au commit.
- **Tâche 11** : le `grep "refresh()"` du plan ressort aussi le nom du test
  `should_read_matches_once_and_recalculate_each_variant_then_refresh` (toujours juste : il vérifie
  `refreshAfterCommit`), gardé tel quel ; contrôle refait avec un motif qui ne vise que les appels et la déclaration.

## Raccourcis

Aucun commentaire `shortcut:` laissé dans le code.

## Bilan

- **Construit** : une façade `KickerEloRecalculationService` lit les matchs une fois et les passe à l'ELO global et
  saisonnier. Chacun recalcule en mémoire (`calculateDeltas`, `KickerSeason`), efface sa table en une requête,
  réinsère par lots JDBC et écrit les ELO courants par `PlayerService`. Tout tient dans une transaction, celle de
  `deleteMatch` lors d'une suppression ; le recalcul partiel a disparu. Recalcul sur 1 523 matchs : 30,9 s → 0,8–2,1 s
  selon la charge de la machine.
- **Corrections après vérification** : le recalcul et la suppression verrouillent `kicker_matches`
  (`SHARE ROW EXCLUSIVE`) jusqu'au commit : un match écrit pendant un recalcul attend au lieu de perdre ses lignes
  d'ELO (tâche 10, `530d6df`) ; `refresh()` de la vue est privé, seul `refreshAfterCommit` reste public (tâche 11,
  `7d1d5bf`).
- **À regarder en priorité en vérification** :
  - verrou de la tâche 10 : pris avant toute écriture dans le recalcul et avant le `DELETE` dans `deleteMatch`
    (pas d'interblocage entre deux suppressions, ni avec `createMatch`, dont la première écriture est l'`INSERT` du
    match) ; l'attente réelle d'une écriture concurrente n'est pas testée, seulement la tenue du verrou jusqu'au
    commit ;
  - atomicité réelle : `JdbcTemplate.insertAll` et `deleteAllInBatch` dans la transaction JPA (même connexion), et
    un échec du recalcul pendant `deleteMatch` qui annule la suppression (non testé directement) ;
  - `created_at` des lignes d'ELO désormais posé par `DEFAULT NOW()` (même horodatage pour tout un recalcul) ;
  - fiche créée pour un joueur sans fiche, par la première variante puis mise à jour par la seconde (auto-flush avant
    `findAll`), couvert par le joueur F du test PostgreSQL ;
  - checklist utilisateur : suppression d'un match avec un jeton `ADMIN` (`204` en moins de 3 s), et le bouton de
    recalcul en prod après déploiement.
