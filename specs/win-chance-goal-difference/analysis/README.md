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
```

Protocole commun : chaque match est prédit avec les seuls matchs précédents ; pour chacune des 5 dernières saisons,
les réglages sont choisis sur les saisons qui la précèdent. La méthode retenue est la fonction `margin` de
`methods.py` (paramètres mesurés : demi-vie 120 jours, écart-type a priori 7 buts, bruit 4 buts).

## Contrôles des personas du cadrage

- `metier_check.py` : chiffres de la persona Métier (joueurs à moins de 10 matchs, chances extrêmes, même instant).
- `qa/edge.py data/matches.json` (puis `qa/cap.py`, `qa/ext.py` depuis `qa/`) : cas limites de la persona QA
  (plafond de l'écart, symétrie, matchs au même instant).
- `bench/Bench.java` : mesure du coût du calcul en Java par la persona Tech (données synthétiques).
