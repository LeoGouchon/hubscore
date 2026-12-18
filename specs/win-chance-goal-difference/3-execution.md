# Journal d'exécution : chance de victoire par l'écart de buts

- **Statut** : à valider (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `docs(specs): tune win chance parameters for win-chance-goal-difference`. Vérification :
  `python tune.py` (1 496 matchs) → production demi-vie 90 j, écart-type a priori 7, bruit 4, aucune au bord de la
  grille ; Brier du protocole 0,1772 ≤ 0,180 ; `python reference.py` → S1 = S2 = 0,5000000000.
- **Tâche 2** : faite. Commit `feat(kicker): add kicker_match_win_chances table`. Vérification : `./mvnw -B test` →
  BUILD SUCCESS, 192 tests, 0 échec, 0 erreur, 0 ignoré (`KickerMatchWinChanceRepositoryTests` 3/3,
  `KickerMatchRepositoryTests` 7/7 sur PostgreSQL).
- **Tâche 3** : faite. Commit `feat(kicker): add goal difference win chance calculator`. Vérification : `./mvnw -B test`
  → BUILD SUCCESS, 202 tests, 0 échec, 0 erreur, 0 ignoré (`WinChanceCalculatorServiceDefaultTests` 10/10, dont les
  10 valeurs de `reference.py` à 1e-6).
- **Tâche 4** : faite. Commit `feat(kicker): store win chance of matches`. Vérification : `./mvnw -B test` → BUILD
  SUCCESS, 207 tests, 0 échec, 0 erreur, 0 ignoré (`KickerWinChanceServiceDefaultTests` 5/5).
- **Tâche 5** : faite. Commit `feat(kicker): recalculate win chances on match writes and at startup`. Vérification :
  `./mvnw -B test` → BUILD SUCCESS, 216 tests, 0 échec, 0 erreur, 0 ignoré (`KickerMatchServiceDefaultWinChanceTests`
  5/5 et `KickerMatchServiceDefaultEloRecalculationTests` 3/3 sur PostgreSQL, façade 8/8, scheduler 2/2).
- **Tâche 6** : faite. Commit `feat(kicker): read stored win chance in match history`. Vérification : `./mvnw -B test`
  → BUILD SUCCESS, 224 tests, 0 échec, 0 erreur, 0 ignoré (`KickerMatchControllerTests` 4/4 filtres actifs,
  `KickerMatchServiceDefaultTests` 7/7, `KickerMatchServiceDefaultWinChanceTests` 7/7) ; `grep -n
  "WeightedElo\|EloCalculatorService" …/KickerMatchServiceDefault.java` → aucune occurrence.
- **Tâche 7** : faite, étape 5 **non vérifiée**. Commit `docs(specs): add win chance replay scripts for
  win-chance-goal-difference`. Vérification : contrôle hors ligne sur `data/matches.json` (production, anciennes
  chances) : `python check.py` → 1 496 matchs, 0 chance vide, Brier 0,2055 sur les 1 088 matchs des 5 dernières
  saisons (0,205 attendu pour l'ancienne chance) ; `python load_local.py` → 31 joueurs, 1 496 matchs, aucun nom réel.
  Aucun fichier Java touché : la preuve `./mvnw -B test` de la tâche 6 (224 tests, 0 échec) vaut pour cet état.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 1** : `tune.py` importe seulement `R, y, n, Q, qi, L, brier` de `variants` (au lieu de `*`) ; évite de masquer
  ses propres noms (`d`, `te`, `p`) ; aucun effet sur le résultat.
- **Tâche 2** : dans `KickerMatchRepositoryTests`, appel qualifié `TestKickerMatchRows.insertMatch` (la méthode locale
  `insertMatch` masque l'import statique) ; identifiants fixes `…0001` à `…0004` pour que l'ordre des UUID soit le même
  en Java et en PostgreSQL.
- **Tâche 3** : `TestWinChanceScenario` ajoute deux aides, `scenarioMatch(n)` et `history()`, au contrat du plan ;
  `normalCdf` teste `!(|x| <= 8)` au lieu de `|x| > 8` pour qu'un `NaN` ne boucle pas sans fin ; les matrices sont
  remplies seulement sur les joueurs de chaque match (2 à 4 termes), même résultat qu'en dense.
- **Tâche 5** : la ligne de dette « ordre des matchs du même instant » est en P1 (l'ELO de ces matchs peut changer
  d'un recalcul à l'autre) ; le test d'échec à la création vérifie aussi qu'aucun rappel après commit n'est
  enregistré (succès non programmés).
- **Tâche 6** : la lecture du détail et de la liste vérifie aussi `verifyNoInteractions(eloRecalculationService)`
  (aucun calcul à la lecture) ; `docs/conventions/testing.md` compte désormais deux tests de controller
  (`KickerAchievementControllerTests` existait déjà, filtres actifs) ; doc : un match sans ligne est renvoyé avec des
  chances `null`.
- **Tâche 7** : étape 5 (rejeu contre l'API locale de `make dev`) non faite : les ports 5432 et 8080 sont tenus par un
  `postgres` et un `httpd` natifs (hors Docker, pas un autre worktree), et le profil interdit de changer de port ; le
  rejeu réel est de toute façon prévu dans Vérifier (critère « rejeu unique »), qui demandera de libérer ces ports.
  Le README fait `make build && make dev` (et non `make dev` seul, qui garde une image périmée).

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

- `src/main/java/com/leogouchon/hubscore/kicker_match_service/service/impl/WinChanceCalculatorServiceDefault.java:31` :
  calcul direct en O(n²) sur un recalcul complet ; passer à une mise à jour incrémentale au-delà d'environ 10 000
  matchs (mesure des 3 s pendant Vérifier).

## Bilan

La chance de victoire « écart de buts » (demi-vie 90 jours, écart-type a priori 7, bruit 4, refixés par `tune.py`)
remplace la chance ELO : calculée par `WinChanceCalculatorServiceDefault`, bornée et stockée dans
`kicker_match_win_chances` (V22) par la façade à la création, à la suppression, au recalcul et au démarrage, et lue
telle quelle par la liste et le détail. Contrat d'API inchangé ; 224 tests verts sur PostgreSQL ; doc et ADR 0009 à jour.

À regarder en priorité pendant Vérifier :

1. **Conditions réelles et rejeu** jamais lancés : ports 5432 et 8080 tenus par un `postgres` et un `httpd` natifs,
   et worktree sans `config/application.yml` ni `.env` (`make install`). À libérer avant Vérifier.
2. **Performance** : recalcul complet en O(n²) (raccourci noté) ; la limite de 3 s sur environ 1 500 matchs n'est pas
   encore mesurée.
3. **Démarrage** : sur une base vide, `insertAll` d'une liste vide n'est couvert que par Mockito, pas sur PostgreSQL ;
   le recalcul au démarrage cohabite en profil `dev` avec celui de `DevBootstrapRunner` (même verrou).
4. **Création par code d'accès** (`createMatchWithCode`) : la chance y est calculée par le même chemin, mais aucun test
   PostgreSQL ne couvre ce parcours (dette déjà listée).
