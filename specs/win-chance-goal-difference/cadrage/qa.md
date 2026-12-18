# Persona QA : chance de victoire par l'écart de buts

## Ce que je retiens

À jour des réponses des tours 1 et 2 (Q1 à Q18 de `tours.md`). Plus rien d'ouvert sur mon angle.

### États et erreurs

- **Succès** : chaque match de l'historique (liste, détail, et réponse `201` d'une création par compte ou par code
  d'accès) porte `winChanceTeamA` / `winChanceTeamB`. Elles sont calculées à l'écriture (création, suppression,
  recalcul admin) et pour tous les matchs à chaque démarrage (Q17 a), puis stockées ; la lecture ne calcule rien
  (Q6 a, Q7 b). Les deux chances sont
  bornées entre 0,01 et 0,99 (Q3 a) et leur somme vaut toujours 1.
- **Vide** : le premier match de l'historique, et tout match entre joueurs sans match antérieur, valent 0,5 / 0,5. Un
  joueur sans match a la force a priori (0 but, incertitude maximale). Un joueur à moins de 10 matchs compte avec sa
  force estimée : pas de seuil (Q5 a, écart accepté).
- **Bornes** : jamais `NaN`, jamais hors de [0,01 ; 0,99], même avec un écart de buts extrême.
- **Absente** : jamais en fonctionnement normal. À chaque démarrage, toutes les chances (pas l'ELO) sont
  recalculées, sans action d'admin (Q14 a, Q17 a) : cela couvre le premier déploiement et tout changement de
  paramètre. Les écritures de match attendent la fin du calcul. Pour que « jamais absente » tienne, la table est
  réécrite en une seule transaction : un lecteur voit les anciennes valeurs jusqu'au commit, jamais une table à
  moitié vide. Une création écrit la chance du match dans la même
  transaction que l'ELO, sinon la règle « jamais absente » ne tient pas : si le calcul échoue, la création échoue
  (`500` générique), comme pour l'ELO.
- **Erreur au démarrage** : comme pour le rattrapage des succès, l'échec est journalisé et l'application démarre
  quand même (Q17 a). Les valeurs précédentes restent en place jusqu'au prochain démarrage ou recalcul. Au tout
  premier déploiement, il n'y a pas de valeurs précédentes : les chances restent vides.
- **Chance manquante à la lecture** (cas résiduel : échec au premier démarrage, match inséré hors de l'application) :
  le match reste listé, avec une chance vide (`null`). Il n'est jamais masqué de l'historique et ne provoque jamais de
  `500`. kicker-app l'affichera « 0 % ».
- **Erreur** : aucune entrée nouvelle, aucun code d'erreur nouveau, droits inchangés (lecture publique).

### Cas limites

- **1 contre 1 / 2 contre 2** : un joueur seul compte entier, deux joueurs comptent pour moitié chacun.
- **Strictement antérieurs** (Q10 a) : des matchs enregistrés au même instant ne se voient pas entre eux. Les 98
  premiers matchs importés valent 50 %. À la création, le nouveau match ne voit pas un match du même instant.
- **Même jour** : ordre chronologique ; chacun voit ceux d'avant.
- **Longue pause** : le poids des vieux matchs s'efface (demi-vie) ; la chance se rapproche de 0,5.
- **Score négatif** : un score valide va de 10 à −10 (glossaire), donc un écart de 20 au plus. L'écart est plafonné
  à 20 (Q13 a) : un 10 à −15 compte comme un 10 à −10, et une faute de frappe (10 à −1000) ne fausse pas la suite.
- **Bornes 1 % / 99 %** : une probabilité brute de 0,9986 est publiée 0,99, et l'autre équipe 0,01.
- **Suppression puis recalcul** : la ligne de chance du match supprimé disparaît. Les chances de tous les matchs
  suivants sont recalculées, même sans joueur commun ; celles des matchs précédents ne changent pas, et un second
  recalcul redonne exactement les mêmes valeurs.
- **Création au fil de l'eau = recalcul complet** : la chance stockée à la création est égale, à 1e-9 près, à celle
  que donne un recalcul complet. La réponse `201` renvoie la valeur stockée.
- **Filtres et pagination** : la chance d'un match ne dépend ni des filtres, ni de la page, ni du tri, ni de
  l'endpoint.
- **Créations simultanées** (limite connue, à noter au brief) :
    - deux matchs qui partagent un joueur ne peuvent pas être créés en même temps : le second échoue déjà sur le
      verrou optimiste des ELO courants (comportement existant) ;
    - deux matchs sans joueur commun : la chance du second peut ignorer le premier, avec un effet minime, jusqu'au
      prochain recalcul.
- **Fuseau** (piège de test) : le calcul utilise la durée écoulée entre deux matchs, et la date d'un match est lue
  dans le fuseau de la JVM. Un scénario de test qui traverse un changement d'heure diffère d'environ 1e-5 entre la CI
  (UTC) et un poste local (Europe/Paris). Il ne doit donc pas en traverser, ou il doit fixer le fuseau.

### Tests (règle du profil)

- **Ordre** : scripts versionnés, grille étendue et constantes figées (Q9 a), puis génération des valeurs de
  référence par le script avec les constantes définitives, enfin test Java.
- **Test unitaire du calcul**, sans Spring :
    - propriétés : 0,5 au premier match, somme égale à 1, symétrie, bornes 0,01 / 0,99, plafond de l'écart à 20, poids
      1 contre 1 / 2 contre 2, retour vers 0,5 après une longue pause, matchs au même instant qui ne se voient pas ;
    - valeurs de référence : un scénario fictif d'une dizaine de matchs (1 contre 1, 2 contre 2, joueur nouveau en
      cours d'historique et à moins de 10 matchs, score négatif, même instant, longue pause). On compare la
      probabilité brute, avant les bornes, aux sorties du script à 1e-6 près. L'approximation Java de la loi normale
      doit être précise à mieux que 1e-7.
- **Test unitaire du service de calcul et de la façade** (Mockito) : la façade appelle le calcul à la création, à la
  suppression et au recalcul. Le traitement de démarrage journalise un échec sans le relancer, comme
  `KickerAchievementSchedulerTests`.
- **Test PostgreSQL** (Testcontainers), sur le modèle du test de référence de l'ELO :
    - la migration de la nouvelle table s'applique ;
    - le recalcul complet stocke les chances de référence ;
    - après une suppression, les matchs suivants sont recalculés, les précédents non, et un nouveau recalcul redonne
      les mêmes valeurs ;
    - une création suivie d'un recalcul ne change rien ;
    - un match sans ligne de chance reste dans l'historique ;
    - le calcul au démarrage remplit les matchs sans chance et corrige une chance stockée fausse, ce qui prouve que
      toutes les chances sont recalculées, pas seulement les manquantes. Le test appelle le traitement de démarrage
      lui-même, après avoir inséré ses matchs : comme le rattrapage des succès, il ne doit pas tourner en profil
      `test`.

  Le test de référence de l'ELO reste inchangé et vert.
- **MockMvc** : seulement si le contrat d'un endpoint change. Les champs, leur type et les routes restent les mêmes.
- **Non-régression de durée** : le recalcul complet, chances comprises, reste sous 3 s sur environ 1 500 matchs
  (critère de `elo-recalculation`, logs `[DEV]`, sans jeton).

### Critères d'acceptation (proposés)

- [ ] Le calcul Java redonne les probabilités du script de référence sur le scénario figé, à 1e-6 près : prouvé par
      test unitaire ; moyens : aucun.
- [ ] Les chances ne sont jamais `NaN`, restent dans [0,01 ; 0,99], ont une somme égale à 1, valent 0,5 au premier
      match, sont symétriques, ignorent les matchs du même instant, et l'écart est plafonné à 20 : prouvé par test
      unitaire ; moyens : aucun.
- [ ] Le recalcul complet stocke les chances de référence ; une suppression recalcule seulement les matchs suivants ;
      une création donne la même chance que le recalcul : prouvé par test PostgreSQL ; moyens : Docker (Q15 a).
- [ ] À chaque démarrage, toutes les chances sont recalculées sans action d'admin : les matchs sans chance en
      reçoivent une, une chance fausse est corrigée. Prouvé par test PostgreSQL (traitement de démarrage appelé
      directement) et par la checklist de l'utilisateur après le déploiement en production (l'historique public
      affiche des chances). Moyens : Docker, aucun jeton. `make dev` ne le prouve pas : le profil `dev` relance aussi
      le recalcul complet au démarrage, qui refait les chances.
- [ ] Un échec du calcul au démarrage est journalisé, n'empêche pas le démarrage et laisse les valeurs précédentes :
      prouvé par test unitaire ; moyens : aucun.
- [ ] Un match sans ligne de chance reste listé, avec une chance vide, sans `500` : prouvé par test PostgreSQL ;
      moyens : Docker.
- [ ] La chance ne dépend ni des filtres, ni de la page, ni du tri : prouvé par test ; moyens : aucun.
- [ ] La nouvelle chance fait mieux que l'actuelle sur le vrai historique : rejeu ponctuel pendant Vérifier, avec les
      scripts de `analysis/` et les matchs relus par l'API publique. L'écart Java/Python doit rester ≤ 1e-6 et le
      Brier de la chance publiée, bornée, ≤ 0,180 sur les 1 085 matchs des 5 dernières saisons, contre 0,205
      aujourd'hui. Résultat consigné dans `4-verification.md`, aucune donnée de production dans le dépôt (Q12 bis a).
      Moyens : accès à l'API publique de production, sans jeton.
- [ ] Conditions réelles (`make dev`, sur une base locale reconstruite à cause du seed `V9999`) :
    - l'historique public renvoie des chances dans [0,01 ; 0,99], de somme 1 ;
    - un match créé par le code d'accès `PUBLIC` (`POST /api/v1/kicker/matches/public`, sans jeton) répond `201` avec
      sa chance, et la lecture renvoie la même ;
    - après un redémarrage, les valeurs sont identiques ;
    - la table de chances compte une ligne par match.

  Moyens : Docker, aucun jeton.
- [ ] Le recalcul complet reste sous 3 s sur environ 1 500 matchs : `make dev`, script de jeu de données de
      `elo-recalculation`, logs `[DEV]` ; moyens : Docker.
- [ ] Suppression d'un match en conditions réelles : checklist de l'utilisateur, avec un jeton `ADMIN` (Q15 a).
- [ ] La doc est à jour (« Visibilité de l'ELO », calcul de la chance, API, ADR 0009) : relecture.

## Faits trouvés

- Calcul actuel de la chance, à la lecture (`src/main/java/com/leogouchon/hubscore/kicker_match_service/service/impl/KickerMatchServiceDefault.java:227`,
  `:294`, `:334-436`). La chance sort par la liste, le détail et les deux réponses `201`
  (`kicker_match_service/controller/KickerMatchController.java:72`, `:87`, `:114`, `:132`), en `Double`
  (`kicker_match_service/dto/KickerMatchResponseDTO.java:30-31`).
- kicker-app (`c:/Users/L.GOUCHON/orca/kicker-app`, `f61a6d3`) type la chance en `number`, non nul
  (`src/types/Match.type.ts:14-15`), et affiche `Math.round(winChance * 100)%`
  (`src/modules/history/components/MatchCard.tsx:139-142`) : une chance vide s'affiche « 0 % ».
- Le recalcul lit les matchs par `ORDER BY created_at`, sans second critère
  (`kicker_match_service/repository/KickerMatchRepository.java:152-156`). 242 matchs de production partagent trois
  instants. Le même défaut d'ordre touche l'ELO : il est antérieur à la feature et absent de `docs/tech-debt.md`, à
  ajouter par le PO.
- Le score n'est pas validé à la saisie (`kicker_match_service/dto/KickerMatchRequestDTO.java:24-27`) ; en production,
  l'écart va de 1 à 16. Une faute de frappe (écart 1 010) déplace 643 matchs de plus de 5 points ; avec l'écart
  plafonné à 20, seulement 4 (`C:/Users/L.GOUCHON/AppData/Local/Temp/claude/s/226794032497/scratchpad/qa/cap.py`).
- Méthode sur les données de production (120 j / 7 / 4) : premier match à 0,5, probabilités brutes de 0,0014 à
  0,9961, symétrie exacte, Brier 0,1764 sur les 1 085 derniers matchs (`scratchpad/qa/edge.py`, `ext.py`).
- Java n'a ni `erf` ni loi normale dans sa bibliothèque standard, et `pom.xml` n'a pas Commons Math.
- Le rattrapage des succès au démarrage (`kicker_match_service/scheduling/KickerAchievementScheduler.java:15-36`)
  écoute `ApplicationReadyEvent`, ne tourne pas en profil `test` (`@Profile("!test")`), et journalise un échec sans
  arrêter l'application.
- Le profil `dev` recalcule tout au démarrage (`kicker_common/dev_tools/DevBootstrapRunner.java:31`) ; en production,
  rien ne recalcule au démarrage (`docs/architecture/elo-and-stats.md:55`).
- Les ELO courants portent un verrou optimiste
  (`src/main/java/com/leogouchon/hubscore/player_service/entity/PlayerKickerInformations.java:19`) : deux créations
  simultanées qui partagent un joueur ne passent pas toutes les deux.
- Les lignes d'ELO sont supprimées en cascade avec leur match
  (`src/main/resources/db/migration/V12__update_foreign_keys_for_kicker_match_cascade.sql`). Les matchs ne sont pas
  supprimés en cascade avec un joueur (`V3__add_kicker_matches_table.sql:12-15`).
- Le test de référence de l'ELO
  (`src/test/java/com/leogouchon/hubscore/kicker_match_service/service/KickerMatchServiceDefaultEloRecalculationTests.java:86-173`)
  vide ses tables par `TRUNCATE` ; son scénario traverse le changement d'heure du 2026-03-29 (`:79-80`). `created_at`
  est un `TIMESTAMP` sans fuseau (`kicker_match_service/entity/KickerMatches.java:31-33`, `docs/tech-debt.md:44`).
- Le seed contient un code d'accès actif `PUBLIC` (`src/main/resources/db/dev-data/V9999__seed_dev_data.sql:2620-2623`).
  À cause de ce seed `V9999`, une nouvelle migration impose de reconstruire la base locale
  (`docs/conventions/persistence.md:25`).
- Mesure de la feature `elo-recalculation` : environ 1 s sur 1 523 matchs, pour un budget de 3 s
  (`specs/elo-recalculation/4-verification.md:26`, `specs/elo-recalculation/measurement-dataset.sql`).
- Sans Docker, les tests Testcontainers sont ignorés, y compris par `make test` (`docs/conventions/testing.md:116-118`).
- ADR 0009 (`docs/decisions/0009-chance-de-victoire-ecart-de-buts.md:43-45`) : chance calculée à chaque écriture de
  match, et toutes les chances (pas l'ELO) recalculées à chaque démarrage. Coût mesuré par Tech : environ 32 ms de
  calcul pour 1 500 matchs, plus la réécriture d'environ 1 500 lignes (`tours.md`, Q17).
- Les forces sont estimées ensemble sur tous les matchs antérieurs : supprimer un match change la chance de tous les
  matchs suivants, même ceux où ses joueurs ne jouent pas (`tours.md`, Q18).
- `KickerAchievementSchedulerTests` est le modèle de test d'un traitement de démarrage qui journalise son échec
  (`src/test/java/com/leogouchon/hubscore/kicker_match_service/scheduling/`).
- Docs encore à mettre à jour : `docs/architecture/elo-and-stats.md:66-83` (« Visibilité de l'ELO » et chance de
  victoire), `docs/architecture/api.md:71-72`. Le glossaire est fait (Chance de victoire, Force, Score, Recalcul de
  l'ELO).

## Questions ouvertes

- aucune
