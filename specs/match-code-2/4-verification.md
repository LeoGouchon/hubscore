# Rapport de vérification : création et compteur d'usages des codes d'accès

- **Statut** : bloqué (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...d9654c3`

## Verdict

Bloqué : test PostgreSQL à renforcer avant la PR (décision de l'utilisateur). Tous les critères d'acceptation sont
prouvés, y compris en conditions réelles, mais le test censé protéger le retrait du vidage du contexte ne couvre que
des joueurs neufs. Tâche créée : **Tâche 7** du plan (« Corrections après vérification »). La vérification suivante
reprend ce rapport et refait toutes les étapes.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré), sur `3f4f124` | `BUILD SUCCESS`, 249 tests, 0 échec, 0 erreur, 0 ignoré ; `KickerMatchServiceDefaultAccessCodeUsageTests` (3) et `KickerMatchServiceDefaultAchievementTests` (9) exécutés sur PostgreSQL |
| `./mvnw -B test` (Docker démarré), sur `d9654c3` (après la correction de commentaire) | `BUILD SUCCESS`, 249 tests, 0 échec, 0 erreur, 0 ignoré ; mêmes tests PostgreSQL exécutés (3 + 9) |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| Un admin crée un code : `201`, créateur enregistré | `KickerMatchAccessCodeControllerTests.should_create_code_when_user_is_admin` ; réel : `POST` avec jeton `ADMIN` → `201`, `createdByUserId` = l'admin, pas de `Location` | ok |
| Match par code : `usageCount` + 1, `lastUsedAt` rempli | `should_count_usage_when_match_is_created_with_code`, `should_count_two_usages_…` (PostgreSQL) ; réel : 2 contre 2 par `verif1` → `usage_count = 1`, `last_used_at` = `created_at` du match | ok |
| Création qui échoue : compteur inchangé | `should_not_count_usage_when_match_creation_fails` (PostgreSQL), `should_not_mark_code_used_when_match_creation_fails` (unitaire) ; réel : joueur inconnu → `400`, compteur resté à 1 | ok |
| ELO global, saisonnier et succès justes | test PostgreSQL (joueurs neufs) et suite existante ; réel : 4 joueurs du seed **avec historique**, ELO global et saisonnier différents : global ± 16, saisonnier ± 13 (un joueur repart de 1500, premier match du T4), `player_kicker_informations` = `elo_after_match`, `version` + 1 (une seule mise à jour par joueur) | ok |
| Match connecté : créateur enregistré | `should_pass_creator_when_signed_in_user_creates_match`, `…_without_creator_when_token_has_no_hubscore_account` ; réel : `created_by` = admin puis user | ok |
| Doublon (à l'avance ou en concurrence) → `409` sans détail interne | `should_reject_duplicate_custom_code`, `should_reject_duplicate_code_when_created_concurrently`, `should_return_conflict_when_code_already_exists` ; réel : `VERIF1` existant → `409` « Access code already exists » | ok (concurrence prouvée par le test unitaire seulement) |
| Sans jeton `401`, `USER` `403` sur la création d'un code | `should_return_unauthorized_…`, `should_forbid_code_creation_when_user_is_not_admin` ; réel : `401` et `403` | ok |
| `./mvnw -B test` → `BUILD SUCCESS` avec Docker | voir Preuves automatiques | ok |

Règles métier : code en minuscules alors qu'il existe en majuscules → `409` (réel, `verif1` créé en `VERIF1`, puis match
par `verif1` accepté) ; code d'accès inconnu → `401` (réel) ; validation (`AB-12`) → `400` avec `errors.code` (réel).
Chaque tâche de logique du plan a son test, qui échoue si la logique casse (reproduction du compteur notée au journal).

## Revue de code

Sous-agent indépendant. Verdict : prêt, aucun bug ni faille ; les 5 points de vigilance du plan sont confirmés.

- **Corrigés** :
  - Doc et commentaire périmés après le retrait du `flush()` / `clear()` : `docs/architecture/persistence.md`
    (section Transactions) et commentaire de `GlobalKickerEloService` (`@Order(1)`). Commit `d9654c3`, suite relancée.
- **Non traités** :
  - **Rouvert en tâche 7** : le test PostgreSQL `KickerMatchServiceDefaultAccessCodeUsageTests` ne couvre que des joueurs neufs : le chemin
    « ligne `player_kicker_informations` existante » n'est pas protégé, et l'égalité saisonnier = global y est vraie
    par construction (un mélange global / saisonnier passerait). Le comportement est juste aujourd'hui (lecture du
    code et vérification réelle ci-dessus). Correction proposée : jouer d'abord un 1 contre 1 A contre B (et une
    ligne saisonnière d'une saison passée pour A), puis le 2 contre 2, et comparer chaque ELO courant au dernier
    `elo_after_match` de sa table.
  - `catch DataIntegrityViolationException` large dans `createCode` : une violation de clé étrangère `created_by`
    (admin supprimé pendant l'insertion) sortirait aussi en « already exists ». Cas négligeable, choix assumé par le
    plan.

## Vérification en conditions réelles

`make dev` de ce worktree (projet `hubscore-dev-2`), après arrêt des conteneurs du checkout principal (avec ton
accord). Jetons obtenus par le flux PKCE de l'identity server local avec les comptes du seed (`admin@gmail.com`,
`user@gmail.com`), sur ton autorisation.

| Vérification | Résultat |
| ------------ | -------- |
| Démarrage, migrations | `GET /api/v1/ping` → `pong` ; Flyway : 23 migrations appliquées ; aucun `ERROR` dans les logs |
| Création de code | sans jeton `401` ; `ADMIN` `201`, créateur = admin, sans `Location` ; doublon `409` ; `AB-12` `400` ; `USER` `403` (création et liste) |
| Match par code (`POST /api/v1/kicker/matches/public`) | `201` ; `usage_count = 1`, `last_used_at` = date du match ; échec (joueur inconnu) `400` sans usage ; code inconnu `401` |
| Match connecté (`POST /api/v1/kicker/matches`) | sans jeton `401` ; `ADMIN` et `USER` `201`, `created_by` rempli pour chacun |
| Base | ELO global et saisonnier cohérents (voir critères), une seule mise à jour par joueur |

Données de test créées en base de dev locale : code `VERIF1`, un match 2 contre 2 par code et deux matchs 1 contre 1
connectés (`ab2acc96…` contre `aa99dbae…`). `make rebuild` les efface.

## À faire par l'utilisateur

- [x] Décider du constat de revue sur le test PostgreSQL : le renforcer dans cette PR (tâche 7).
- [ ] Relancer les conteneurs du checkout principal (`make dev` dans `C:\Users\lgouc\orca\hubscore`) après avoir
  arrêté ceux de ce worktree (`docker compose down` ici), si tu en as besoin.
- [ ] Optionnel : créer un code depuis l'écran admin de kicker-app pour voir le message de succès (aucun changement
  attendu, `2xx` accepté).

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** (P3) : absence de `Location` à la création d'un code (écart accepté, Q4) ;
  OpenAPI de `POST /api/v1/kicker/matches` en `200` au lieu de `201` (repéré au journal).
- **Retiré de `docs/tech-debt.md`** (pendant l'implémentation) : utilisateur courant non résolu
  (`@AuthenticationPrincipal Users`), compteur d'usages jamais mis à jour ; `resolveCode` retiré de la ligne
  « `RuntimeException` en `400` ».
- **Doc mise à jour** : `docs/architecture/persistence.md` (plus de vidage du contexte, commit `d9654c3`) ;
  `docs/conventions/testing.md` (ligne « État » obsolète sur `spring-security-test` retirée). Déjà faits par les
  tâches : `api.md`, `elo-and-stats.md`, `api-design.md`, `testing.md`, `glossary.md`. Aucune variable ni
  configuration nouvelle. Aucun fichier de doc du diff au-delà de 200 lignes.
- **Raccourcis** : aucun `shortcut:` dans le diff.
