# Analyse : chance de victoire

Scripts de l'analyse qui a comparé la chance de victoire aux résultats réels et choisi la méthode « écart de buts »
(voir `../1-brief.md` et l'[ADR 0009](../../../docs/decisions/0009-chance-de-victoire-ecart-de-buts.md)). Ce sont
les scripts d'exploration tels qu'ils ont servi, non retouchés.

**Données** : `fetch.mjs` relit tous les matchs par l'API publique de production (sans jeton) et écrit
`data/matches.json`, sans les noms des joueurs. Le dossier `data/` est ignoré par Git : aucune donnée de production
dans le dépôt.

## Lancer

Depuis ce dossier, avec Node 18+ et Python 3 + numpy :

```bash
node fetch.mjs          # télécharge data/matches.json
python replay.py        # rejoue l'ELO : doit redonner exactement les chances et ELO de l'API
python eval.py          # calibration de la chance actuelle (tableaux par tranche, par saison)
python variants.py      # variantes ELO (pondération, diviseur), réglées sur les saisons passées
python final.py         # calibration actuel / 30-70 div 440
python methods.py       # autres méthodes (Elo V/D, TrueSkill, Bradley-Terry, écart de buts, duo) : ~25 min
python goals.py         # écart de buts : estimation des buts du perdant
python cost.py          # temps de calcul en Python pur
python tune.py          # grille étendue, paramètres de production (~2 min)
python reference.py     # probabilités brutes du scénario figé du test Java
```

Protocole commun : chaque match est prédit avec les seuls matchs précédents ; pour chacune des 5 dernières saisons,
les réglages sont choisis sur les saisons qui la précèdent. La méthode retenue est la fonction `margin` de
`methods.py` (paramètres mesurés pendant le cadrage : demi-vie 120 jours, écart-type a priori 7 buts, bruit 4 buts),
refixés par `tune.py` (section suivante).

## Paramètres retenus

`tune.py` (1 496 matchs relus le 2026-12-18, 31 joueurs) rejoue la fonction `margin_strict` : celle de `margin`, mais
chaque match ne voit que les matchs **strictement antérieurs** (ceux du même instant ne se voient pas) et l'écart de
buts est plafonné à ±20, comme le code Java.

- **Grille finale** : demi-vie {60, 90, 120, 180, 240, 480, 5000} jours × écart-type a priori {5, 7, 10, 14, 20}
  buts × bruit {2,5 ; 3 ; 3,5 ; 4 ; 4,5 ; 5 ; 6} buts. Aucune valeur retenue n'est au bord de la grille.
- **Protocole** (réglage sur les seules saisons passées, score sur la suivante, 1 088 matchs des 5 dernières
  saisons) : Brier 0,1772, favori annoncé à 70,7 % pour 72,8 % de victoires réelles.
- **Valeurs de production** (plus petit log-loss moyen sur tous les matchs) : **demi-vie 90 jours, écart-type a priori
  7 buts, bruit 4 buts** ; Brier 0,1765 sur les 5 dernières saisons. Elles sont les constantes de `tune.py`, copiées
  dans `WinChanceCalculatorServiceDefault`.
- **Valeurs de référence** : `reference.py` calcule avec ces constantes les probabilités brutes du scénario figé
  (10 matchs inventés), recopiées dans `TestWinChanceScenario`.

## Contrôles des personas du cadrage

- `metier_check.py` : chiffres de la persona Métier (joueurs à moins de 10 matchs, chances extrêmes, même instant).
- `qa/edge.py data/matches.json` (puis `qa/cap.py`, `qa/ext.py` depuis `qa/`) : cas limites de la persona QA
  (plafond de l'écart, symétrie, matchs au même instant).
- `bench/Bench.java` : mesure du coût du calcul en Java par la persona Tech (données synthétiques).
