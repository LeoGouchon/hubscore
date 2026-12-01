# Rapport de vérification : accélérer le recalcul de l'ELO

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...dc300c6`

Seconde vérification, après la réouverture de l'implémentation (tâches 10 et 11). Toutes les étapes ont été refaites.
La première vérification avait bloqué sur la perte des lignes d'ELO d'un match créé pendant un recalcul. Le verrou de
la tâche 10 corrige ce problème. Le commit d'audit hors périmètre (`ada1a58`) avait été retiré de la branche.

## Verdict

Prêt après la checklist ci-dessous.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré), avant la correction | `BUILD SUCCESS` : 88 tests, 0 échec, 0 erreur, 0 ignoré. `KickerMatchServiceDefaultEloRecalculationTests` : 3 tests, `skipped="0"`. |
| `./mvnw -B test` (Docker démarré), après la correction `dc300c6` | `BUILD SUCCESS` : 88 tests, 0 échec, 0 erreur, 0 ignoré. Tests PostgreSQL : 3, `skipped="0"`. |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| Recalcul complet en moins de 3 s sur ~1 500 matchs, vue comprise, mesure avant et après dans le journal | Base de dev : 1 523 matchs, 5 900 lignes dans `kicker_elo`, `kicker_elo_seasonal` et `mv_player_match_facts`. Image reconstruite sur le code final. Logs `[DEV]` : **0,99 s**, **0,86 s** (redémarrage), puis **1,07 s** (image avec `dc300c6`). Avant : 30,9 s (journal). Mesuré par `DevBootstrapRunner`, qui passe par la même façade que l'endpoint. L'appel HTTP demande un jeton `ADMIN`. | ok |
| Suppression d'un match en moins de 3 s | Jeton `ADMIN` requis | non vérifié : checklist |
| Lignes d'ELO et ELO courants identiques aux valeurs de référence | `should_match_reference_elos_when_recalculating_all_matches` vert sur PostgreSQL. Valeurs attendues inchangées depuis leur relevé sur l'ancien code (`0b1207c`, confirmé par la revue). | ok |
| Après une suppression, l'ELO des matchs suivants est recalculé | `should_recalculate_following_matches_when_deleting_a_match` vert sur PostgreSQL. Il échouait sur l'ancien code (journal, tâche 8). | ok |
| Global, saisonnier et ELO courants dans une seule transaction, y compris à la suppression | Revue : façade, variantes et `PlayerService` en `@Transactional` de Spring, avec la propagation par défaut. `grep "REQUIRES_NEW\|jakarta.transaction" src/main` : vide. Le test du verrou montre que `JdbcTemplate` partage la connexion de la transaction JPA (même `pg_backend_pid()`). | ok |
| Contrats inchangés | `git diff --name-only origin/dev...HEAD` : aucun controller, DTO, `SecurityConfig`, `GlobalExceptionHandler` ni migration modifié. Sans jeton : recalcul `401`, suppression `401`. | ok |
| `./mvnw -B test` : `BUILD SUCCESS`, tests PostgreSQL exécutés | Voir Preuves automatiques | ok |
| Un match créé ou supprimé pendant un recalcul attend la fin du recalcul : verrou sur `kicker_matches` jusqu'au commit | `should_lock_matches_table_until_commit_when_recalculating_elo` vert sur PostgreSQL : `ShareRowExclusiveLock` tenu dans la transaction. Ce test échouait avant le correctif (journal, tâche 10). La revue confirme l'absence d'interblocage avec `createMatch` et les autres écrivains. L'attente réelle entre deux connexions n'est pas testée. | ok |
| `docs/tech-debt.md` : ligne P1 « non atomique » retirée, ligne « index sur le joueur » ajoutée | Diff de `docs/tech-debt.md` : les deux sont faits. La ligne P1 « Match créé pendant un recalcul » a été ajoutée puis retirée par la tâche 10. | ok |
| `docs/architecture/elo-and-stats.md` décrit le nouveau recalcul et la suppression | Diff relu : façade dans les fichiers clés, sections « Suppression » et « Recalcul complet », verrou | ok |
| En prod, le bouton de recalcul répond en moins de 3 s | Après déploiement | non vérifié : checklist |

**Règles métier** : couvertes par le test PostgreSQL et les tests unitaires des tâches 6 et 7. Joueur sans historique,
saison passée (joueur D, 1469 / 1469), joueur sans match (E), joueur sans fiche (F), suppression d'un match du milieu
(X revient à 1511 / 1507). Aucun match : tests `should_clear_rows_and_reset_current_*_when_there_is_no_match`.

**Erreur** : le brief attend un `500` générique si le recalcul échoue. Le handler actuel renvoie `400` avec le
message brut pour toute `RuntimeException`. C'est une dette P1 déjà listée, antérieure à la feature. L'annulation de
la suppression en cas d'échec est vérifiée par lecture (aucune `REQUIRES_NEW`), pas par un test. Le brief l'accepte :
ce critère se vérifie en revue.

**Tests par tâche** : chaque tâche de logique a son test.

| Tâche | Test |
| ----- | ---- |
| 3 | `KickerSeasonTests` |
| 4 | `EloCalculatorDefaultTests` |
| 5 | SQL d'`insertAll` prouvé par le test PostgreSQL |
| 6 | `PlayerServiceDefaultTests` |
| 7 | `GlobalKickerEloServiceTests`, `SeasonalKickerEloServiceTests` |
| 8 | `KickerEloRecalculationServiceDefaultTests`, `KickerMatchServiceDefaultTests`, test PostgreSQL de suppression |
| 10 | test PostgreSQL du verrou ; `InOrder` dans les deux tests unitaires |
| 11 | compilation de `KickerEloRecalculationServiceDefaultTests` sans `refresh()` |

## Revue de code

Revue indépendante (sous-agent, contexte neuf) sur `origin/dev...16c967b`, verdict « prêt ». Constat relu dans le
code avant d'être accepté.

- **Corrigés** :
    1. **Deux suppressions simultanées du même match : la seconde recevait un `400` au lieu d'un `404`**
       (`KickerMatchServiceDefault.deleteMatch`). Le match était lu avant la prise du verrou. La seconde suppression
       attendait le verrou, puis lançait un `DELETE` qui ne touchait aucune ligne. Hibernate levait alors une erreur de
       verrouillage optimiste, renvoyée en `400` avec un message interne. Ce bug existait avant la branche (attente sur
       le verrou de ligne). Le cas a été confirmé à la lecture, sans test de concurrence. Décision de l'utilisateur :
       corriger ici. **Correction** (`dc300c6`) : le verrou est pris avant `findById`. La seconde suppression relit
       après le commit de la première et répond `404`, sans interblocage. Un match absent prend aussi le verrou, le
       temps de la transaction. **Preuve** : le test `InOrder` vérifie maintenant verrou → `findById` → `delete` →
       `flush` → recalcul. Il échoue sur l'ancien ordre (`Wanted but not invoked`) et passe avec le correctif.
       `./mvnw -B test` a été relancé en entier : voir Preuves automatiques.
- **Non traités** : aucun.

**Points de vigilance du plan**, confirmés par la revue et relus :

1. Flush avant le recalcul : test `InOrder` et test PostgreSQL (plus aucune ligne pour `M_X`).
2. ELO saisonnier courant d'une saison passée : `lastSeasonalElos` ; joueur D.
3. Suppression du dernier match d'un joueur : X revient à 1511 / 1507.
4. Fiche créée quel que soit l'ordre des variantes : le `findAll()` de la seconde variante déclenche un auto-flush.
   Les deux ordres sont couverts en unitaire, un seul sur PostgreSQL.
5. Aucune `REQUIRES_NEW` : un échec annule la suppression.
6. Verrou : première instruction de la façade et de `deleteMatch`. Pas d'interblocage avec `createMatch`, dont la
   première écriture est l'`INSERT` du match. Les autres écrivains prennent des verrous compatibles. Tous les
   appelants sont dans une transaction, `DevBootstrapRunner` compris.
7. Atomicité : `deleteAllInBatch` et `insertAll` s'exécutent tout de suite, sur la connexion de la transaction.
8. `created_at` posé par `DEFAULT NOW()` : il ne sert que de dernier critère de tri de l'historique, sans effet hors
   matchs simultanés.

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| API démarrée (`hubscore-dev`, image reconstruite sur `dc300c6`, base gardée) | `GET /api/v1/ping` → `pong` |
| Endpoints publics | `GET /api/v1/kicker/matches` → `200` ; `GET /api/v1/kicker/stats/global` → `200` après le recalcul |
| Endpoints protégés sans jeton | `POST /api/v1/kicker/matches/recalculate-elo` → `401` ; `DELETE /api/v1/kicker/matches/{id}` → `401` |
| Endpoints protégés avec jeton | non vérifié : aucun jeton fourni |
| Base | Dernière migration `V20` (aucune ajoutée). Après le recalcul : 1 523 matchs, 5 900 lignes dans chaque table d'ELO et dans la vue, aucune ligne d'ELO sans match. |

Données de test : la base de dev locale contient toujours les ~900 matchs fictifs du script de mesure
(`measurement-dataset.sql`). `make rebuild` (ou `docker compose down -v`) les efface.

## À faire par l'utilisateur

- [ ] **`ADMIN`** : `DELETE /api/v1/kicker/matches/{id}` sur la base de dev doit répondre `204` en moins de 3 s.
      Ensuite, le match n'apparaît plus et `GET /api/v1/kicker/stats/global` répond `200`.
- [ ] **`ADMIN`** : le même `DELETE` relancé sur le même identifiant doit répondre `404`.
- [ ] **`ADMIN`** : `POST /api/v1/kicker/matches/recalculate-elo` doit répondre `200` en moins de 3 s, avec le corps
      `ELO recalculated for all matches`.
- [ ] **`USER`** : les deux appels ci-dessus doivent être refusés. `403` est attendu, mais un `400` est possible : la
      dette P1 « refus d'un `@PreAuthorize` attrapé par le handler » est antérieure à la branche et encore _à
      confirmer_. Un `400` la confirme sans signaler de régression. Un `200` ou un `204` serait une régression.
- [ ] **Prod, après déploiement** : le bouton de recalcul de kicker-app répond en moins de 3 s.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** pendant la vérification : rien. Le diff ne contient aucun `shortcut:`. Le
  journal ne note aucun raccourci, et les **Décisions** aucun écart accepté. Le seul constat de revue a été corrigé.
- **Retiré de `docs/tech-debt.md`** pendant l'implémentation :
    - recalcul non atomique (P1) ;
    - `jakarta.transaction.Transactional` dans `PlayerServiceDefault` ;
    - `new EloCalculatorDefault()` dans `SeasonalKickerEloService`.
- **Ajouté à `docs/tech-debt.md`** pendant l'implémentation :
    - création d'un match hors façade (reformulée) ;
    - écriture de `player_kicker_informations` par le repository de `player_service` ;
    - index sur `player_id` (P3).
- **Doc mise à jour** pendant l'implémentation, contrôlée contre le diff et l'étape « Documenter » de
  `docs/process/new-feature.md` :
    - `architecture/elo-and-stats.md`, `architecture/persistence.md`, `architecture/api.md` ;
    - `conventions/persistence.md`, `conventions/project-structure.md` ;
    - `glossary.md`.

  Aucun endpoint, rôle ni propriété de configuration ne change. Aucun nouveau fichier de doc. Chaque fichier touché
  reste sous 200 lignes (113 au plus). Aucune référence périmée (`REQUIRES_NEW`, `recalculateFromDate`,
  `deleteByMatchCreatedAtAfter`…) dans `docs/` ni `src/main`. La correction `dc300c6` ne change aucun comportement
  décrit dans la doc.
