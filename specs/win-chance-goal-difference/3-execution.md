# Journal d'exécution : chance de victoire par l'écart de buts

- **Statut** : en cours (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `docs(specs): tune win chance parameters for win-chance-goal-difference`. Vérification :
  `python tune.py` (1 496 matchs) → production demi-vie 90 j, écart-type a priori 7, bruit 4, aucune au bord de la
  grille ; Brier du protocole 0,1772 ≤ 0,180 ; `python reference.py` → S1 = S2 = 0,5000000000.

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Tâche 1** : `tune.py` importe seulement `R, y, n, Q, qi, L, brier` de `variants` (au lieu de `*`) ; évite de masquer
  ses propres noms (`d`, `te`, `p`) ; aucun effet sur le résultat.

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

## Bilan

À remplir quand toutes les tâches sont faites.
