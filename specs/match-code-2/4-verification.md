# Rapport de vérification : création et compteur d'usages des codes d'accès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...3f6dc0b`

## Verdict

Prêt pour la PR. Deuxième vérification, après la tâche 7 (test PostgreSQL renforcé, commit `e902aa9`) : toutes
les étapes ont été refaites, y compris les appels avec les jetons `ADMIN` et `USER`. Seul changement de code pendant
cette vérification : l'OpenAPI de la création d'un match (`3f6dc0b`, une ligne d'annotation).

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré), sur `5d7696e` | `BUILD SUCCESS`, 250 tests, 0 échec, 0 erreur, 0 ignoré ; `KickerMatchServiceDefaultAccessCodeUsageTests` (4) et `KickerMatchServiceDefaultAchievementTests` (9) exécutés sur PostgreSQL |
| `./mvnw -B test` (Docker démarré), sur `3f6dc0b` (après la correction de l'OpenAPI) | `BUILD SUCCESS`, 250 tests, 0 échec, 0 erreur, 0 ignoré ; les 4 tests `KickerMatchServiceDefaultAccessCodeUsageTests` exécutés |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| Un admin crée un code : `201`, créateur enregistré | `KickerMatchAccessCodeControllerTests.should_create_code_when_user_is_admin` ; réel : jeton `ADMIN` → `201`, `createdByUserId` = l'admin (`created_by` = `admin@gmail.com` en base), pas de `Location` ; code généré (corps vide) → `201` | ok |
| Match par code : `usageCount` + 1, `lastUsedAt` rempli | tests PostgreSQL `should_count_usage_…`, `should_count_two_usages_…`, `should_keep_global_and_seasonal_elo_apart_…` ; réel : `verif1` → `201`, `usage_count` 1 → 2 → 3, `last_used_at` = `created_at` du dernier match | ok |
| Création qui échoue : compteur inchangé | `should_not_count_usage_when_match_creation_fails` (PostgreSQL), `should_not_mark_code_used_when_match_creation_fails` (unitaire) ; réel : joueur inconnu → `400`, compteur resté à 2 | ok |
| ELO global, saisonnier et succès justes | test PostgreSQL avec historique (ligne `player_kicker_informations` existante, saison passée, global ≠ saisonnier) et suite existante ; réel : 2 contre 2 avec 3 joueurs du seed qui ont un historique et 1 sans ligne : global et saisonnier distincts (± 11 / ± 10), ELO courant = `elo_after_match` de chaque table, une seule ligne par joueur, `version` + 1 | ok |
| Match connecté : créateur enregistré | `should_pass_creator_when_signed_in_user_creates_match`, `…_without_creator_when_token_has_no_hubscore_account` ; réel : jetons `ADMIN` et `USER` → `201`, `created_by` = `admin@gmail.com` puis `user@gmail.com` ; sans jeton `401` | ok |
| Doublon (à l'avance ou en concurrence) → `409` sans détail interne | `should_reject_duplicate_custom_code`, `should_reject_duplicate_code_when_created_concurrently`, `should_return_conflict_when_code_already_exists` ; réel : `verif2` alors que `VERIF2` existe → `409` « Access code already exists » | ok (concurrence prouvée par le test unitaire seulement) |
| Sans jeton `401`, `USER` `403` sur la création d'un code | `should_return_unauthorized_…`, `should_forbid_code_creation_when_user_is_not_admin` ; réel : sans jeton `401`, jeton `USER` `403` (création et liste) ; `VERIF3` absent en base | ok |
| `./mvnw -B test` → `BUILD SUCCESS` avec Docker | voir Preuves automatiques | ok |

Règles métier : code envoyé en minuscules (`verif1`) accepté pour un match ; code inconnu → `401` « Invalid access
code », code révoqué → `401` « Access code is not active » ; `AB-12` → `400` avec `errors.code` (réel). Chaque tâche de logique du plan a son test, et le
journal note que les tests échouent quand on remet le `flush()` / `clear()` ou qu'on inverse global et saisonnier.

## Revue de code

Sous-agent indépendant, contexte neuf. Verdict : prêt, rien à corriger ni à améliorer ; les 5 points de vigilance du
plan sont confirmés. Il confirme aussi que le test de la tâche 7 protège ce qu'il annonce (joueurs avec et sans ligne
`player_kicker_informations`, global ≠ saisonnier pour A).

- **Corrigés** :
  - **Optionnel, corrigé à ta demande** : `@ApiResponse(responseCode = "200")` de `KickerMatchController.createMatch`
    alors que l'endpoint répond `201`. Passé à `201`, ligne retirée de `docs/tech-debt.md` (commit `3f6dc0b`), suite
    relancée. Le contrôle sur `/v3/api-docs` n'a pas été possible : `500`, voir la dette springdoc ci-dessous.
  - Première vérification : doc et commentaire périmés (commit `d9654c3`).
- **Non traités** :
  - `catch DataIntegrityViolationException` large dans `createCode` (relevé en 1re vérification) : une violation de
    clé étrangère `created_by` sortirait aussi en « already exists ». Cas négligeable, choix assumé par le plan.
  - Les tests MockMvc injectent les rôles par `jwt().authorities(...)`, sans passer par
    `SecurityConfig.jwtAuthenticationConverter` : couvert par les appels réels avec jeton (`403` pour `USER`).

## Vérification en conditions réelles

API de ce worktree (projet `hubscore-dev-2`) reconstruite sur `5d7696e`, puis sur `3f6dc0b`
(`docker compose up -d --build`). Jetons obtenus par le flux PKCE de l'identity server local (client `kicker-client`)
avec les comptes du seed `admin@gmail.com` et `user@gmail.com`, à ta demande ; fichiers de jetons supprimés ensuite.

| Vérification | Résultat |
| ------------ | -------- |
| Démarrage, migrations | `GET /api/v1/ping` → `pong` ; Flyway : 23 migrations validées, schéma à jour ; aucun `ERROR` au démarrage |
| Match par code (`POST /api/v1/kicker/matches/public`) | `verif1` (2 contre 2) puis `VERIF1` (1 contre 1) → `201` ; `usage_count` 1 → 3, `last_used_at` = date du dernier match ; joueur inconnu `400` sans usage ; code inconnu ou révoqué `401` |
| Endpoints protégés sans jeton | `POST` et `GET /api/v1/admin/kicker-match-codes` → `401` ; `POST /api/v1/kicker/matches` → `401` |
| Base | ELO global et saisonnier écrits séparément, ELO courant = `elo_after_match`, une ligne `player_kicker_informations` par joueur (créée pour le joueur qui n'en avait pas) |
| Codes d'accès, `ADMIN` | création `VERIF2` → `201`, créateur = l'admin, sans `Location` ; doublon `verif2` → `409` ; code généré → `201` ; `AB-12` → `400` ; liste : `VERIF1` à `usageCount = 3` avec `lastUsedAt`, chaque code avec `createdByUserId` |
| Codes d'accès, `USER` | création et liste → `403` ; aucun code créé |
| Match connecté (`POST /api/v1/kicker/matches`) | `ADMIN` et `USER` → `201`, `created_by` = le bon compte |
| OpenAPI (`/v3/api-docs`) | sans jeton `401` (dette connue) ; avec jeton `ADMIN` `500` : `NoSuchMethodError` sur `ControllerAdviceBean`, incompatibilité springdoc 2.5 / Spring Boot 3.4 déjà listée, sans lien avec la branche |

Données de test ajoutées en base de dev locale : un match 2 contre 2 (`0a3d274b…`) et un 1 contre 1 par le code
`VERIF1`, deux matchs 1 contre 1 connectés (admin et user), les codes `VERIF2` et `7G707VZ5`. `make rebuild` les
efface.

Incident : un premier `docker compose up -d --build` sans `-p hubscore-dev-2` a créé un projet `dev-2` (conteneurs,
volumes, image), qui n'a pas pu démarrer (port 5432 pris). Je l'ai supprimé entièrement (`docker compose -p dev-2 down
-v --rmi local`) ; rien d'autre n'a été touché.

## À faire par l'utilisateur

- [x] Rôles `ADMIN` et `USER` : vérifiés avec de vrais jetons (voir ci-dessus).
- [x] Constat optionnel de la revue : corrigé dans cette PR (`3f6dc0b`).
- [ ] Optionnel : créer un code depuis l'écran admin de kicker-app pour voir le message de succès (`201`, aucun
  changement attendu côté front).

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** (1re vérification, P3) : absence de `Location` à la création d'un code (écart
  accepté, Q4).
- **Mis à jour dans `docs/tech-debt.md`** : la ligne springdoc 2.5 / Spring Boot 3.4 n'est plus « À confirmer » :
  `/v3/api-docs` renvoie `500` (`NoSuchMethodError` sur `ControllerAdviceBean`).
- **Retiré de `docs/tech-debt.md`** (pendant l'implémentation) : utilisateur courant non résolu
  (`@AuthenticationPrincipal Users`), compteur d'usages jamais mis à jour ; `resolveCode` retiré de la ligne
  « `RuntimeException` en `400` » ; ici, OpenAPI de `POST /api/v1/kicker/matches` en `200` (corrigé, `3f6dc0b`).
- **Doc mise à jour** : contrôlée contre le diff (`api.md`, `elo-and-stats.md`, `persistence.md`, `api-design.md`,
  `testing.md`, `glossary.md`, `tech-debt.md`) ; rien ne manque. Aucune variable ni configuration nouvelle. Aucun
  fichier de doc du diff au-delà de 200 lignes (le plus long : `api-design.md`, 159).
- **Raccourcis** : aucun `shortcut:` ajouté dans le code par la branche.
