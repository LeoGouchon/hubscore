# Journal d'exécution : Succès

- **Statut** : à valider (cycle des statuts : `specs/README.md`)
- **Révision** : rouvert le 2026-12-13 par la révision du brief (part des joueurs par niveau) : tâche 10 faite le
  2026-12-13.
- **Révision** : rouvert le 2026-12-11 par la révision du brief (top 2 et top 3 de saison) : tâche 9 faite le
  2026-12-11.
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `feat(kicker): add player achievements tables and entity`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 97 tests, 0 échec, 0 erreur, 0 ignoré ; test du repository
  relancé avec `-Dspring.jpa.hibernate.ddl-auto=validate` : vert.
- **Tâche 2** : faite. Commit `feat(kicker): add season bounds and achievement history queries`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 109 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 3** : faite. Commit `feat(kicker): add achievement rules for matches, wins and partners`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 125 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 4** : faite. Commit `feat(kicker): add elo peak and season podium achievement rules`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 136 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 5** : faite. Commit `feat(kicker): evaluate player achievements from match history`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 150 tests, 0 échec, 0 erreur, 0 ignoré ; contre-épreuve :
  sans le `clear()` de `applyEvaluation`, les 3 tests de retrait et de réalignement échouent.
- **Tâche 6** : faite. Commit `feat(kicker): route match writes and achievement evaluation through the elo facade`.
  Vérification : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 163 tests, 0 échec, 0 erreur, 0 ignoré ; tests
  existants de création et d'ELO verts (`KickerMatchServiceDefaultEloRecalculationTests`) ; ELO à la création égal à
  celui du recalcul complet.
- **Tâche 7** : faite. Commit `feat(kicker): catch up achievements on startup and award season podium hourly`.
  Vérification : `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 169 tests, 0 échec, 0 erreur, 0 ignoré.
- **Tâche 8** : faite. Commit `feat(kicker): expose player achievements endpoint`. Vérification : `./mvnw -B test`
  (Docker démarré) → `BUILD SUCCESS`, 176 tests, 0 échec, 0 erreur, 0 ignoré ; endpoint testé sans jeton, filtres
  de sécurité actifs (`200`, `404`, `400` générique) et de bout en bout sur PostgreSQL avec la règle de test.
- **Tâche 9** : faite. Commit `feat(kicker): turn runner-up and third into season top two and top three`.
  Vérification : `grep` des anciens noms → seulement `should_remove_former_season_codes_when_elo_is_recalculated` ;
  `./mvnw -B clean test` (Docker démarré) → `BUILD SUCCESS`, 181 tests, 0 échec, 0 erreur, 0 ignoré ; base de
  `make dev` non touchée.
- **Tâche 10** : faite. Commit `feat(kicker): add share of players to each achievement level`. Vérification :
  `./mvnw -B test` (Docker démarré) → `BUILD SUCCESS`, 188 tests, 0 échec, 0 erreur, 0 ignoré ; les deux requêtes
  JPQL tournent sur PostgreSQL (`KickerEloRepositoryTests`, `KickerPlayerAchievementRepositoryTests`) ; base de dev
  non touchée.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 2** : `findSeasonPodiums` départage deux matchs à la même date par l'identifiant du match (`ORDER BY
  created_at DESC, match_id DESC`) pour choisir l'ELO de fin de saison ; sans ça, le podium pourrait changer d'une
  évaluation à l'autre et casser l'idempotence. Le classement affiché, lui, ne départage pas ce cas : un écart n'est
  possible qu'avec deux matchs d'un même joueur enregistrés à la même microseconde.
- **Tâche 3** : `TestPlayedMatches` reçoit aussi `historyRow(...)`, une ligne `PlayerMatchHistoryProjection` en
  mémoire, utile à `PlayedMatchTests` puis aux tests Mockito du service d'évaluation (tâche 5) ; un test de plus que
  le plan, `WinsAchievementRuleTests.should_return_zero_when_every_match_is_lost`.
- **Tâche 5** : `saveAll` et `deleteAll` ne sont appelés que s'il y a un agrégat à créer ou à supprimer : c'est ce qui
  rend observable « aucune écriture » au second passage. `should_realign_levels_when_thresholds_change` passe les
  deux changements de seuils dans un seul catalogue de test (`MATCHES_PLAYED` à 20 et 50) : le joueur à 60 matchs voit
  ses niveaux 1 et 2 redatés, celui à 12 matchs perd son niveau 1.
- **Tâche 6** : les `@Qualifier` de `GlobalKickerEloService` et `SeasonalKickerEloService` restent, bien que plus
  aucun appelant ne les utilise : la convention « Plusieurs implémentations » les demande. Le test du parcours par
  code d'accès reste unitaire (`handleMatchCreated` appelé, code marqué utilisé) ; l'évaluation après le commit
  englobant de `createMatchWithCode` se vérifie par `curl` en conditions réelles (point de vigilance 1). La doc
  `elo-and-stats.md` pointe déjà vers `achievements.md`, créé à la tâche 7.
- **Tâche 7** : la section « Tâches de fond » de `docs/architecture/overview.md`, absente de la carte des fichiers,
  est aussi mise à jour : elle disait qu'aucune tâche `@Scheduled` n'existait. En profil `dev`, le rattrapage et
  `DevBootstrapRunner` réévaluent tous deux les succès au démarrage : travail en double, sérialisé par le verrou, sans
  effet sur le résultat (l'évaluation est idempotente). `achievements.md` pointe déjà vers
  `process/add-an-achievement.md`, créé à la tâche 8.
- **Tâche 8** : `should_evaluate_store_and_return_rule_added_only_in_test` relit la réponse en
  `KickerAchievementResponseDTO` (Jackson) et compare des `Instant`, plutôt que des chaînes : la comparaison ne dépend
  pas du nombre de décimales écrites. Le test du service construit le catalogue dans le désordre
  (`ELO_PEAK` avant `MATCHES_PLAYED`) pour prouver l'ordre de la réponse. `add-an-achievement.md` couvre aussi la
  modification et le retrait d'un succès (rattrapage, kicker-app). La ligne P2 des erreurs de Spring MVC dans
  `tech-debt.md` précise qu'il faudra fondre le handler ciblé dans `ResponseEntityExceptionHandler`, faute de quoi
  Spring refuserait de démarrer (handlers ambigus).
- **Tâche 9** :
    - `should_count_tied_places_for_top_two_and_top_three` : « D : aucun niveau » du plan est restreint aux trois
      succès de saison. Avec ses 20 matchs, D a bien des niveaux de Matchs joués et de Victoires.
    - La preuve passe par `./mvnw -B clean test`. Sans `clean`, après les renommages, `target/classes` garde
      `SeasonRunnerUpAchievementRule.class` et `SeasonThirdAchievementRule.class`. Le scan de Spring les charge, ils
      appellent l'ancien constructeur et le contexte ne démarre pas : 17 erreurs dans les 4 classes de tests qui
      démarrent l'application. La CI part d'un checkout neuf. L'image Docker fait `mvn clean package` : `make dev`
      n'est pas concerné. En local, il faut un `clean` après avoir récupéré ce commit.
- **Tâche 10** : le test de bout en bout lit la réponse par une méthode `achievementsFromEndpoint` (succès rangés
  par code), appelée pour D puis pour A ; le test existant de la règle de test garde sa lecture en ligne. Dans le
  test du service, les deux comptages sont simulés dans le `setUp` (4 joueurs, `MATCHES_PLAYED` niveau 1 à 2
  joueurs) : `verifyNoInteractions` reste vrai pour le joueur inconnu, Mockito ne compte pas les appels de
  simulation. Rien d'autre ne s'écarte du plan.

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

- Aucun.

## Bilan

**Construit** (10 tâches, 10 commits, 188 tests verts dont les tests PostgreSQL) :

- 7 succès sous forme de règles du code, dans un catalogue ordonné et vérifié au démarrage. Leurs niveaux datés et
  leur valeur actuelle sont en base (`V21`), alignés sur l'historique par `KickerAchievementEvaluationService`.
- Révision (tâche 9) : les succès de saison comptent les saisons terminées à une place **ou mieux**. `SEASON_TOP_TWO`
  (seuils 1, 3, 5, 8, 12) et `SEASON_TOP_THREE` (1, 3, 5, 10, 15) remplacent `SEASON_RUNNER_UP` et `SEASON_THIRD`.
  Un champion avance donc les trois succès de saison. Ni migration, ni changement de l'évaluation, du passage horaire
  ou de l'endpoint.
- Révision du 2026-12-13 (tâche 10) : chaque niveau de la réponse porte `unlockedRatio`, la part des joueurs avec au
  moins un match qui l'ont obtenu, entre 0 et 1, non arrondie, `0` si personne ne l'a ou si aucun joueur n'a de match.
  Elle est calculée à la lecture par deux comptages JPQL ; ni migration, ni changement de l'évaluation, de la sécurité
  ou des statuts. Le champ est ajouté : le contrat existant ne change pas.
- Toute écriture de match passe par la façade :
    - une création évalue les joueurs du match après le commit ;
    - une suppression ou un recalcul réévalue tous les joueurs dans sa transaction ;
    - le démarrage fait un rattrapage, et une passe horaire attribue les podiums.
- Nouvel endpoint public `GET /api/v1/kicker/players/{playerId}/achievements`. Il ajoute deux réponses d'erreur :
  `PlayerNotFoundException` → `404`, et un paramètre mal typé → `400` avec un message générique.

**À regarder en priorité à la nouvelle vérification** (révision du 2026-12-13) :

1. **Reconstruire seulement l'API**, sans effacer la base de dev : `docker compose -p hubscore-feat-achievement up -d
   --build backend` (pas de `make rebuild`, `make clean` ni `down -v`).
2. **Parts réelles** : `GET` du joueur `962948a8-608e-4854-bacb-38bce5b51811` et d'un joueur sans match (Elise
   Belleplace), comparés à un comptage SQL sur la base (relevé du 2026-12-13 : 28 joueurs avec match, `WINS` niveau 1
   à 17 joueurs). Les deux joueurs doivent avoir les mêmes parts.
3. **JSON** : `unlockedRatio` présent sur chaque niveau, `0.0` et jamais `null` pour un niveau que personne n'a.

Points de la révision du 2026-12-11 (constats dans [4-verification.md](4-verification.md)) :

1. **Retrait des anciens codes sur la base de `make dev` existante**, **sans `make rebuild`** : avant le redémarrage,
   elle contient 28 lignes `SEASON_RUNNER_UP` et 28 `SEASON_THIRD`, relevées le 2026-12-11. Il faut redémarrer l'API
   sur cette image reconstruite, puis vérifier par une requête en base qu'il n'en reste aucune, niveaux compris. Le
   test PostgreSQL prouve ce retrait par le recalcul. Le rattrapage au démarrage appelle la même
   `evaluateAllPlayers`.
2. **Valeurs du top 2 et du top 3 sur le seed**, après `make rebuild` (donc après le point 1), comparées au brief :
   top 2 → Hamilton 1, Zidane 2, Sarkozy 1, Rabiot 0 ; top 3 → Hamilton 2, Zidane 2, Rabiot 2, Sarkozy 1. Tous au
   niveau 1, datés de la fin de leur première saison comptée.
3. **Build local** : faire un `clean` après avoir récupéré le commit de la tâche 9. Sinon, d'anciens `.class` restent
   dans `target/` et l'application ne démarre pas (voir Décisions, tâche 9).

Points de la première vérification (constats dans [4-verification.md](4-verification.md)) :

1. **Création par code d'accès, en conditions réelles** (`make dev`, `curl`) : vérifier que les succès sont évalués
   après le commit de la transaction englobante de `createMatchWithCode`. Aucun test automatique ne couvre ce chemin
   de bout en bout.
2. **Podiums** : les comparer au classement de saison affiché, sur les données de dev. La frontière de trimestre est
   en UTC (écart de fuseau accepté).
3. **Durées**, sur le volume de la base de dev : celle du rattrapage au démarrage et celle d'une correction
   (suppression, recalcul). Le verrou fait attendre les créations de match pendant ce temps.
4. **Dates de `unlockedAt`** : le format suit la convention (`Instant`, ISO 8601 UTC en `Z`, testé). Deux écarts
   viennent de la source :
    - la date d'un match vient de `kicker_matches.created_at`, un `TIMESTAMP` sans fuseau, lu dans le fuseau de la
      JVM (dette P2 existante) : l'instant n'est juste que si la JVM avait le même fuseau à l'écriture ;
    - la date d'un podium est à minuit UTC, pas à minuit `Europe/Paris` (écart accepté dans le brief, dette P1).

   Les décimales suivent `created_at` : millisecondes en production, microsecondes dans le seed de dev.
5. **Profil `dev`** : le rattrapage et `DevBootstrapRunner` évaluent tous les deux au démarrage. Sans effet sur le
   résultat, à confirmer dans les logs.
