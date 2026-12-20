# Rapport de vérification : chance de victoire par l'écart de buts

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...438d752`

## Verdict

Prêt pour la PR. Les 14 critères d'acceptation sont prouvés, rôles `ADMIN` et `USER` compris (jetons de l'identity
server de dev) ; la revue indépendante ne trouve aucun constat à corriger. Reste le contrôle en production après le
déploiement (checklist).

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré, 2026-12-18) | `BUILD SUCCESS` : 224 tests, 0 échec, 0 erreur, 0 ignoré. Tests PostgreSQL exécutés : `KickerMatchServiceDefaultWinChanceTests` 7/7, `KickerMatchWinChanceRepositoryTests` 3/3, `KickerMatchRepositoryTests` 7/7, `KickerMatchServiceDefaultEloRecalculationTests` 3/3 (référence de l'ELO inchangée) |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| Calcul Java = script de référence à 1e-6 sur le scénario figé | `WinChanceCalculatorServiceDefaultTests.should_match_reference_script_on_frozen_scenario` (10 matchs, valeurs de `reference.py`) | ok |
| Jamais `NaN`, dans [0,01 ; 0,99], somme 1, 0,5 au premier match, symétrie, même instant ignoré, écart plafonné à 20 | Calculateur : `should_stay_finite_and_strictly_between_zero_and_one`, `should_return_half_when_history_is_empty`, `…_all_players_are_new`, `should_swap_chances_when_teams_are_swapped`, `should_ignore_matches_played_at_same_instant_or_later`, `should_cap_goal_difference_at_twenty`, `should_approximate_normal_cdf_within_1e_7` ; borne : `KickerWinChanceServiceDefaultTests.should_clamp_chance_between_one_and_ninety_nine_percent` ; contrainte SQL : `should_reject_win_chance_out_of_bounds` | ok |
| Recalcul = valeurs de référence ; suppression qui recalcule les matchs suivants ; création = recalcul | `KickerMatchServiceDefaultWinChanceTests` (PostgreSQL) : `should_store_reference_win_chances_when_recalculating`, `should_recalculate_following_matches_when_deleting_a_match`, `should_store_same_chance_at_creation_as_after_recalculation` ; en conditions réelles, match créé puis redémarrage : chance identique au bit près | ok |
| Recalcul de toutes les chances à chaque démarrage (manquantes remplies, valeur fausse corrigée) | `should_recalculate_only_win_chances_at_startup` (PostgreSQL) ; `make dev` : 1 502 matchs sans aucune ligne → 1 502 lignes après redémarrage. Production : checklist ci-dessous | ok (prod : checklist) |
| Échec au démarrage journalisé, démarrage maintenu, valeurs précédentes gardées | `KickerWinChanceSchedulerTests.should_log_and_swallow_failure_when_startup_recalculation_fails` ; une seule transaction (`recalculateWinChances` `@Transactional`, appelé par le proxy) | ok |
| Match sans ligne de chance listé avec une chance vide, sans `500` | `should_list_match_without_win_chance_row` (PostgreSQL) ; `make dev` : base sans aucune ligne → liste `200`, chances `null` | ok |
| Lecture sans calcul ; chance indépendante du filtre, de la page, du tri | `KickerMatchServiceDefaultTests.should_return_same_win_chance_whatever_filter_page_and_order`, `should_read_stored_win_chance_*` (`verifyNoInteractions` sur la façade) ; `make dev` : 7 détails échantillonnés = liste | ok |
| Liste et détail en `200` sans jeton ; aucune route `permitAll`, aucune action réservée nouvelle | `KickerMatchControllerTests.should_list_matches_without_token`, `should_return_match_without_token` (filtres de sécurité actifs) ; diff : `SecurityConfig` et controllers non modifiés | ok |
| Nouvelle chance meilleure que l'actuelle sur le vrai historique (rejeu unique) | Voir « Rejeu » ci-dessous : écart Java/Python 3,9e-15, Brier 0,1768 sur 1 094 matchs (0,2057 pour l'ancienne chance) | ok |
| Aucune donnée de production dans le dépôt | `git ls-files specs/win-chance-goal-difference/analysis` : scripts seulement ; `data/` ignoré (`analysis/.gitignore`) ; `load_local.py` remplace les noms par « Player <n> » | ok |
| Conditions réelles : historique public dans [0,01 ; 0,99] de somme 1, création `PUBLIC` en `201` relue à l'identique, valeurs identiques après redémarrage, une ligne par match | Voir « Vérification en conditions réelles » | ok |
| Recalcul complet, chances comprises, sous 3 s sur ~1 500 matchs | `make dev`, 1 502 matchs réels : recalcul complet (`[DEV]`, ELO + chances + succès) **1,01 s** ; chances seules au démarrage **0,22 s** | ok |
| Suppression réelle d'un match, chances suivantes recalculées | `make dev`, jeton `ADMIN` : `DELETE` → `204` ; ligne de chance partie ; 618 matchs antérieurs inchangés, les 5 suivants changés (dont 3 sans joueur commun) ; `recalculate-elo` → `200`, 0 chance changée sur 623 | ok |
| Doc à jour (calcul et « Visibilité de l'ELO », persistance, API, ADR 0009) | `docs/architecture/elo-and-stats.md`, `persistence.md`, `api.md`, `docs/conventions/persistence.md`, `testing.md`, `docs/glossary.md`, ADR 0009 « Accepté » et au sommaire | ok |

### Rejeu sur le vrai historique

Matchs de production relus le 2026-12-18 par l'API publique sans jeton (`node fetch.mjs` : 1 502 matchs, 31 joueurs),
chargés dans la base locale de `make dev` (`load_local.py`, noms remplacés), chances calculées au démarrage, puis
relues **une par une** par `GET /api/v1/kicker/matches/{id}` (script ponctuel, hors dépôt) et comparées par
`check.py` :

| Mesure | Résultat | Attendu |
| ------ | -------- | ------- |
| Chances vides | 0 | 0 |
| Écart max chance publiée / `margin_strict` bornée | 3,9e-15 | ≤ 1e-6 |
| Brier de la chance publiée, 5 dernières saisons (1 094 matchs) | **0,1768** | ≤ 0,180 |
| Brier de l'ancienne chance (production), mêmes matchs | 0,2057 | 0,205 |
| Chances à exactement 0,5 | 98 (les matchs importés au même instant) | 98 |

La procédure du README (relecture par la liste paginée) donne un faux écart de 0,109 : la pagination locale renvoie
1 475 identifiants uniques sur 1 502 (ordre instable des 98 matchs du même instant). Voir la revue, constat 5.

## Revue de code

Revue par un sous-agent à contexte neuf sur `origin/dev...438d752` : **verdict « prêt »**, aucun constat à corriger.
Points de vigilance du plan : tous ok (écriture du match en attente avant la lecture JPQL, date relue identique au bit
près, base vide sans erreur, filtres de sécurité actifs, cascade puis recalcul à la suppression). Chaque constat a été
relu dans le code.

- **Corrigés** :
    - 3 : `docs/architecture/api.md`, la ligne `DELETE /api/v1/kicker/matches/{id}` mentionne désormais le recalcul des
      chances (contrôle de la doc, étape 7). Doc seule : la preuve `./mvnw -B test` reste valable.
- **Non traités** (optionnels, écartés à la validation, reportés dans `docs/tech-debt.md`) :
    1. `WinChanceCalculatorServiceDefaultTests.should_weigh_each_player_of_a_pair_by_half` passerait aussi avec un poids
       de 1 par joueur (0,776 au lieu de 0,741, toujours entre 0,5 et le 1 contre 1). Les duos sont prouvés par le test
       de référence (S3, S5, S7, S10 à 1e-6). Correction : une ligne qui vérifie que `[A, A]` contre `[B, B]` vaut
       `[A]` contre `[B]`.
    2. Javadoc de `WinChanceCalculatorService.winChanceTeamA` : « strictly between 0 and 1 », alors que `normalCdf`
       rend exactement 0 ou 1 au-delà de 8 écarts-types (atteignable avec des scores valides). Sans effet aujourd'hui
       (borne avant stockage) ; à corriger avant le futur endpoint de prédiction : « between 0 and 1, to be clamped
       before publishing ».
    4. `analysis/README.md`, section « Rejeu » : `make build && make dev` échoue sur une base de dev antérieure à V22
       (seed `V9999` déjà appliqué, voir `docs/getting-started.md`) ; remplacer par `make rebuild`.
    5. Même section (constaté pendant le rejeu) : `docker compose exec` sans `COMPOSE_PROJECT_NAME` ne trouve pas les
       conteneurs dans un worktree (projet `hubscore-<worktree>`, exporté par le `Makefile` seulement) ; la relecture
       par la liste paginée (`fetch.mjs`) renvoie des doublons à cause des 98 matchs du même instant et fausse
       `check.py` (écart 0,109). Correction : relire chaque match par son détail, comme l'a fait ce rejeu
       (`fetch.mjs` qui prend la liste des identifiants de `data/matches.json`).

## Vérification en conditions réelles

`make build && make dev` sur le code de `438d752`, base neuve, Docker 29.1.3.

| Vérification | Résultat |
| ------------ | -------- |
| Démarrage, `GET /api/v1/ping` | `pong` ; V22 appliquée (`flyway_schema_history`, succès) ; logs : `[DEV]` recalcul 0,58 s puis `Win chance recalculation finished` |
| Base (données de dev, 623 matchs) | 623 lignes `kicker_match_win_chances`, aucune manquante, min 0,01, max 0,99 |
| Historique public sans jeton (toutes les pages) | `200` ; 623 matchs, 0 chance vide, 0 hors bornes, `|A + B − 1|` max = 0 ; 7 détails échantillonnés identiques à la liste |
| Création par code `PUBLIC` sans jeton | `201`, `Location` ; chance 0,688696813001388 / 0,311303186998612, relue à l'identique par le détail |
| Redémarrage (deux recalculs de démarrage) | 624 chances identiques au bit près, celle du match créé comprise |
| Routes protégées sans jeton | `DELETE /matches/{id}`, `POST /matches/recalculate-elo`, `POST /matches` → `401` ; code révoqué `DISABLED` → `401` ; détail inconnu → `404` |
| Base sans aucune ligne de chance (1 502 matchs chargés) | liste `200`, chances `null` ; après redémarrage : 1 502 lignes, aucune manquante |
| Rejeu et durée sur 1 502 matchs réels | voir le rejeu et le critère des 3 s ci-dessus |
| Jetons | identity server de dev lancé à côté (`identity-server`, `make up`, port 8081) ; connexion PKCE du client `kicker-client` avec les comptes du seed (`admin@gmail.com`, `user@gmail.com`), avec l'accord explicite de l'utilisateur pour cette session ; `sub` = `identity_user_id` du seed hubscore, audience `https://backend.api.default/` |
| `USER` | `POST /matches` → `201`, chances 0,7917 / 0,2083 ; `DELETE /matches/{id}` et `POST /recalculate-elo` → refusés, mais en `400` `"Access Denied"` au lieu de `403` (dette P1 connue, désormais constatée) ; le match reste en place |
| `ADMIN` | `DELETE` d'un match suivi de 5 autres → `204`, détail en `404`, 623 lignes, aucune vide ; matchs antérieurs inchangés, les 5 suivants recalculés, même sans joueur commun ; `POST /recalculate-elo` → `200`, 0 chance changée |

Données de test créées en local : un match `9abf5a31-…` (code `PUBLIC`), puis base remplacée par les matchs de
production anonymisés ; base reconstruite, puis un match créé par `USER` (`bbb5bd84-…`) et un match supprimé par
`ADMIN` (`cd9fb981-…`). La base locale a été reconstruite par `make rebuild` à la fin de la vérification (623 matchs de dev, 623 chances). Les
matchs relus restent dans `analysis/data/` (ignoré par Git), avec le script de relecture par détail, hors dépôt :
`C:\Users\leogo\AppData\Local\Temp\claude\s\174919984074\scratchpad\fetch_detail.mjs`.

## À faire par l'utilisateur

- [ ] **Production, après le déploiement** : log `Win chance recalculation finished` au démarrage ; l'historique
  public de kicker-app affiche une chance sur chaque match.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** :
    - P3 : le raccourci `shortcut:` de `WinChanceCalculatorServiceDefault` (calcul direct en O(n²), 0,22 s pour
      1 502 matchs), à revoir vers 10 000 matchs ou au-delà de 3 s ;
    - P1, ligne existante « Ordre des matchs enregistrés au même instant » : la liste paginée peut renvoyer un match en
      double et en omettre un autre (constaté pendant le rejeu) ;
    - P1, ligne existante « Le refus d'un `@PreAuthorize` … `400` au lieu de `403` » : « à confirmer » remplacé par le
      constat de `make dev` avec un jeton `USER` ;
    - P3 : Javadoc et test du poids des duos du calculateur (constats 1 et 2) ;
    - Outillage : procédure de rejeu du README d'analyse (constats 4 et 5).
- **Écarts acceptés non reportés** : la clé `match_id` sans identifiant généré est désormais écrite comme exception
  dans `docs/conventions/persistence.md` (plus un écart) ; l'abandon du seuil de 10 matchs pour la chance est une
  règle métier documentée (`elo-and-stats.md`, ADR 0009), pas un écart au code.
- **Retiré de `docs/tech-debt.md`** : rien (la feature ne corrige aucun point listé).
- **Doc mise à jour** : `docs/architecture/api.md` (ligne `DELETE`). Le reste de l'étape « Documenter » était fait
  pendant l'implémentation : `elo-and-stats.md` (chance de victoire, « Visibilité de l'ELO »), `persistence.md`
  (architecture et conventions), `testing.md`, `glossary.md`, ADR 0009 au sommaire. Aucun fichier de doc du diff ne
  dépasse 200 lignes (le plus long : `glossary.md`, 155).

## Corrections après validation

À la demande de l'utilisateur, après la validation du rapport, les points ajoutés à la dette pendant cette phase ont
été corrigés, sauf le raccourci O(n²) : il est assumé tant que le recalcul reste sous le seuil (0,22 s aujourd'hui), et
passer en incrémental est un vrai chantier.

| Point de dette | Correction | Preuve |
| -------------- | ---------- | ------ |
| Ordre des matchs du même instant (P1) | `547b225` : tri par `created_at` puis `id` dans le recalcul de l'ELO (`getAllByOrderByCreatedAtAsc`) et dans la liste (`getMatches`) | `should_read_matches_for_elo_recalculation_by_date_then_id` (PostgreSQL ; échoue sans le départage), `should_sort_matches_by_date_then_id_when_listing` ; `make dev` sur les 1 502 matchs réels : relecture paginée à 1 502 identifiants uniques (1 475 avant) ; référence ELO inchangée et verte |
| Refus de `@PreAuthorize` en `400` (P1) | `8e669cf` : `GlobalExceptionHandler.rethrowSecurityException` relance `AccessDeniedException` et `AuthenticationException` (ADR 0006) ; `spring-security-test` ajouté en scope `test` (recette de `add-an-endpoint.md`) | `KickerMatchControllerTests` : `USER` → `403` sur `DELETE` et `recalculate-elo` (`400` sans le handler), `ADMIN` → `204`, sans jeton → `401` ; `make dev`, jeton `USER` réel → `403`, `403`, sans jeton `401` |
| Javadoc et test du poids des duos (P3) | `08183c0` : Javadoc « between 0 and 1 … clamp it before publishing » ; `[A, A]` contre `[B, B]` vaut `[A]` contre `[B]` à 1e-12 | le test échoue avec un poids de 1 par joueur |
| Procédure de rejeu (Outillage) | `6ecbc57` : `make rebuild`, `COMPOSE_PROJECT_NAME` exporté, contrôle `unique` = `n` | procédure rejouée telle qu'écrite : 1 502 matchs uniques, écart 3,9e-15, Brier 0,1768, 0 chance vide |
| Créations simultanées (limite du brief, relevée par `/code-review`) | `createMatch` prend `lockForEloRecalculation` avant de dater le match : le second attend le commit du premier et le voit | `should_lock_matches_table_until_commit_when_creating_a_match` (PostgreSQL) et l'ordre verrou → `save` → façade dans `should_create_match_through_facade` ; les deux échouent sans le verrou |
| Match sans date (relevé par `/code-review`) : une seule ligne `created_at` à `NULL` ferait échouer toute création et tout recalcul | `V23__make_kicker_matches_created_at_not_null.sql`, sans remplissage (un match sans date ne se place pas dans l'historique) ; entité `nullable = false` | `should_refuse_match_without_date` (PostgreSQL ; échoue sans `V23`) |

- **Preuve automatique** : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 230 tests, 0 échec, 0 erreur,
  0 ignoré.
- **Contrat** : un refus de droits sort désormais en `403` au lieu de `400`. kicker-app ne teste nulle part le statut
  d'un refus (sa page « 403 » est une protection de route côté interface) : aucun impact.
- **Effet en production** : au premier recalcul après le déploiement, l'ELO des 98 matchs importés au même instant
  peut changer une dernière fois (ordre désormais fixé par `id`), puis il ne bouge plus d'un recalcul à l'autre.
- **Dette** : les trois lignes correspondantes sont retirées de `docs/tech-debt.md`, et la ligne « Tests » est mise à
  jour (droits testés sur `KickerMatchController`). Doc : `overview.md` (tableau des erreurs), `api-design.md` et
  `testing.md` (états), `add-an-endpoint.md`, `elo-and-stats.md` et `api.md` (ordre date puis `id`).
- Ces corrections n'ont pas eu de revue indépendante : `/code-review` avant la PR est recommandé.
