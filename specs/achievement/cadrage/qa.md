# Persona QA : Succès

## Ce que je retiens

Point de départ : le brief validé (commit `e9e5e58`) et l'ADR 0008, tranchés ; à jour du tour 2.

### États et erreurs

- **Succès** : `200`, tout le catalogue (7 succès), dans l'ordre du catalogue, niveaux dans l'ordre ; `currentValue`
  est la valeur enregistrée à la dernière évaluation du joueur (Q5).
- **Vide** : joueur sans match, donc jamais évalué → `200`, `level` 0, `currentValue` 0 (`null` pour le Sommet
  d'ELO), aucun `unlockedAt`. Joueur de 1 à 9 matchs : Sommet d'ELO à `null`.
- **Erreur** :
    - joueur inconnu → `404` au format commun ;
    - identifiant mal formé → `400` au format commun, avec un message générique (« Invalid parameter » et le nom du
      paramètre), sans nom de classe Java ni valeur saisie (Q11) ; vaut pour tout paramètre mal typé ;
    - aucun droit refusé possible : lecture publique, aucune écriture ;
    - échec de l'évaluation après un match : le match et son ELO sont enregistrés, le client reçoit la réponse normale
      (`201`), l'erreur est journalisée ; l'écart se répare au prochain déclenchement : prochain match du joueur (son
      évaluation repart de tout son historique) ; pour un podium, le passage horaire suivant ; sinon un recalcul
      admin ou le démarrage (Q8, Q12). Vaut aussi pour deux enregistrements simultanés d'un même joueur ;
    - échec d'un passage de la tâche horaire : erreur journalisée, le passage suivant, dans l'heure, refait le travail
      (Q6, Q12) ;
    - échec du rattrapage au démarrage : erreur journalisée, l'API démarre, les succès gardent leur état précédent (Q7) ;
    - échec de la réévaluation lors d'une suppression ou d'un recalcul : tout est annulé (match non supprimé, ELO
      inchangé), l'admin reçoit une erreur et peut réessayer (Q4).

### Cas limites à couvrir par les tests

- Seuil atteint exactement (10e match, ELO égal au seuil) : niveau obtenu. Valeur au-delà du dernier seuil : dernier
  niveau, tous les `unlockedAt` remplis.
- Plusieurs niveaux franchis d'un coup (rattrapage, gros gain d'ELO) : une date par niveau.
- Partenaires : un 1 contre 1 n'en ajoute aucun ; un partenaire retrouvé n'est compté qu'une fois ; défaite comprise.
- Sommet d'ELO : ELO au-dessus du seuil au 9e match puis en dessous au 10e → aucun niveau ; atteint au 10e → daté du
  10e. Un ELO qui redescend garde le niveau.
- Podium : ex æquo à la 1re, 2e ou 3e place ; deux champions → pas de vice-champion ; deux vice-champions → pas de
  3e ; moins de 3 classés ; saison sans joueur classé ; joueur à 9 matchs dans la saison exclu ; saison en cours
  jamais comptée ; match à la dernière milliseconde d'une saison et à la première de la suivante ; date d'obtention
  = frontière de la saison, pas l'heure du passage de la tâche.
- Tâche horaire (Q12) : chaque passage réévalue le podium de la **dernière saison terminée** (valeur et niveaux de
  ses joueurs classés), sans rien ajouter d'autre. Passage juste après la frontière → podium attribué ; passage
  suivant, ou passage en cours de saison → aucun changement ; la saison en cours n'est jamais touchée ; 4e titre de
  champion → valeur 4 sans nouveau niveau (seuils 1, 2, 3, 5, 8) ; saison terminée sans joueur classé → rien ;
  passage en échec ou API arrêtée à la frontière → podium attribué au passage suivant ou par le rattrapage au
  démarrage. Une correction ou un enregistrement simultané d'un passage : même résultat que s'ils s'étaient suivis,
  sinon réparé selon Q8, sans match perdu.
- Correction (Q2) : **tous les joueurs** sont réévalués. Joueur repassé sous un seuil → niveau retiré ; dates
  recalculées ; joueur C absent du match supprimé qui perd un niveau de Sommet d'ELO ; podium d'une saison terminée
  modifié ; joueur qui perd son dernier match → plus aucun succès ; recalcul sans changement → rien ne bouge.
- Rattrapage relancé : aucun changement ; seuil modifié, succès ajouté ou retiré du catalogue : base réalignée.

### Tests

Selon la règle du profil, avec ces précisions :

- un test unitaire par règle, avec les cas limites ci-dessus ; la fin de saison et la tâche horaire se testent avec
  une horloge fixée ;
- les tests de frontière de saison ne supposent pas le fuseau de la machine (Paris en local, UTC en CI et en
  production) : ils expriment la frontière comme le calcul de saison ; le « 0 h UTC » se constate en conditions
  réelles, l'API tournant en UTC dans Docker ;
- un test unitaire du service d'évaluation : ajout, retrait, dates et valeur actuelle recalculées, idempotence,
  joueurs évalués selon le déclencheur ;
- un test de chaque déclencheur, tous passant par la façade (Q3) : enregistrement (par compte et par code d'accès),
  suppression, recalcul de l'ELO, tâche horaire, rattrapage au démarrage ;
- un test d'intégration PostgreSQL (contexte complet, comme les tests existants du recalcul de l'ELO), où
  l'évaluation est remplacée par une version qui échoue : après une création, le match et son ELO sont en base et la
  réponse est normale ; après une suppression, le match est toujours là. Un test avec simulations ne voit pas ce que
  fait la transaction (une erreur attrapée peut encore faire annuler la transaction au commit) ;
- un test PostgreSQL qui compare la règle du podium au classement de saison affiché, sur un jeu avec ex æquo, joueurs
  à 9 et 10 matchs, saison sans classé (Q4) ; un test PostgreSQL pour chaque autre requête native, la migration et
  le rattrapage (la suite H2 ne passe pas par Flyway) ;
- non-régression de l'ELO (Q3) : l'ELO d'un match créé est identique à celui que donne le recalcul complet ; les
  tests existants de la création et de l'ELO restent verts ;
- un test avec une règle fictive, ajoutée au catalogue dans le test seul : évaluée, enregistrée sur PostgreSQL sans
  migration, renvoyée par l'endpoint (Q10) ;
- la tâche horaire et le rattrapage au démarrage ne cassent ni ne perturbent les tests qui démarrent toute
  l'application, sur H2 comme sur PostgreSQL ;
- un test MockMvc de l'endpoint **avec les filtres de sécurité actifs** : requête anonyme → `200`, forme (codes dans
  l'ordre, `level`, `currentValue`, `levels[].threshold`, `unlockedAt` ISO 8601 en UTC ou `null`), `404` au format
  commun, `400` avec le message générique.

### Critères d'acceptation

- [ ] `GET /api/v1/kicker/players/{playerId}/achievements` répond `200` sans jeton, avec les 7 succès dans l'ordre et
      la forme décrite ; `404` pour un joueur inconnu ; `400` au message générique pour un identifiant mal formé :
      prouvé par le test MockMvc (filtres actifs) et le test du service, puis `curl` sur `make dev` (joueur du seed,
      UUID inconnu, `abc`) ; moyens : Docker, aucun jeton.
- [ ] Un joueur sans match reçoit tout le catalogue au niveau 0, sans date : prouvé par test unitaire et `curl` sur
      un joueur du seed sans match (Colin Dalaska) ; moyens : aucun jeton.
- [ ] Après l'enregistrement d'un match qui franchit un seuil (connecté ou par code d'accès), le niveau et la valeur
      actuelle apparaissent aussitôt, le niveau daté de ce match : prouvé par les tests des règles et du
      déclenchement, puis par `POST /api/v1/kicker/matches/public` avec le code `PUBLIC` du seed pour Niki Lauda
      (9 matchs) et `GET` : Matchs joués au niveau 1, valeur 10, daté du `createdAt` du match ; moyens : aucun
      jeton. Le chemin connecté passe par le même code : test, et checklist de l'utilisateur s'il veut le voir
      (jeton `USER`).
- [ ] Un échec de l'évaluation après un match ne fait ni perdre le match ni échouer la requête ; l'écart se répare
      au prochain déclenchement : prouvé par le test d'intégration PostgreSQL à évaluation en échec et par un test
      de réparation ; moyens : Docker.
- [ ] La suppression d'un match réévalue tous les joueurs : un niveau qui n'est plus mérité est retiré, y compris
      pour un joueur absent du match, et les dates suivent l'historique corrigé ; si la réévaluation échoue, rien
      n'est supprimé : prouvé par les tests du service et du déclenchement, et le test d'intégration PostgreSQL ; en
      conditions réelles `DELETE` puis `GET`, avec un jeton `ADMIN` fourni par l'utilisateur, sinon checklist de
      l'utilisateur ; moyens : identity server de dev, compte admin du seed.
- [ ] À la fin d'une saison, son podium (ex æquo compris) obtient son succès au plus une heure après la frontière,
      daté de la frontière ; la saison en cours n'est jamais comptée : prouvé par les tests à horloge fixée et le
      test qui compare la règle au classement affiché ; en conditions réelles, après `make rebuild`, podiums du seed
      comparés à `GET /api/v1/kicker/stats/season/{year}/{quarter}` (T1 2026 un seul classé, T2 et T3 podium
      complet, rien pour T4 en cours, dates au 1er jour du trimestre suivant à `00:00:00Z`) ; checklist de
      l'utilisateur : en production, podium du T4 2026 présent après le 1er janvier 2027 à 1 h UTC, si la feature
      est déployée avant ; moyens : Docker, accès à la production pour la checklist.
- [ ] Le Sommet d'ELO ignore l'ELO des 9 premiers matchs : prouvé par test unitaire, et par le `GET` de Niki Lauda
      avant (`null`) et après son 10e match (valeur) ; moyens : aucun jeton.
- [ ] Au déploiement, l'historique produit les succès mérités, avec leurs dates historiques ; un second rattrapage
      ne change rien ; un seuil modifié est réaligné ; un rattrapage en échec n'empêche pas l'API de démarrer :
      prouvé par le test du service (idempotence, catalogue de test au seuil modifié), le test PostgreSQL et un test
      du démarrage en échec ; en conditions réelles `make rebuild`, `GET` de joueurs du seed, puis redémarrage de
      l'API et comparaison des réponses et des lignes en base ; le seuil modifié par test seulement ; moyens : Docker.
- [ ] Ajouter un succès revient à ajouter une règle et ses tests, sans migration ni changement de la mécanique :
      prouvé par le test à règle fictive ; moyens : Docker.
- [ ] L'ELO et le contrat des endpoints existants sont inchangés, alors que la création passe désormais par la
      façade : prouvé par les tests existants et le test « ELO à la création = ELO du recalcul » ; en conditions
      réelles, l'ELO d'un match enregistré par code d'accès est identique avant et après un redémarrage (le profil
      `dev` recalcule tout l'ELO) ; moyens : Docker, aucun jeton.
- [ ] `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur, **Docker démarré** (aucun test PostgreSQL ignoré), et CI
      de la PR verte ; moyens : Docker.
- [ ] Documentation à jour (endpoint, mécanique, ADR 0008, glossaire) : prouvé par la relecture du diff de `docs/` à
      la vérification ; moyens : aucun.

## Faits trouvés

- L'enregistrement par code d'accès appelle la création connectée : un seul point d'accroche couvre les deux chemins
  (`src/main/java/com/leogouchon/hubscore/kicker_match_service/service/impl/KickerMatchServiceDefault.java:128-145`).
- Aujourd'hui la création n'utilise pas la façade ; la suppression et le recalcul admin passent par
  `KickerEloRecalculationService` (`KickerMatchServiceDefault.java:119-124`, `:147-165` ;
  `KickerEloRecalculationServiceDefault.java:27-34`) ; en profil `dev`, le recalcul est relancé au démarrage
  (`kicker_common/dev_tools/DevBootstrapRunner.java:29-34`).
- La suppression verrouille `kicker_matches` (requête native PostgreSQL, `KickerMatchRepository.java:158-161`),
  supprime et recalcule dans la même transaction (`KickerMatchServiceDefault.java:147-161`). Un code d'accès est
  verrouillé à l'usage (`KickerMatchAccessCodeServiceDefault.java:64-66`).
- Un test d'intégration PostgreSQL à contexte complet existe déjà, avec un test de verrou concurrent
  (`src/test/java/.../kicker_match_service/service/KickerMatchServiceDefaultEloRecalculationTests.java:24-27`, `:176`).
- `@EnableScheduling` est actif sans tâche (`HubscoreApplication.java:14`) : la tâche horaire sera la première, et
  elle tournera aussi dans les tests qui démarrent toute l'application.
- La date d'un match est fixée par le serveur (`KickerMatches.java:85`) et l'horloge injectée est l'horloge réelle
  (`common/config/ClockConfig.java:11-14`) : aucune fin de saison ne se provoque par l'API ou en dev.
- La saison est découpée dans le fuseau de la JVM (`kicker_match_service/service/KickerSeason.java:8-11`) : UTC dans
  Docker (`Dockerfile`, sans `TZ`) et en CI (`.github/workflows/tests.yml`, `ubuntu-latest`), Paris sur ce poste
  (`Romance Standard Time`) ; surefire ne fixe pas `user.timezone` (`pom.xml:179-189`). Les tests de saison existants
  construisent leurs dates sans fuseau (`KickerSeasonTests.java`).
- Classement de saison affiché : `RANK()` sur l'ELO saisonnier du dernier match de la saison, joueurs avec au moins
  10 matchs, lu dans `mv_player_match_facts` (requête native, `KickerEloSeasonalRepository.java:108-177`) ; la vue
  est rafraîchie après le commit (`PlayerMatchFactsViewServiceDefault.java:18-30`).
- Seed de dev (`src/main/resources/db/dev-data/V9999__seed_dev_data.sql`), chargé par le `config/application.yml`
  local (`flyway.locations`, lignes 16-18) : 623 matchs de `CURRENT_DATE - 257` à aujourd'hui. Rechargé le
  2026-12-09 : T1 2026 un seul joueur classé, T2 15, T3 13, T4 (en cours) 14. Sans match : Colin Dalaska
  (`252ae75e-2516-423a-be5d-4103cac502ba`), Elise Belleplace (lignes 31-32). Neuf matchs : Niki Lauda
  (`8cd67c05-8f38-481f-b433-2f49fa36345e`, ligne 12). Code d'accès `PUBLIC` actif, sans expiration, réutilisable
  (ligne 2622). Aucune ligne d'ELO : l'ELO n'existe qu'après le recalcul du démarrage en `dev`, qui réévalue alors
  tous les joueurs (Q2) : l'ordre entre rattrapage et recalcul ne change pas l'état final.
- Une nouvelle migration est ignorée sur une base locale qui a chargé le seed `V9999` : la vérification réelle passe
  par `make rebuild`, qui vide la base locale (`docs/getting-started.md`, « Données de dev »).
- Suite H2 : Flyway désactivé, schéma créé par Hibernate (`src/test/resources/application-test.yml`) ; le test de
  chargement du contexte démarre toute l'application sur H2 (`src/test/java/.../HubScoreApplicationTests.java`).
- Tests PostgreSQL ignorés sans Docker ; Docker n'était pas démarré sur ce poste pendant le cadrage ; la CI les
  exécute (`docs/conventions/testing.md`, « Tests de requêtes »).
- `GET /api/v1/kicker/**` est déjà public (`common/config/SecurityConfig.java:105-108`). `spring-security-test` est
  absent du `pom.xml` (inutile pour une requête anonyme) ; le seul test de controller désactive les filtres
  (`KickerMatchControllerTests.java:37`) : à ne pas reprendre.
- Identifiant de chemin : `@PathVariable UUID` sans regex (`docs/conventions/api-design.md:19`) ; l'erreur de
  conversion sort aujourd'hui en `400` avec le message brut de Spring (`common/config/GlobalExceptionHandler.java:39-45`).
  Avec une regex dans le chemin, comme les routes des matchs (`KickerMatchController.java:85`), ce serait `404`.
- Aucune `PlayerNotFoundException` : seule `EntityNotFoundException` donne `404` (`GlobalExceptionHandler.java:55-61`).
  Toute autre erreur inattendue reste en `400` avec son message (dette P1, hors périmètre : Q11).
- Un joueur qui a des matchs ne peut pas être supprimé : clés étrangères sans cascade
  (`db/migration/V3__add_kicker_matches_table.sql:12-15`).
- Routes protégées : jeton de l'identity server de dev ; compte `ADMIN` du seed `admin@gmail.com`, lié au joueur
  Admin (`V9999__seed_dev_data.sql:2613`) ; pas de jeton de test en local (`docs/tech-debt.md`, Outillage).

## Questions ouvertes

- aucune
