# 0009. Chance de victoire par l'écart de buts, distincte de l'ELO

- **Statut** : Accepté
- **Date** : 2026-12-18

## Contexte

L'historique des matchs affiche la **chance de victoire** de chaque équipe avant le match (voir le
[glossaire](../glossary.md#classement-et-elo)). Elle était déduite de l'ELO avant match des joueurs (70 % saisonnier,
30 % global, 1500 pour un ELO non visible), avec la formule du résultat attendu de l'ELO.

Avec plus de 1 500 matchs, on a comparé ces chances aux résultats réels : chaque match des 5 dernières saisons
(1 085 matchs) prédit avec les seuls matchs précédents, et réglages choisis sur les saisons passées. La chance ELO
s'avère trop prudente : le favori est annoncé à 63 % en moyenne et gagne 69,5 % de ses matchs (score de Brier 0,205,
0,25 étant un pile ou face).

## Options envisagées

1. **Garder l'ELO, mieux réglé** (30 % saisonnier, 70 % global, diviseur 440) : quelques lignes, chance bien
   calibrée (Brier 0,195), mais elle désigne le favori à peine mieux.
2. **Bradley-Terry avec oubli** (forces réestimées sur les victoires et défaites, les vieux matchs pesant moins) :
   Brier 0,178, mais ignore l'écart de buts.
3. **Écart de buts** : la force de chaque joueur, en buts, est estimée par une régression bayésienne sur les écarts de
   buts des matchs passés, avec oubli exponentiel ; la chance est la probabilité que l'écart attendu soit positif,
   compte tenu de l'incertitude. Brier 0,177, meilleur que l'option 1 sur chacune des 5 saisons.
4. **Variantes écartées** : TrueSkill (Brier 0,178, trop confiant), un bonus par duo (n'améliore rien).

Pour le support : calculer la chance à chaque lecture de l'historique (route publique, coût qui grandit avec
l'historique) ou la calculer à chaque écriture de match et la stocker.

## Décision

Nous calculons la chance de victoire par l'**écart de buts** (option 3), séparément de l'ELO :

- l'ELO reste la note qui classe les joueurs, et ses formules ne changent pas ; la chance de victoire ne s'en déduit
  plus, et n'est donc pas le résultat attendu qui sert au gain d'ELO ;
- la chance d'un match ne dépend que des matchs **strictement antérieurs** ; des matchs enregistrés au même instant
  ne se voient pas entre eux ;
- tout joueur compte dès son premier match : le seuil de 10 matchs reste une règle d'affichage de l'ELO, et
  l'incertitude du modèle ramène déjà la chance d'un nouveau joueur vers 50 % ;
- les paramètres (demi-vie de l'oubli, écart-type a priori de la force, bruit sur l'écart de buts) sont des constantes
  du code, fixées par le script d'analyse versionné dans `specs/win-chance-goal-difference/` : demi-vie 90 jours,
  écart-type a priori 7 buts, bruit 4 buts (`analysis/tune.py`, Brier 0,177 sur les 5 dernières saisons avec des
  réglages choisis sur les seules saisons passées) ;
- la chance est **calculée à chaque écriture de match** (création, suppression, recalcul), par la façade qui gère déjà
  l'ELO, et stockée en base ; la lecture de l'historique ne fait que la lire. Les chances de tous les matchs
  (pas l'ELO) sont aussi recalculées à chaque démarrage : un changement de paramètre s'applique sans action manuelle.

## Conséquences

- **Positives** : des chances plus justes et plus tranchées ; une lecture qui ne coûte rien sur une route publique ;
  une force par joueur réutilisable pour prédire un match pas encore joué.
- **Négatives / coûts** : deux modèles coexistent, et une équipe favorite à l'ELO peut être annoncée outsider ; une
  table de plus à tenir à jour à chaque écriture de match ; changer un paramètre demande une release et recalcule
  toutes les chances de l'historique.
- **Suivi** : décrire le calcul dans `docs/architecture/elo-and-stats.md` ; reporter dans le glossaire de kicker-app
  les termes « Chance de victoire », « Force » et « Score » ; refaire la mesure avec le script quand l'historique aura bien grandi.
