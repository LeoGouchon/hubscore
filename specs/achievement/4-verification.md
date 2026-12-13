# Rapport de vérification : Succès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Révision** : troisième vérification, le 2026-12-13, après la révision du brief (part des joueurs par niveau,
  tâche 10). Preuves automatiques, revue et conditions réelles refaites pour la révision. Les critères que la révision
  ne touche pas gardent les preuves en conditions réelles du 2026-12-11 ; leurs tests restent verts dans la suite
  fraîche.
- **Révision** : seconde vérification, le 2026-12-11, après la révision du brief (top 2 et top 3 de saison, tâche 9).
  Toutes les étapes sont refaites ; les preuves de la première vérification (2026-12-10) ne sont reprises que là où
  c'est dit, pour du code que la révision n'a pas touché.
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...853cc46` (code jusqu'à `b36560b`, test `853cc46` ; la vérification précédente s'arrêtait à
  `ee12ba5`)

## Verdict

Prêt après la checklist ci-dessous. La révision du 2026-12-13 (part des joueurs par niveau, `unlockedRatio`) est
prouvée par les tests et en conditions réelles : l'API reconstruite seule sur la base de dev, intacte, renvoie pour
les 48 niveaux les parts du comptage SQL, identiques pour un joueur sans match. La revue indépendante conclut
« prêt » : aucun constat à corriger ni à améliorer ; un optionnel, corrigé à la demande de l'utilisateur
(`853cc46`, test seul). kicker-app affiche déjà la part sur cette API.

Vérification du 2026-12-11 (top 2 et top 3 de saison) : prouvée par les tests et en conditions réelles. Le retrait
des anciens codes est constaté sur la base qui les contenait, et les valeurs du brief sur le seed qu'il décrit. Sa
revue conclut « prêt » : un constat à améliorer, reporté en dette P3 ; deux optionnels, l'un ignoré, l'autre traité
dans la doc. Il reste les droits `USER`, la CI et deux contrôles de production.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré, 2026-12-13, sur `a0b6fba`) | `BUILD SUCCESS`, 188 tests, 0 échec, 0 erreur, 0 ignoré, 45,2 s. Les 7 classes Testcontainers ont tourné : `KickerEloRepositoryTests` 4, `KickerEloSeasonalRepositoryTests` 5, `KickerMatchRepositoryTests` 6, `KickerPlayerAchievementRepositoryTests` 4, `KickerAchievementEvaluationServiceDefaultCatchUpTests` 4, `KickerMatchServiceDefaultAchievementTests` 9, `KickerMatchServiceDefaultEloRecalculationTests` 3. Nouveaux : `AchievementUnlockRatiosTests` 3, `KickerAchievementServiceDefaultTests` 4 (un de plus). Les lignes `ERROR` du log viennent des tests des cas d'échec (contrainte d'unicité, rattrapage et passage horaire en échec, évaluation en échec après un match) |
| `./mvnw -B test` (Docker démarré, 2026-12-11) | Vérification précédente : `BUILD SUCCESS`, 181 tests |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| `GET …/achievements` : `200` sans jeton, 7 succès dans l'ordre ; `404` joueur inconnu ; `400` générique | Tests : `KickerAchievementControllerTests` (3, filtres de sécurité actifs), `KickerAchievementServiceDefaultTests`. `curl` après `make rebuild` : Colin Dalaska → `200`, `MATCHES_PLAYED, WINS, DISTINCT_PARTNERS, ELO_PEAK, SEASON_CHAMPION, SEASON_TOP_TWO, SEASON_TOP_THREE` ; UUID inconnu → `404` `{"message":"Player not found","errors":{}}` ; `abc` → `400` `{"message":"Invalid value for parameter 'playerId'","errors":{}}`. Refait le 2026-12-13 après la reconstruction de l'API : mêmes `404` et `400`, même ordre des 7 succès | ok |
| Joueur sans match : tout le catalogue au niveau 0, sans date | `should_return_empty_catalogue_when_player_has_no_achievement` ; `curl` Colin Dalaska : `level` 0 et `currentValue` 0 partout (`null` pour `ELO_PEAK`), 48 `unlockedAt` sur 48 à `null` ; seuils du top 2 `[1,3,5,8,12]` et du top 3 `[1,3,5,10,15]` | ok |
| Match qui franchit un seuil : niveau et valeur aussitôt, datés du match | Tests : `should_unlock_level_dated_from_tenth_match_when_match_is_created` (PostgreSQL), `KickerEloRecalculationServiceDefaultTests`, `KickerMatchServiceDefaultPublicCreateTests`. `curl` : `POST /matches/public` code `PUBLIC`, Niki Lauda (9 matchs) 10 – 5 Colin Dalaska → `201` en 0,14 s, `Location` présent ; `GET` : `MATCHES_PLAYED` niveau 1, valeur 10, `unlockedAt` `2026-12-11T14:51:30.762Z` = `createdAt` du match. Chemin connecté : même code (test), checklist | ok |
| Échec de l'évaluation après un match : match gardé, requête réussie, réparation au prochain déclenchement | `should_keep_match_and_elo_when_evaluation_fails_after_creation` (PostgreSQL), `should_repair_achievements_at_next_match_after_failed_evaluation`, `KickerEloRecalculationServiceDefaultTests` (échec journalisé, jamais propagé) | ok |
| Suppression : tous les joueurs réévalués, niveau retiré même hors du match, tout ou rien | `should_realign_every_player_when_match_is_deleted` et `should_keep_match_when_evaluation_fails_during_deletion` (PostgreSQL). Conditions réelles avec un jeton `ADMIN` : faites à la première vérification (`DELETE` → `204`, niveaux retirés, `POST /recalculate-elo` → `200`), non refaites : aucun jeton dans cette session, et la révision ne touche ni la suppression, ni le recalcul, ni l'évaluation (`2ce3e9e` ne change que les règles de saison, leurs tests et la doc). Sans jeton → `401` | ok |
| Podium de fin de saison, au plus une heure après la frontière, daté de la frontière ; saison en cours exclue | Tests à horloge fixée (`KickerAchievementEvaluationServiceDefaultTests`, `KickerAchievementSchedulerTests`) et comparaison au classement affiché (`KickerEloSeasonalRepositoryTests`, PostgreSQL). Conditions réelles après `make rebuild`, comparé à `GET /stats/season/2026/{q}` : T1 aucun classé, aucun podium ; T2 Hamilton / Zidane / Rabiot, datés `2026-07-01T00:00:00Z` ; T3 Zidane / Hamilton / Sarkozy, datés `2026-10-01T00:00:00Z` ; T4 en cours (Hamilton 1er) : rien, la valeur de champion de Hamilton reste 1 | ok |
| Top 2 et top 3 : place 2 ou mieux, 3 ou mieux, ex æquo compris, seuils relevés | Tests : `SeasonPodiumAchievementRuleTests` (9 : 1re place → les trois succès, 2e → top 2 et top 3, 3e → top 3 seul, valeurs 2 et 3 sous les seuils relevés, seuils du brief), `should_award_last_finished_season_podium` et `should_count_tied_places_for_top_two_and_top_three` (PostgreSQL, ex æquo 1, 2, 2, 4 et 1, 1, 3). Conditions réelles, deux bases : **(a)** base de `make dev` construite le 2026-12-10 (T3 : Zidane, Sarkozy, Hamilton et Rabiot ex æquo 3es), redémarrée sur la nouvelle image : exactement les valeurs du brief, top 2 → Hamilton 1, Zidane 2, Sarkozy 1, Rabiot 0 ; top 3 → Hamilton 2, Zidane 2, Rabiot 2, Sarkozy 1 ; tous au niveau 1, datés `2026-07-01` (Sarkozy `2026-10-01`). **(b)** base reconstruite le 2026-12-11 : le seed date ses matchs depuis `CURRENT_DATE`, donc le podium du T3 a changé (Zidane, Hamilton, Sarkozy, sans ex æquo). Valeurs conformes à ce classement : top 2 → Hamilton 2, Zidane 2, Sarkozy 0, Rabiot 0 ; top 3 → Hamilton 2, Zidane 2, Rabiot 1, Sarkozy 1 | ok |
| Plus aucune trace des anciens codes | `should_remove_former_season_codes_when_elo_is_recalculated` (PostgreSQL, vrais anciens codes avec un niveau). Conditions réelles, sans `make rebuild` : avant, 28 agrégats `SEASON_RUNNER_UP` (2 niveaux) et 28 `SEASON_THIRD` (3 niveaux) ; image reconstruite et API redémarrée → 0 agrégat et 0 niveau pour ces codes, aucun niveau orphelin. Les 5 autres succès sont identiques ligne à ligne, `version` comprise. Aucun ancien code dans les réponses de l'endpoint. En profil `dev`, `DevBootstrapRunner` (recalcul) passe avant le rattrapage : les deux appellent `evaluateAllPlayers`, et le rattrapage seul est prouvé par `KickerAchievementSchedulerTests` et le test PostgreSQL | ok |
| Part des joueurs (`unlockedRatio`, révision du 2026-12-13) : sur chaque niveau, joueurs avec match qui l'ont, entre 0 et 1, non arrondie, `0` si personne ou si aucun joueur n'a de match, identique quel que soit le joueur ; aucun champ existant ne change | Tests : `AchievementUnlockRatiosTests` (3), `KickerAchievementServiceDefaultTests` (part `0.5`, même part pour un joueur sans agrégat, tout à `0` sans joueur, aucun comptage pour un joueur inconnu), `KickerEloRepositoryTests.should_count_players_with_at_least_one_match` et `KickerPlayerAchievementRepositoryTests.should_count_players_by_code_and_level` (PostgreSQL, agrégat `ELO_PEAK` sans niveau ignoré), `KickerAchievementControllerTests` (`0.5`, `0.0`), `should_return_share_of_players_with_match_for_each_level` (bout en bout, `[1.0, 2/3]` pour D sans match et pour A). Ce dernier test échouerait sans le champ (Jackson mettrait `0.0` partout). Conditions réelles, API reconstruite seule sur la base de dev : `962948a8-…` → `200`, 48 niveaux, **48 égaux au comptage SQL** (`COUNT(DISTINCT player_id)` de `kicker_elo` = 28, niveaux groupés par code et niveau), par exemple `WINS` `[0.6071428571428571, 0.42857142857142855, 0.35714285714285715, 0.21428571428571427, 0, 0, 0]` ; Elise Belleplace (sans match) → mêmes parts, niveau 0 partout, aucune date ; aucun `unlockedRatio` `null` ou absent, `0.0` dans le JSON brut ; champs d'un niveau `level, threshold, unlockedAt, unlockedRatio` | ok |
| Sommet d'ELO : l'ELO des 9 premiers matchs est ignoré | `EloPeakAchievementRuleTests` (5) ; `curl` Niki Lauda : `ELO_PEAK` `null` à 9 matchs, `1490` après le 10e (ELO global après ce match) | ok |
| Rattrapage au déploiement : dates historiques, idempotent, seuil réaligné, échec sans blocage | `KickerAchievementEvaluationServiceDefaultCatchUpTests` (PostgreSQL), `should_realign_levels_when_thresholds_change`, `KickerAchievementSchedulerTests` (échec absorbé). Conditions réelles : `make rebuild` → 21 migrations, rattrapage 0,06 s, aucune erreur ; deux redémarrages (base d'hier, puis base reconstruite après le match) → lignes identiques, `version` comprise. Le changement de catalogue de la révision a servi de cas réel : nouveaux codes attribués avec leurs dates historiques, anciens retirés | ok |
| Ajouter un succès = une règle et ses tests, sans migration | `should_evaluate_store_and_return_rule_added_only_in_test` (PostgreSQL). La révision l'a aussi montré : deux règles remplacées, aucune migration, ni l'évaluation, ni le passage horaire, ni l'endpoint touchés | ok |
| Aucun endpoint n'écrit de succès | Diff : un seul mapping ajouté (`@GetMapping("/{playerId}/achievements")`) ; `SecurityConfig` inchangé ; `POST`, `PUT`, `PATCH`, `DELETE` sur la route → `401` | ok |
| ELO et contrats existants inchangés | `should_compute_same_elo_at_creation_as_full_recalculation`, tests existants verts. Conditions réelles : ELO du match créé, global (Lauda 1476 → 1490, Dalaska 1500 → 1486) et saisonnier (1500 → 1513, 1500 → 1487), identique après redémarrage (recalcul complet du profil `dev`) ; `201`, `Location` et corps de la création inchangés | ok |
| `./mvnw -B test` vert avec Docker, CI de la PR verte | Voir Preuves automatiques. CI : pas encore de PR | ok ; CI non vérifiée |
| Documentation à jour | Diff de `docs/` relu : `achievements.md` (catalogue et « Fin de saison » au top 2 et au top 3), glossaire (top 2 et top 3 ajoutés, vice-champion et troisième gardés comme places), `api.md`, ADR 0008, `add-an-achievement.md`, sommaires, `tech-debt.md`. Aucun ancien code dans `docs/`. Révision du 2026-12-13 : `achievements.md` (« Lecture » : exemple JSON, règle de la part, deux comptages ; « Fichiers clés »), `api.md` (ligne de l'endpoint), glossaire (« Part des joueurs », « rareté » à éviter) ; plus long fichier touché : `achievements.md`, 157 lignes | ok |

## Revue de code

**Révision du 2026-12-13** : sous-agent indépendant, contexte neuf, sur `origin/dev...HEAD`, la révision `b36560b`
(et `d3ea959`, brief et glossaire) en détail. Verdict « prêt » : aucun bug, aucune faille, aucun écart de
convention ; tous les appelants du DTO, de sa fabrique et du service sont à jour. Les 5 points de vigilance sont
tenus :

1. joueur sans match : mêmes parts, hors dénominateur (la lecture des parts ne reçoit pas le joueur) ;
2. agrégat sans niveau : aucune ligne de comptage (jointure interne sur `unlockedLevels`, prouvé sur PostgreSQL) ;
3. part jamais au-dessus de 1 : tout ce qui écrit des niveaux lit `kicker_elo` ou `kicker_elo_seasonal`, réécrits
   avec les niveaux dans la même transaction. Même une suppression entre les deux comptages de la lecture ne peut
   pas dépasser 1 : aucun niveau du catalogue actuel ne s'obtient en un seul match ;
4. part à 0 : `double` primitif, toujours `0.0`, jamais `null` ni `NaN` (0/0 protégé) ;
5. `KEY(l)` dans le `GROUP BY` : JPQL valide, exécuté sur PostgreSQL 17 dans deux tests, types `Integer` et `Long`
   vérifiés.

Constat relu dans le code et confirmé :

- **Corrigé, à la demande de l'utilisateur** :
    - **Optionnel 1. Le test unitaire du service ne vérifiait pas que chaque succès garde sa propre part**
      (`KickerAchievementServiceDefaultTests.java:76`). Seules les parts de `MATCHES_PLAYED` étaient vérifiées ; une
      part lue sous le mauvais code n'était vue que par le test PostgreSQL de bout en bout, ignoré sans Docker.
      Correction : `ELO_PEAK` (index 1) à `0.0` partout dans `should_return_catalogue_in_order_with_levels_and_dates`,
      commit `853cc46` (`test(kicker): check each achievement keeps its own share of players`). Preuves :
      `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 188 tests, 0 échec, 0 erreur, 0 ignoré ; contre-épreuve,
      le service modifié pour lire la part de `MATCHES_PLAYED` pour tous les codes → l'assertion échoue (ligne 79),
      puis code restauré. Le code de production ne change pas : l'API reconstruite reste valable.

Vérification du 2026-12-11 : sous-agent indépendant sur `origin/dev...ee12ba5`, relecture de toute la plage, la
révision `2ce3e9e` en détail.
Verdict « prêt » : aucun bug, aucune faille, aucun écart de convention. Les 5 points de vigilance du plan initial et
les 4 de la révision sont conformes. Il a notamment confirmé la suppression des niveaux d'un code retiré
(`@ElementCollection` et FK `ON DELETE CASCADE`), le rattrapage qui appelle `evaluateAllPlayers` et les ex æquo par
`RANK()`. Seule réserve, déjà en dette P1 : le code d'accès n'est pas compté. Chaque constat ci-dessous a été relu
dans le code.

- **Corrigés** : aucun.
- **Non traités**, sur décision de l'utilisateur :
    - **À améliorer 1. Branche « sans transaction » inatteignable**
      (`KickerEloRecalculationServiceDefault.java:65-68`). `handleMatchCreated` est `@Transactional` et n'est
      appelée que par son proxy, depuis `KickerMatchServiceDefault.createMatch`. Le test
      `isActualTransactionActive()` vaut donc toujours `true`. La branche qui évalue tout de suite, avant le commit,
      ne sert qu'aux tests `should_evaluate_players_immediately_when_no_transaction_is_active` et
      `should_log_and_swallow_failure_when_evaluation_after_match_fails`. Correction : enregistrer la synchronisation
      sans condition, supprimer le premier test, et faire passer le second par une transaction simulée.
      **Décision** : reporté en dette P3.
    - **Optionnel 2. Retour `boolean` jamais lu** (`KickerPlayerAchievements.java:75`). Le seul appelant de
      production, `KickerAchievementEvaluationServiceDefault.java:143`, ignore le retour de `applyEvaluation`. Seuls
      les tests de l'entité le lisent. Correction : passer la méthode en `void` et garder le retour anticipé, qui
      évite d'incrémenter `version`. **Décision** : ignoré, le retour rend lisibles les tests de l'entité.
    - **Optionnel 3. Deux requêtes d'historique quasi identiques** (`KickerEloRepository.java:40-81`).
      `findMatchHistoryByPlayerIdIn` et `findAllMatchHistory` ne diffèrent que par le `WHERE`.
      `docs/process/add-an-achievement.md` parle de « la requête d'historique » au singulier. Une donnée ajoutée
      dans une seule des deux donnerait des niveaux différents selon que l'évaluation suit un match ou un rattrapage.
      Correction : nommer les deux requêtes dans `add-an-achievement.md`. **Décision** : fait, la doc nomme
      maintenant les deux requêtes à modifier ensemble.

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| Base existante, nouvelle image (point 1 de la révision) | Image reconstruite, API redémarrée sur la base de `make dev` construite le 2026-12-10, sans `make rebuild` : anciens codes retirés, rien d'autre ne change (voir critères). Second redémarrage : aucune écriture |
| Démarrage après `make rebuild` (base neuve) | `pong` en ~8 s ; 21 migrations appliquées ; `DevBootstrapRunner` (ELO + succès) 0,53 s, puis rattrapage 0,06 s ; aucune erreur dans les logs |
| Endpoint public | `200`, `404`, `400` conformes au brief (voir critères), refaits le 2026-12-13 après la reconstruction |
| Reconstruction de l'API seule (révision du 2026-12-13) | `docker compose -p hubscore-feat-achievement up -d --build backend` : image construite, conteneur `backend` recréé, conteneur `db` non recréé (démarré à 13:36 UTC, le même avant et après). `pong`, démarrage en 5,2 s, rattrapage terminé, aucune erreur |
| Base de dev intacte (révision du 2026-12-13) | Relevé identique avant et après la reconstruction : 29 joueurs, 624 matchs, 28 joueurs avec match, 196 agrégats, 196 niveaux, dernier match du 2026-12-11, empreintes md5 des agrégats (valeur, `version`) et des niveaux (dates) inchangées. Le rattrapage au démarrage n'a rien écrit |
| Part des joueurs en conditions réelles (révision du 2026-12-13) | `962948a8-608e-4854-bacb-38bce5b51811` et Elise Belleplace (sans match) : parts égales au comptage SQL, identiques pour les deux joueurs (voir critères) |
| Podiums du seed (point 2 de la révision) | Conformes au classement affiché, sur la base d'hier comme sur la base reconstruite (voir critères) |
| Création par code d'accès | `201`, succès de Niki Lauda évalués après le commit englobant. `usage_count` du code `PUBLIC` toujours à 0 : bug P1 déjà dans `docs/tech-debt.md` |
| Endpoints protégés sans jeton | `DELETE /matches/{id}`, `POST /matches/recalculate-elo`, `POST /matches` → `401` ; code d'accès invalide → `401` ; le match est toujours là |
| Endpoints protégés avec un jeton `ADMIN` ou `USER` | Non refait : aucun jeton dans cette session. `ADMIN` vérifié à la première vérification sur un code que la révision ne touche pas ; `USER` reste dans la checklist |
| Base | Après `make rebuild` et le match de test : 196 agrégats (28 joueurs × 7 succès), aucun code hors catalogue |

## À faire par l'utilisateur

- [ ] **`USER`** ou **`MODERATOR`** (seed : `user@gmail.com`) :
    - `POST /api/v1/kicker/matches` → `201`, et les succès des joueurs du match sont à jour ;
    - `DELETE /api/v1/kicker/matches/{id}` et `POST /api/v1/kicker/matches/recalculate-elo` → refusés (`403`, ou
      `400` tant que la dette P1 du handler n'est pas corrigée), et le match est toujours là.
- [ ] **Production**, si la feature est déployée avant : le 1er janvier 2027 après 1 h UTC, le podium du T4 2026 est
      présent, daté `2027-01-01T00:00:00Z`, et son champion a aussi avancé le top 2 et le top 3.
- [ ] **Avant le déploiement en production** : `SELECT count(*) FROM kicker_matches WHERE created_at IS NULL` doit
      renvoyer 0.
- [ ] **CI** de la PR verte.
- [x] **Optionnel 1 de la revue du 2026-12-13** : assertion `ELO_PEAK` à `0.0` ajoutée au test unitaire du service, à
      la demande de l'utilisateur (commit `853cc46`).
- [x] **kicker-app** (autre dépôt, non modifié ici) : `unlockedRatio` affiché et « Part des joueurs » ajouté à son
      glossaire (commit kicker-app `514327f`), vérifié par l'utilisateur sur l'API reconstruite.
- [ ] **Build local** des autres checkouts : `./mvnw clean` après avoir récupéré la branche, sinon les `.class` des
      anciennes règles restent dans `target/` et l'application ne démarre pas (journal, décision de la tâche 9).

## Dette et documentation

- **Révision du 2026-12-13** : aucun commentaire `shortcut:` ajouté (`git diff cb95d88..HEAD`), aucun écart accepté
  dans le brief, le plan ou le journal, aucun constat de revue reporté : `docs/tech-debt.md` ne change pas. Doc
  contrôlée contre `docs/process/new-feature.md` (« Documenter ») : endpoint (`api.md`), mécanique
  (`achievements.md`), glossaire ; ni route, ni rôle, ni configuration, ni convention changés. Fichiers touchés sous
  200 lignes (`achievements.md` 157, `glossary.md` 147, `api.md` 95).
- **Données de test** : aucune créée par cette vérification (lectures seules ; l'API reconstruite n'a rien écrit).

Vérification du 2026-12-11 :

- **Ajouté à `docs/tech-debt.md`** : P3, la branche « sans transaction » inatteignable de la façade (constat de
  revue 1). Aucun commentaire `shortcut:` dans le code. Les écarts acceptés du brief et du plan y sont déjà (fuseau
  de la frontière de saison P1, `400` par un handler ciblé P2, noms `Kicker` et façade P3), comme les constats de la
  première vérification (compteur du code d'accès P1, `WINS` et score hors règle P3).
- **Retiré de `docs/tech-debt.md`** : rien de plus que pendant l'implémentation.
- **Doc mise à jour** : `docs/process/add-an-achievement.md` nomme les deux requêtes d'historique à modifier
  ensemble (constat de revue 3). Aucun fichier de `docs/` du diff ne dépasse 200 lignes (le plus long :
  `docs/conventions/api-design.md`, 160 lignes).

**Données de test en local**, dans le projet Docker `hubscore-feat-achievement` (`make rebuild` les efface) :

- la base d'hier, qui contenait les anciens codes, a été effacée par le `make rebuild` prévu au critère ;
- le match `08da29fd-e33c-462a-b64c-f26513eeca9e` (Niki Lauda 10 – 5 Colin Dalaska), créé par code d'accès et gardé.
