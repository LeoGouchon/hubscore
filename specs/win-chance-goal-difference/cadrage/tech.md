# Persona Tech : chance de victoire par l'écart de buts

## Ce que je retiens

À jour des réponses des tours 1 et 2 (`tours.md`, Q1 à Q18).

### Solution retenue (angle technique)

- La chance de victoire des matchs de l'historique est calculée par la méthode « écart de buts » (ADR 0009) à la
  place du calcul fondé sur l'ELO. Chaque joueur a une **force** (glossaire), estimée sans seuil de matchs (Q5).
- La chance d'un match ne dépend que des matchs **strictement antérieurs** (Q10) : des matchs du même instant ne se
  voient pas entre eux. Ajouter un match à la fin ne change aucune chance déjà calculée ; supprimer un match change
  celles de tous les matchs suivants, y compris ceux où ses joueurs ne jouent pas (les forces sont estimées
  ensemble).
- **Calculée à l'écriture, stockée, lue telle quelle** (Q6, Q7) : une table dédiée, une ligne par match. Un service
  dédié, appelé par la façade de l'ELO (pas une implémentation de `KickerEloService`), la calcule :
    - à la création : seule la chance du nouveau match, dans la même transaction que l'ELO. Un échec refuse le match
      comme aujourd'hui un échec de l'ELO (découle de Q14 : jamais de chance absente) ;
    - au recalcul complet (suppression d'un match, recalcul admin) : toutes les chances, dans la transaction du
      recalcul ;
    - à chaque démarrage (Q14, Q17) : les chances de tous les matchs, pas l'ELO, écritures de match bloquées pendant
      le calcul ; un échec est journalisé sans empêcher le démarrage. Le premier déploiement et tout changement de
      paramètre s'appliquent ainsi sans action d'admin.
- La lecture de l'historique (liste, détail, réponse des deux créations) lit la valeur stockée ; l'ancien calcul
  (pondération 70/30 des ELO avant match, 1500 sous 10 matchs) est supprimé.
- Le calcul part d'une composition d'équipes et d'une date : le futur endpoint de prédiction le réutilisera, sans rien
  écrire pour lui maintenant.
- L'écart de buts d'un match est plafonné à 20 (Q13), ce qui ne touche aucun score valide (de 10 à −10).
- La chance est bornée entre 1 % et 99 % (Q3). Le calcul rend la probabilité brute (celle que compare le test au
  script Python) ; la borne est appliquée une fois, avant l'enregistrement : la valeur stockée est la valeur publiée.
- Paramètres en constantes du code (Q8), fixés après extension de la grille par le script versionné dans
  `specs/win-chance-goal-difference/analysis/` (Q9).
- L'ELO, sa formule de résultat attendu et la matrice théorique ne changent pas.

### Données et contrats

- **Contrat d'API inchangé** : mêmes champs `winChanceTeamA` / `winChanceTeamB` (entre 0,01 et 0,99,
  `winChanceTeamB = 1 - winChanceTeamA`) dans la liste, le détail et la réponse des deux créations de match. Seules
  les valeurs changent, pour tous les matchs. Pas de rupture avec kicker-app, aucune modification du front.
- **Nouvelle table** (migration Flyway) : une ligne par match, la chance de l'équipe A, non nulle, bornée par une
  contrainte en base, supprimée avec son match (suppression en cascade : sans elle, la suppression d'un match
  échouerait). La chance de B se déduit.
- **Données existantes** : les 1 493 matchs reçoivent leur chance au démarrage qui suit le déploiement, puis à chaque
  démarrage.
- **Preuves** (Q12 bis) : un test unitaire compare le calcul Java aux chances du script Python sur une dizaine de
  matchs inventés (au millionième) ; une fois, pendant Vérifier, rejeu des vrais matchs (API publique), Brier ≤ 0,180
  sur les 1 085 matchs des 5 dernières saisons. Aucune donnée de production dans le dépôt.
- **Vue matérialisée, succès** : aucun effet, ils ne lisent pas la chance.
- **Données lues par le calcul** : date, scores et joueurs des matchs antérieurs. L'ELO n'y entre plus.
- **Aucune nouvelle dépendance** : système linéaire (31 joueurs) et loi normale (Java n'a pas d'`erf`) écrits à la
  main, testés contre le script.
- Aucun échange avec l'identity server ; aucune donnée personnelle nouvelle.

### Hors périmètre

- L'endpoint de chance d'un match pas encore joué et l'estimation des buts du perdant (ticket de fin).
- Le suivi de la pertinence dans le temps (Q4 : l'analyse se refait hors ligne avec le script).
- L'ordre des matchs de même instant dans le recalcul de l'ELO et la pagination (dette à reporter, pas à corriger
  ici).
- La validation du score à la saisie (dette existante).

### Décisions

- Contrat d'API conservé tel quel : aucune coordination avec kicker-app.
- Table dédiée, calcul à l'écriture par un service dédié appelé par la façade (Q6, Q7).
- Constantes dans le code (Q8) ; script versionné et grille étendue (Q9).
- Matchs strictement antérieurs (Q10) ; force sans seuil de 10 matchs (Q5, écart accepté) ; écart plafonné à 20
  (Q13) ; chance bornée entre 1 % et 99 % (Q3).
- Jamais de chance absente : toutes les chances recalculées à chaque démarrage, sans l'ELO (Q14, Q17) ; calcul à la
  création dans la transaction de l'ELO.
- Preuves : test Java contre le script Python, rejeu unique des vrais matchs pendant Vérifier (Q12 bis).
- ADR 0009 écrit (Q11, complété par Q17) ; glossaire à jour (« Chance de victoire » sans « de ses joueurs », Q18 ;
  « Recalcul de l'ELO » qui recalcule aussi les chances, Q16) ; pas de nouvelle librairie.

## Faits trouvés

- La chance est recalculée à chaque lecture, dans `getMatches` (`KickerMatchServiceDefault.java:151-251`) et
  `getMatchResponseDTO` (`:257-316`) ; les deux créations renvoient `getMatchResponseDTO`
  (`KickerMatchController.java:114`, `:132`).
- Ancien calcul à supprimer : `getWinChanceTeamA`, `getTeamWeightedElo`, `getPlayerWeightedElo`
  (`KickerMatchServiceDefault.java:334-436`) et les cartes « brutes » d'ELO avant match qui ne servent qu'à lui
  (lignes 189-198 et 270-273). Les cartes « visibles » restent (ELO avant match affiché par joueur).
- Lecture groupée existante à reproduire pour la chance : `KickerEloRepository.findAllByMatchIdIn`
  (`KickerEloRepository.java:37`), une requête par page.
- `EloCalculatorService.expectedResult` sert à l'ELO et à la matrice (`EloCalculatorDefault.java:75`, `:83` ;
  `EloMatrixServiceDefault.java:32` ; `GlobalKickerEloService.java:85` ; `SeasonalKickerEloService.java:90`) : on n'y
  touche pas.
- Le plafond de 20 existe déjà pour l'ELO : `MAX_SCORE_DIFFERENCE = 20`, privé (`EloCalculatorDefault.java:37`).
- Aucun test n'asserte aujourd'hui la chance de victoire (aucune occurrence de `winChance` dans `src/test`).
- kicker-app : `winChanceTeamA: number` et `winChanceTeamB: number` non optionnels (`src/types/Match.type.ts:14-15`),
  affichés `Math.round(x * 100)%` dans l'historique seulement (`src/modules/history/components/MatchCard.tsx:139`,
  `:142`) ; une valeur absente s'afficherait « 0 % ».
- Façade : `recalculateElo` verrouille les écritures de match, lit tous les matchs une fois et les passe à chaque
  `KickerEloService` (`KickerEloRecalculationServiceDefault.java:41-49`) ; `handleMatchCreated` appelle
  `calculateElo` de chacun (`:51-63`). Les succès y sont appelés explicitement : même modèle pour la chance.
- Suppression : le match est supprimé et écrit en base avant le recalcul (`KickerMatchServiceDefault.java:139-143`) :
  la clé étrangère de la nouvelle table doit être `ON DELETE CASCADE`, comme celles de l'ELO (V12).
- L'ELO saisonnier écrit puis vide le contexte de persistance à la création (`SeasonalKickerEloService.java:128-129`) :
  calculer la chance après l'ELO garantit que le match est écrit avant l'insertion de sa ligne (clé étrangère), et
  rien ne doit modifier l'entité match après ce point.
- Précédents pour le démarrage : rattrapage des succès à chaque démarrage hors profil `test`, échec journalisé sans
  bloquer le démarrage (`KickerAchievementScheduler.java:28-36`) ; recalcul complet en profil `dev` seulement
  (`DevBootstrapRunner.java:32`), qui couvrira aussi la chance en dev via la façade.
- Relancer le recalcul **complet** (ELO compris) à chaque démarrage en production serait risqué : le recalcul trie
  par `created_at` seul (`KickerMatchRepository.java:156`), l'ordre des 242 matchs importés de même instant dépend de
  PostgreSQL, et leur ELO pourrait changer d'un redémarrage à l'autre. Le démarrage ne doit recalculer que les
  chances. Cet ordre non garanti (ELO et pagination, `KickerMatchServiceDefault.java:154`) est absent de
  `docs/tech-debt.md`.
- Le serveur web accepte des requêtes avant `ApplicationReadyEvent` : au premier démarrage, la chance est absente le
  temps du calcul (de l'ordre de la seconde au plus).
- Insertion par lots JDBC à reproduire pour le recalcul (`KickerEloRepositoryCustomImpl.java:20-28`).
- Charger l'historique en entités déclencherait les 5 relations `EAGER` de `KickerMatches` : la lecture pour le calcul
  passera par une projection (date, scores, identifiants des joueurs).
- Dernière migration de ce worktree : V21 ; la nouvelle sera V22, à revérifier sur `origin/dev` au moment du plan.
- Données de production : 1 493 matchs, **31 joueurs**, aucun match nul ; 242 matchs importés partagent 3 instants
  (2025-05-01 00:00:00.000, .001, .002), toute la saison 2025-T2, hors des 5 saisons évaluées.
- **Coût mesuré en Java** (code naïf, données synthétiques à 31 joueurs, poste de dev ;
  `C:\Users\L.GOUCHON\AppData\Local\Temp\claude\s\226794032497\scratchpad\bench\Bench.java`) : toutes les chances de
  l'historique en un passage, 32 ms pour 1 500 matchs, 153 ms pour 6 000 ; la chance d'un nouveau match est de
  l'ordre de la milliseconde. Lecture et écriture en base non comprises.
- ADR 0009 relu après le tour 2 : conforme aux faits ci-dessus, recalcul des chances à chaque démarrage compris.
- Glossaire à jour (`docs/glossary.md:85-88`, `:95-97`). Restent à mettre à jour dans la PR :
  `docs/architecture/api.md` (`recalculate-elo`, « recalcule tout l'ELO ») et `docs/architecture/elo-and-stats.md`
  (« Chance de victoire », « Visibilité de l'ELO », création, suppression et recalcul).

## Questions ouvertes

- aucune
