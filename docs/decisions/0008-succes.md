# 0008. Succès : règles dans le code, obtentions en base, réévaluées sur l'historique

- **Statut** : Proposé
- **Date** : 2026-11-30

## Contexte

Hubscore ajoute des **succès** (voir le [glossaire](../glossary.md#succès)) : des objectifs à seuils fixes, découpés
en niveaux, obtenus automatiquement à partir des matchs (victoires, podium de saison, sommet d'ELO…). Le catalogue
s'enrichira par branches successives : la première pose la mécanique et quelques succès, les suivantes n'ajoutent
qu'une règle chacune.

Deux exigences tirent en sens contraire : un succès obtenu ne doit jamais se perdre en jouant, mais l'historique des
matchs peut être corrigé (suppression d'un match, recalcul de l'ELO), et un succès qui n'a finalement jamais été
mérité ne doit pas rester.

## Options envisagées

1. **Catalogue administrable en base** (succès et seuils modifiables par un admin) : souple pour les seuils, mais
   chaque nouveau type de condition demande du code de toute façon ; il faut un écran d'administration, et changer
   un seuil à chaud pose la question des niveaux déjà obtenus.
2. **Succès calculés à chaque lecture, rien en base** : toujours cohérents avec l'historique, mais le coût grandit
   avec l'historique (podiums de toutes les saisons recalculés à chaque fiche joueur) et les dates d'obtention doivent
   être recalculées à chaque fois.
3. **Règles dans le code, obtentions en base, réévaluées sur l'historique** : chaque succès est une règle du code ;
   les niveaux obtenus sont enregistrés avec leur date et réévalués quand l'historique d'un joueur change.

## Décision

Nous retenons l'**option 3** :

- un succès est une règle du code : un code stable, des niveaux à seuils fixes et la mesure qui les compare,
  calculée sur l'historique des matchs. Ajouter, retirer ou changer un succès demande un déploiement ;
- un niveau obtenu est enregistré en base avec sa date d'obtention : le moment de l'historique où le seuil a été
  franchi (le match concerné, ou la fin de la saison pour un podium) ;
- avec les niveaux, la **valeur actuelle** du joueur pour chaque succès (37 victoires, 4 titres de champion) est
  enregistrée et mise à jour à chaque évaluation : la lecture d'une fiche ne recalcule rien, et le nombre de niveaux
  ne suffirait pas à la retrouver (4 titres donnent le niveau 3) ;
- un succès exprime « la condition a été remplie à un moment de l'historique » : jouer ne le retire jamais (une
  série finie, un ELO qui redescend gardent leur succès) ;
- l'évaluation après un match ne porte que sur ses joueurs, et à la fin d'une saison sur ses joueurs classés ;
- après une correction de l'historique (suppression d'un match, recalcul de l'ELO), **tous les joueurs** sont
  réévalués comme au rattrapage, dans la même transaction que la correction : l'ELO se propage d'un match à l'autre,
  donc un joueur absent du match supprimé peut perdre un niveau (dates recalculées, niveaux retirés s'ils ne sont
  plus mérités) ;
- un rattrapage complet, idempotent, aligne la base sur le catalogue au déploiement (historique existant, seuil
  modifié, nouveau succès).

## Conséquences

- **Positives** : un nouveau succès = une règle et ses tests, sans migration ; lecture d'une fiche peu coûteuse ;
  dates d'obtention conservées ; une correction de l'historique reste juste.
- **Négatives / coûts** : changer un seuil demande un déploiement ; chaque écriture qui modifie l'historique doit
  déclencher la réévaluation, sinon la base diverge jusqu'au prochain rattrapage.
- **Suivi** : documenter la mécanique dans `docs/architecture/` une fois implémentée ; tout nouveau chemin
  d'écriture de match doit déclencher l'évaluation des succès, ce que garantit le passage de toute écriture de match
  par la façade du recalcul de l'ELO.
