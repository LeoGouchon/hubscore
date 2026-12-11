# Rapport de vérification : Succès

- **Statut** : bloqué (cycle des statuts : `specs/README.md`)
- **Révision** : rouvert le 2026-12-11 par la révision du brief (top 2 et top 3 de saison) : vérification à refaire après l'implémentation.
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...93efcc1` (revue sur `4ab6e17`, puis la correction `93efcc1`)

## Verdict

Prêt après la checklist ci-dessous. Tous les critères d'acceptation sont prouvés par les tests et vérifiés en
conditions réelles, `ADMIN` compris. Il reste les droits `USER`, la CI et deux contrôles de production. La revue n'a
trouvé aucun constat à corriger. Un bug qui existait déjà (compteur du code d'accès) est ajouté à la dette P1.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré, 2026-12-10) | `BUILD SUCCESS`, 176 tests, 0 échec, 0 erreur, 0 ignoré ; les 7 classes Testcontainers ont tourné (`KickerEloRepositoryTests` 3, `KickerEloSeasonalRepositoryTests` 5, `KickerMatchRepositoryTests` 6, `KickerPlayerAchievementRepositoryTests` 3, `KickerAchievementEvaluationServiceDefaultCatchUpTests` 3, `KickerMatchServiceDefaultAchievementTests` 8, `KickerMatchServiceDefaultEloRecalculationTests` 3) ; 43,8 s |
| `./mvnw -B test` (Docker démarré, après la correction `93efcc1`) | `BUILD SUCCESS`, 176 tests, 0 échec, 0 erreur, 0 ignoré ; 53,8 s |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| `GET …/achievements` : `200` sans jeton, 7 succès dans l'ordre ; `404` joueur inconnu ; `400` générique | Tests : `KickerAchievementControllerTests` (3, filtres de sécurité actifs), `KickerAchievementServiceDefaultTests.should_return_catalogue_in_order_with_levels_and_dates`. `curl` : Colin Dalaska → `200`, 7 succès dans l'ordre du catalogue ; UUID inconnu → `404` `{"message":"Player not found","errors":{}}` ; `abc` → `400` `{"message":"Invalid value for parameter 'playerId'","errors":{}}` | ok |
| Joueur sans match : tout le catalogue au niveau 0, sans date | `should_return_empty_catalogue_when_player_has_no_achievement` ; `curl` Colin Dalaska : `level` 0 partout, `currentValue` 0 (`null` pour `ELO_PEAK`), tous les `unlockedAt` à `null` | ok |
| Match qui franchit un seuil : niveau et valeur aussitôt, datés du match | Tests : `should_unlock_level_dated_from_tenth_match_when_match_is_created` (PostgreSQL), `should_calculate_elo_in_order_and_evaluate_match_players_after_commit`, `should_create_match_with_code_and_mark_code_used`. `curl` : `POST /matches/public` code `PUBLIC`, Niki Lauda (9 matchs) contre Colin Dalaska → `201` ; `GET` : `MATCHES_PLAYED` niveau 1, valeur 10, `unlockedAt` `2026-12-10T17:50:02.495Z` = `createdAt` du match. Chemin connecté : même code (test), checklist | ok |
| Échec de l'évaluation après un match : match gardé, requête réussie, réparation au prochain déclenchement | `should_keep_match_and_elo_when_evaluation_fails_after_creation` (PostgreSQL), `should_repair_achievements_at_next_match_after_failed_evaluation`, `should_log_and_swallow_failure_when_evaluation_after_match_fails` | ok |
| Suppression : tous les joueurs réévalués, niveau retiré même hors du match, tout ou rien | `should_realign_every_player_when_match_is_deleted` et `should_keep_match_when_evaluation_fails_during_deletion` (PostgreSQL), `should_propagate_failure_when_evaluation_fails_during_recalculation`. Conditions réelles avec le compte `ADMIN` du seed : `DELETE` du match de test → `204` en 330 ms, match retiré ; Niki Lauda revient à `MATCHES_PLAYED` niveau 0 et valeur 9, `ELO_PEAK` `null`. Toute la table des succès est identique à son état d'avant la création du match. Seule exception : Colin Dalaska garde 7 lignes à valeur 0 et ne revient pas à « aucune ligne », pour une réponse d'API identique. `POST /recalculate-elo` → `200` en 219 ms, succès inchangés `version` comprise. Sans jeton → `401` | ok |
| Podium de fin de saison, ex æquo compris, au plus une heure après la frontière, daté de la frontière ; saison en cours exclue | Tests à horloge fixée : `should_award_last_finished_season_podium_dated_at_season_end`, `should_award_podium_of_season_ending_at_current_instant`, `should_exclude_current_season_from_podiums`, `KickerAchievementSchedulerTests` (cron horaire) ; comparaison au classement affiché : `KickerEloSeasonalRepositoryTests` (5, PostgreSQL). Conditions réelles, comparé à `GET /stats/season/{year}/{quarter}` : T2 2026 Hamilton / Zidane / Rabiot, daté `2026-07-01T00:00:00Z` ; T3 2026 Zidane / Sarkozy / Hamilton et Rabiot ex æquo 3e, daté `2026-10-01T00:00:00Z` ; T4 2026 (en cours) : rien. T1 2026 : le classement affiché n'a **aucun** joueur classé (9 matchs au plus), donc aucun podium ; le brief en annonçait un, son relevé du seed était inexact, la règle est conforme | ok |
| Sommet d'ELO : l'ELO des 9 premiers matchs est ignoré | `EloPeakAchievementRuleTests` (`should_ignore_elo_before_tenth_match`, `should_return_null_value_when_less_than_ten_matches`) ; `curl` Niki Lauda : `ELO_PEAK` `null` à 9 matchs, `1490` après le 10e (ELO après ce match) | ok |
| Rattrapage au déploiement : dates historiques, idempotent, seuil réaligné, échec sans blocage | `KickerAchievementEvaluationServiceDefaultCatchUpTests` (PostgreSQL : historique, second passage sans changement, podium), `should_realign_levels_when_thresholds_change`, `should_log_and_swallow_failure_when_catch_up_fails`. Conditions réelles : `make rebuild` → `V21` appliquée, 189 agrégats (27 joueurs × 7) et 194 niveaux ; redémarrage de l'API → lignes identiques, `version` comprise (aucune écriture) | ok |
| Ajouter un succès = une règle et ses tests, sans migration | `should_evaluate_store_and_return_rule_added_only_in_test` (PostgreSQL, règle ajoutée dans le test seul) | ok |
| Aucun endpoint n'écrit de succès | Diff : un seul mapping ajouté, `@GetMapping("/{playerId}/achievements")` ; `SecurityConfig` inchangé ; `POST`, `PUT`, `PATCH`, `DELETE` sur la route → `401` | ok |
| ELO et contrats existants inchangés | `should_compute_same_elo_at_creation_as_full_recalculation`, tests existants verts. Conditions réelles : ELO global (1476 → 1490, 1500 → 1486) et saisonnier du match créé identiques après redémarrage (recalcul complet du profil `dev`) ; `201`, `Location` et corps de la création inchangés | ok |
| `./mvnw -B test` vert avec Docker, CI de la PR verte | Voir Preuves automatiques. CI : pas encore de PR | ok ; CI non vérifiée |
| Documentation à jour | Diff de `docs/` relu : `api.md`, `achievements.md`, ADR 0008, glossaire, `add-an-achievement.md`, sommaires, `tech-debt.md` (création hors façade et `@EnableScheduling` sans tâche retirés, erreurs de Spring MVC en partie traitées), `elo-and-stats.md` et `overview.md` | ok |

## Revue de code

Sous-agent indépendant sur `origin/dev...4ab6e17`, verdict « prêt » : aucun constat à corriger. Ses cinq points de
vigilance sont OK : transaction de `createMatchWithCode`, évaluation avant le rafraîchissement de la vue, ordre
global puis saisonnier, passage horaire à la frontière, `ELO_PEAK` à `null` sous 10 matchs. Il a aussi vérifié
`afterCommit` + `REQUIRES_NEW` (un échec ne change pas le `201`), le verrou (pas de deadlock), le démarrage (échec
absorbé), l'idempotence (`@Version` inchangé) et le handler `400` (aucune valeur saisie dans la réponse). Chaque
constat ci-dessous a été relu dans le code.

- **Corrigés** :
    - **Optionnel 2**. `KickerPlayerAchievements.level()` n'était appelé que par ses tests :
      `KickerAchievementResponseDTO.of` recalcule le même maximum. La méthode et ses assertions sont retirées, et le
      test du cas « aucun niveau » vérifie maintenant la valeur. Le niveau 0 reste couvert côté DTO
      (`should_return_empty_catalogue_when_player_has_no_achievement`). Commit `93efcc1`
      (`refactor(kicker): remove unused level accessor from player achievements`). Preuve : `./mvnw -B test` (Docker)
      → `BUILD SUCCESS`, 176 tests, 0 échec, 0 erreur, 0 ignoré.
- **Non traités**, reportés dans `docs/tech-debt.md` sur décision de l'utilisateur :
    - **À améliorer 1**. La création par code d'accès n'a pas de test d'intégration. `createMatchWithCode` n'est
      couverte que par un test Mockito (`KickerMatchServiceDefaultPublicCreateTests`), qui ne voit ni la frontière de
      transaction ni le bug de `usage_count`. Le `curl` de cette vérification couvre le chemin. Le test est ajouté à
      l'action de la ligne P1 du code d'accès, pour l'écrire avec sa correction.
    - **Optionnel 3**. `WINS` compte `ownScore > opponentScore` (`PlayedMatch.won()`), la fiche joueur
      `player_score = 10`. Les deux définitions sont identiques pour tout match conforme au glossaire (premier à
      10 buts), mais divergent pour un score hors règle (11-7), que l'API accepte aujourd'hui. L'écart est noté dans la
      ligne P3 de `KickerMatchRequestDTO`, dont l'action (valider le score à 10) le résout.
- **Risques relevés, non mesurables ici** :
    - `kicker_matches.created_at` est nullable depuis `V3`. Une ligne nulle en production ferait échouer le rattrapage
      et chaque évaluation de ses joueurs (elle casse déjà le recalcul de l'ELO). Le constructeur de `KickerMatches`
      remplit toujours la date : seules d'anciennes lignes sont concernées. Le contrôle est dans la checklist.
    - Pendant l'`afterCommit`, une création tient deux connexions (celle de la requête, gardée par `open-in-view`, et
      celle de `REQUIRES_NEW`). Le pool de production en a 5 (`DB_POOL_MAXIMUM_SIZE`). Cinq créations commitées au même
      instant pourraient l'épuiser pendant 30 s : la réponse est lente, puis l'évaluation échoue, ce qui est journalisé
      et réparé au déclenchement suivant. C'est peu probable vu l'usage, et ça disparaît avec `open-in-view: false`
      (dette P2 existante).

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| Démarrage (`make rebuild`, projet `hubscore-feat-achievement`, base neuve) | `pong` en ~14 s ; 21 migrations dont `V21__create_kicker_player_achievements` ; `DevBootstrapRunner` (ELO + succès) 0,5 s, puis rattrapage 0,06 s ; aucune erreur dans les logs |
| Endpoint public | `200`, `404`, `400` conformes au brief (voir critères) |
| Création par code d'accès (point de vigilance 1) | `201`, succès de Niki Lauda évalués après le commit englobant. **Constat hors périmètre** : `usage_count` du code `PUBLIC` reste à 0 et `last_used_at` vide. Bug déjà présent sur `dev` (le `entityManager.clear()` de l'ELO saisonnier détache le code avant `markUsed()`), ajouté à la dette P1 |
| Endpoints protégés sans jeton | `DELETE /matches/{id}`, `POST /matches/recalculate-elo`, `POST /matches` → `401` ; code d'accès invalide → `401` |
| Endpoints protégés avec un jeton `ADMIN` | identity server lancé en local (`http://localhost:8081`, projet Docker `identity-server`). L'agent s'est connecté avec le compte `admin@gmail.com` du seed de dev, à la demande explicite de l'utilisateur (le profil prévoit d'habitude un jeton fourni par l'utilisateur), en Authorization Code + PKCE (client `kicker-client`, audience `https://backend.api.default/`). `DELETE` du match de test → `204` ; `POST /recalculate-elo` → `200` (voir critères) |
| Endpoints protégés avec un jeton `USER` | Non vérifié : jeton du compte `user@gmail.com` obtenu, mais les appels ont été refusés par le mode de permission de l'agent (`DELETE` sur un match réel du seed). Reste dans la checklist |
| Base | Tables `kicker_player_achievements` et `kicker_player_achievement_levels` créées ; après la création : seules les lignes de Niki Lauda et Colin Dalaska changent ; redémarrage idempotent |
| Podiums du seed | Conformes au classement affiché (voir critères) |
| Durées (volume de dev, 29 joueurs) | Recalcul complet ELO + succès 0,4 à 0,5 s au démarrage, 219 ms par `POST /recalculate-elo` ; suppression 330 ms ; rattrapage 0,05 s |
| Profil `dev` : double évaluation au démarrage (point 5 du journal) | Confirmée dans les logs (`DevBootstrapRunner` puis rattrapage), sans effet sur les données |

## À faire par l'utilisateur

- [ ] **`USER`** ou **`MODERATOR`** (seed : `user@gmail.com`) :
    - `POST /api/v1/kicker/matches` → `201`, et les succès des joueurs du match sont à jour ;
    - `DELETE /api/v1/kicker/matches/{id}` et `POST /api/v1/kicker/matches/recalculate-elo` → refusés (`403`, ou
      `400` tant que la dette P1 du handler n'est pas corrigée), et le match est toujours là.
- [ ] **Production**, si la feature est déployée avant : le 1er janvier 2027 après 1 h UTC, le podium du T4 2026 est présent, daté `2027-01-01T00:00:00Z`.
- [ ] **Avant le déploiement en production** : `SELECT count(*) FROM kicker_matches WHERE created_at IS NULL` doit renvoyer 0.
- [ ] **CI** de la PR verte.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** :
    - P1 : le compteur d'utilisation d'un code d'accès n'est jamais écrit (bug existant, constaté en conditions
      réelles). Le test d'intégration de `createMatchWithCode` (constat de revue 1) est ajouté à son action.
    - P3 : l'écart entre `WINS` et les victoires de la fiche pour un score hors règle (constat de revue 3), ajouté à
      la ligne de `KickerMatchRequestDTO`.
- **Retiré de `docs/tech-debt.md`** : déjà fait pendant l'implémentation (création hors façade, `@EnableScheduling` sans tâche).
- **Doc mise à jour** : rien à compléter ; aucun fichier de `docs/` du diff ne dépasse 200 lignes.

**Données de test en local**, dans le projet Docker `hubscore-feat-achievement` (`make rebuild` les efface) :

- le match `39c07be1-2e2b-40e1-9538-77deebbea322` (Niki Lauda 10 – 5 Colin Dalaska), créé puis supprimé ;
- les 7 lignes de succès à 0 de Colin Dalaska, qui restent.

Deux sessions ont aussi été ouvertes sur l'identity server local (admin et user du seed). Leurs jetons expirent
après 10 minutes.
