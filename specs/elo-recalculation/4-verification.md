# Rapport de vérification : accélérer le recalcul de l'ELO

- **Statut** : bloqué (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...d5c9ea9` (avant le retrait du commit d'audit ; le code vérifié est inchangé)

## Verdict

Bloqué : un match créé pendant un recalcul ou une suppression peut perdre ses lignes d'ELO (constat 1).

Implémentation rouverte (section **Corrections après vérification** du plan) :

- **Tâche 10** : verrou sur `kicker_matches` pendant le recalcul (constat 1, décision de l'utilisateur ; le brief est
  complété : critère d'acceptation et décision ajoutés, la ligne « Match créé pendant un recalcul » sort du hors
  périmètre) ;
- **Tâche 11** : `PlayerMatchFactsViewService.refresh()` rendu privé (constat 3, décision de l'utilisateur).

Constat 2 traité pendant la vérification : le commit `ada1a58` est retiré de la branche (rebase local, branche jamais
poussée) et gardé sur la branche locale `docs/tech-debt-audit`, à reprendre dans une PR `docs/` après le merge (il
faudra le reporter sur `dev` par `cherry-pick`, avec un conflit attendu sur les lignes de dette de la feature).

La prochaine vérification reprend ce rapport et refait toutes les étapes.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré) | `BUILD SUCCESS` : 87 tests, 0 échec, 0 erreur, 0 ignoré. Les deux tests PostgreSQL de `KickerMatchServiceDefaultEloRecalculationTests` ont tourné (`skipped="0"`). |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| Recalcul complet en moins de 3 s sur ~1 500 matchs, vue comprise, mesure avant et après dans le journal | Base de dev : 1 523 matchs, 5 900 lignes dans `kicker_elo`, `kicker_elo_seasonal` et `mv_player_match_facts`. Deux redémarrages (`docker compose restart backend`), logs `[DEV]` : **2,06 s** puis **1,76 s** (premier recalcul après le démarrage de la JVM, pendant que la revue tournait). Avant : 30,9 s (journal). Mesuré par `DevBootstrapRunner`, qui passe par la même façade que l'endpoint ; l'appel HTTP demande un jeton `ADMIN`. | ok |
| Suppression d'un match en moins de 3 s | Jeton `ADMIN` requis | non vérifié : checklist |
| Lignes d'ELO et ELO courants identiques aux valeurs de référence | `should_match_reference_elos_when_recalculating_all_matches` vert sur PostgreSQL ; `git diff 0b1207c HEAD` sur le test : aucune valeur attendue modifiée depuis le relevé sur l'ancien code (seul un commentaire est retiré) | ok |
| Après une suppression, l'ELO des matchs suivants est recalculé | `should_recalculate_following_matches_when_deleting_a_match` vert sur PostgreSQL (il échouait sur l'ancien code, journal tâche 8) | ok |
| Global, saisonnier et ELO courants dans une seule transaction, y compris à la suppression | Revue : façade, variantes et `PlayerService` en `@Transactional` de Spring, propagation par défaut ; `JdbcTemplate` sur la connexion de la transaction JPA. `grep "REQUIRES_NEW\|jakarta.transaction" src/main` : vide | ok |
| Contrats inchangés | `git diff --name-only origin/dev...HEAD` : aucun controller, DTO, `SecurityConfig`, `GlobalExceptionHandler` ni migration modifié. Sans jeton : recalcul `401`, suppression `401` | ok |
| `./mvnw -B test` : `BUILD SUCCESS`, tests PostgreSQL exécutés | Voir Preuves automatiques | ok |
| `docs/tech-debt.md` : ligne P1 « non atomique » retirée, lignes « index sur le joueur » et « match créé pendant un recalcul » ajoutées | Diff de `docs/tech-debt.md` : les trois points sont faits. La ligne « match créé pendant un recalcul » sous-estime le risque : voir constat 1 | ok, à corriger selon constat 1 |
| `docs/architecture/elo-and-stats.md` décrit le nouveau recalcul et la suppression | Diff relu : fichiers clés (façade), sections « Suppression » et « Recalcul complet » | ok |
| En prod, le bouton de recalcul répond en moins de 3 s | Après déploiement | non vérifié : checklist |

**Règles métier** : joueur sans historique, saison passée (joueur D), joueur sans match (E), joueur sans fiche (F),
suppression d'un match du milieu (X) : couverts par le test PostgreSQL et les tests unitaires des tâches 6 et 7.
Aucun match : tests unitaires `should_clear_rows_and_reset_current_*_when_there_is_no_match`.

**Erreur** : le brief attend un `500` générique si le recalcul échoue. Le handler actuel renvoie `400` avec le
message brut pour toute `RuntimeException` : dette P1 déjà listée, antérieure à la feature. L'annulation de la
suppression en cas d'échec est vérifiée par lecture, pas par un test.

**Tests par tâche** : chaque tâche de logique a son test (3 : `KickerSeasonTests` ; 4 : `EloCalculatorDefaultTest` ;
5 : SQL d'`insertAll` prouvé par le test PostgreSQL ; 6 : `PlayerServiceDefaultTests` ; 7 : `GlobalKickerEloServiceTests`,
`SeasonalKickerEloServiceTests` ; 8 : `KickerEloRecalculationServiceDefaultTests`, `KickerMatchServiceDefaultTests`,
test PostgreSQL de suppression).

## Revue de code

Revue indépendante (sous-agent, contexte neuf). Constats relus dans le code.

- **Corrigés** : constat 2 (commit `ada1a58` retiré de la branche, voir Verdict).
- **À corriger dans l'implémentation rouverte** : constats 1 (tâche 10) et 3 (tâche 11).
- **Détail des constats** :
    1. **À corriger : un match créé pendant un recalcul ou une suppression perd ses lignes d'ELO.** La façade lit
       les matchs, calcule en mémoire, puis chaque variante lance un `DELETE` sans filtre
       (`deleteAllInBatch`). Un match validé par un autre utilisateur entre cette lecture et ce `DELETE` voit ses
       lignes effacées et jamais réinsérées : il compte dans les victoires mais pas dans l'ELO, jusqu'au recalcul
       suivant. L'ancien code effaçait d'abord, puis relisait les matchs : au pire un ELO périmé, jamais de perte.
       Le brief (« le risque existe déjà ») et la ligne de dette décrivent donc un risque plus faible que le vrai.
       Fenêtre : la durée du calcul en mémoire, moins d'une seconde.
    2. **À améliorer : le commit `ada1a58` (`docs: add audit findings to tech debt`) sort du périmètre.** Il ajoute
       à `docs/tech-debt.md` les constats d'un audit sans lien avec l'ELO (droits de `/api/v1/users`, secret de
       provisioning par défaut, codes d'accès devinables, CI, Docker…), dont certains décrivent comment exploiter
       une faille ouverte. La branche n'est pas poussée.
    3. **Optionnel : `PlayerMatchFactsViewService.refresh()` n'a plus d'appelant externe.** Seule l'implémentation
       l'appelle, depuis `refreshAfterCommit`. Le garder dans l'interface invite à rafraîchir la vue en pleine
       transaction. Correction : le rendre privé dans l'implémentation et retirer le `verify(never()).refresh()` de
       `KickerEloRecalculationServiceDefaultTests`.

Points de vigilance du plan, confirmés par la revue et relus : flush avant le recalcul (test `InOrder` et test
PostgreSQL) ; ELO saisonnier courant d'une saison passée ; suppression du dernier match d'un joueur (X revient à
1511 / 1507) ; fiche créée quel que soit l'ordre des variantes (auto-flush avant `findAll`) ; aucune
`REQUIRES_NEW`, donc un échec annule la suppression. `created_at` des lignes d'ELO (`DEFAULT NOW()`) n'est lu
que comme dernier critère de tri de `getEloHistory` : sans effet hors matchs simultanés.

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| API démarrée (`hubscore-dev`, image reconstruite en tâche 9, commits suivants sans code) | `GET /api/v1/ping` → `pong` |
| Endpoints publics | `GET /api/v1/kicker/matches` → `200` ; `GET /api/v1/kicker/stats/global` → `200` après le recalcul |
| Endpoints protégés sans jeton | `POST /api/v1/kicker/matches/recalculate-elo` → `401` ; `DELETE /api/v1/kicker/matches/{id}` → `401` |
| Endpoints protégés avec jeton | non vérifié : aucun jeton fourni |
| Base | Dernière migration `V20` (aucune ajoutée) ; après le recalcul : 1 523 matchs, 5 900 lignes dans chaque table d'ELO et dans la vue |

Données de test : la base de dev locale contient toujours les ~900 matchs fictifs du script de mesure
(`measurement-dataset.sql`). `make rebuild` (ou `docker compose down -v`) les efface.

## À faire par l'utilisateur

- [ ] **`ADMIN`** : `DELETE /api/v1/kicker/matches/{id}` sur la base de dev → `204` en moins de 3 s, puis le match
      n'apparaît plus et `GET /api/v1/kicker/stats/global` répond `200`.
- [ ] **`ADMIN`** : `POST /api/v1/kicker/matches/recalculate-elo` → `200`, corps `ELO recalculated for all matches`,
      en moins de 3 s.
- [ ] **`USER`** : les deux appels ci-dessus → `403`.
- [ ] **Prod, après déploiement** : le bouton de recalcul de kicker-app répond en moins de 3 s.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** : rien pendant la vérification (aucun `shortcut:` dans le diff, aucun raccourci
  au journal, aucun écart accepté).
- **Retiré de `docs/tech-debt.md`** (pendant l'implémentation) : recalcul non atomique (P1),
  `jakarta.transaction.Transactional` dans `PlayerServiceDefault`, `new EloCalculatorDefault()` dans
  `SeasonalKickerEloService`.
- **Doc mise à jour** (pendant l'implémentation, contrôlée contre le diff) : `architecture/elo-and-stats.md`,
  `architecture/persistence.md`, `architecture/api.md`, `conventions/persistence.md`,
  `conventions/project-structure.md`, `glossary.md`. Aucun nouveau fichier de doc, aucune propriété de
  configuration, chaque fichier sous 200 lignes.
