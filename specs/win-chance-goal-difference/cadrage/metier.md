# Persona Métier : chance de victoire par l'écart de buts

## Ce que je retiens

### Besoin

Chaque match de l'historique affiche la chance de victoire de chaque équipe avant le match. Aujourd'hui elle sous-estime
le favori (annoncé à 63,1 %, il gagne 69,5 % du temps ; Brier 0,205). Le demandeur veut une estimation pertinente,
mesurée contre les résultats réels de plus de 1 500 matchs. Il a choisi la méthode « écart de buts » (Brier 0,177,
favori annoncé à 71,5 % pour 73,2 % de victoires réelles, meilleure que l'actuelle sur chacune des 5 dernières saisons).

**On saura que c'est résolu** quand le calcul Java redonne au millionième près les chances du script Python sur une
dizaine de matchs inventés (test joué à chaque build), et quand, une fois pendant Vérifier, le rejeu des vrais matchs
lus par l'API publique donne un Brier d'au plus 0,180 sur les 1 085 matchs des 5 dernières saisons (0,205 aujourd'hui),
sans donnée de production dans le dépôt (Q12 bis a). Aucun suivi de la pertinence n'est prévu ensuite : l'analyse se
refait hors ligne, au besoin, avec le script versionné (Q4 b, Q9 a).

### Solution retenue (vue de l'extérieur)

Les champs de chance de victoire des deux équipes gardent leur nom et leur format (probabilité entre 0 et 1, somme
égale à 1). Seule leur valeur change, pour tous les matchs de l'historique, partout où un match est renvoyé : liste,
détail, réponse à la création (connecté ou par code d'accès). Rien n'est ajouté ni retiré ; kicker-app n'a rien à
changer pour afficher la nouvelle valeur. La chance est calculée quand l'historique change (création, suppression,
recalcul) et à chaque démarrage, puis conservée ; la lire ne recalcule rien (Q6 a, Q7 b, Q17 a).

### Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | la chance de victoire de chaque match (liste, détail) ; celle du match qu'il crée par code d'accès | rien de nouveau | rien de nouveau |
| `USER`, `MODERATOR` | idem, et celle du match qu'il crée | rien de nouveau | rien de nouveau |
| `ADMIN` | idem | supprimer un match ou lancer le recalcul : les chances suivent l'historique | rien de nouveau |

Personne ne saisit ni ne corrige une chance de victoire. La **force** d'un joueur n'est montrée à personne.

### Scénarios

1. En tant que joueur, connecté ou non, je veux voir sur chaque match de l'historique une chance de victoire fiable pour
   chaque équipe, afin de savoir si une victoire était attendue ou un exploit.
2. En tant que joueur qui vient d'enregistrer un match, je veux voir la chance qu'avait chaque équipe avant ce match,
   afin de situer le résultat tout de suite.
3. En tant que demandeur, je veux qu'un favori annoncé à 70 % gagne environ 7 fois sur 10, afin que la statistique soit
   crédible.
4. En tant qu'admin, quand je supprime un match ou relance le recalcul, je veux que les chances des matchs suivants
   restent cohérentes avec l'historique, comme l'ELO.

### Règles métier et cas limites

- **Seulement le passé** : la chance d'un match dépend de **tous** les matchs strictement antérieurs, y compris ceux
  où ses joueurs ne jouent pas (les forces s'estiment ensemble, Q18 a), et jamais des suivants. Ajouter un match
  (toujours au présent) ne change pas la chance des matchs déjà joués.
- **Même instant** : des matchs enregistrés au même instant ne se voient pas entre eux (Q10 a). Les 98 premiers matchs
  importés valent donc 50 % / 50 %.
- **Tout l'historique** passe à la nouvelle méthode : au déploiement, la chance de chaque match existant est calculée
  au démarrage, sans action d'admin (Q14 a). L'ancienne chance fondée sur l'ELO n'est conservée nulle part.
- **Chaque démarrage** recalcule toutes les chances (pas l'ELO) ; les écritures de match attendent la fin du calcul ;
  un échec est journalisé sans empêcher le démarrage (Q17 a). Un changement de paramètre (constante du code, donc une
  release et un redémarrage) s'applique ainsi à tout l'historique. Conséquence acceptée : si ce calcul échoue, les
  chances restent celles du calcul précédent, et au tout premier déploiement les matchs resteraient sans chance
  jusqu'au démarrage ou au recalcul suivant.
- **Suppression d'un match, recalcul de l'ELO** : les chances de **tous** les matchs postérieurs sont recalculées,
  même ceux sans joueur du match supprimé, comme l'ELO.
- **Même valeur partout** : la chance d'un match est la même quelle que soit la page, le filtre ou l'endpoint qui le
  renvoie.
- **Bornes** : la chance de chaque équipe est comprise entre 1 % et 99 % ; jamais « 0 % » ni « 100 % » (Q3 a). Les
  deux chances d'un match font toujours 100 %.
- **Écart de buts plafonné à 20** (Q13 a) : un score valide va de 10 à −10, son écart ne dépasse donc jamais 20 ; le
  plafond ne joue que sur une faute de frappe.
- **Symétrie** : échanger les équipes A et B échange leurs chances ; aucun avantage à l'équipe A (le vainqueur est
  souvent saisi en premier : biais de saisie ignoré).
- **Premier match d'un joueur, joueur sans historique** : sa force est celle d'un joueur moyen, avec une incertitude
  maximale qui rapproche la chance de 50 %. Un match entre joueurs tous nouveaux donne 50 % / 50 %.
- **Joueurs de moins de 10 matchs** : leur force compte dès le premier match, sans seuil (Q5 a, écart accepté). Le seuil
  de 10 matchs reste une règle d'affichage de l'ELO et ne s'applique plus à la chance.
- **Joueur absent longtemps** : ses anciens matchs pèsent de moins en moins (demi-vie de l'oubli : 120 jours avant
  l'affinage de la grille, Q9 a). Après une longue absence, sa force revient vers la moyenne et la chance de ses matchs
  vers 50 %. Conséquence acceptée de la méthode choisie.
- **1 contre 1 et 2 contre 2** : une seule force par joueur, commune aux deux formats ; en 2 contre 2, une équipe vaut
  la moyenne de ses deux joueurs. Un match 1 contre 2 n'existe pas (refusé à la création).
- **Saisons** : la chance ne repart pas de zéro à chaque saison, contrairement à aujourd'hui où elle pèse 70 % d'ELO
  saisonnier.
- **Matchs le même jour, à des heures différentes** : un match compte pleinement pour les suivants (l'oubli dépend du
  temps écoulé).
- **Différent du gain d'ELO** : le gain d'ELO garde son propre résultat attendu ; une équipe favorite à l'ELO peut être
  annoncée outsider.

### Hors périmètre

- Chance de victoire d'un match pas encore joué (endpoint dédié) : ticket à écrire à la fin de la feature.
- Estimation des buts (score du perdant).
- Suivi de la pertinence dans l'API (Q4 b).
- Calcul de l'ELO : gains, résultat attendu, classements, matrice théorique, statistiques, inchangés.
- Exposition de la force d'un joueur (aucun champ, aucun écran).
- Bonus propre à un duo (mesuré sans gain), avantage propre à l'équipe A.
- Validation du score à la saisie (dette connue, sa propre PR).
- Toute évolution du code de kicker-app.

### Glossaire

- **Chance de victoire** : définition changée (Q1 a), sans « de ses joueurs » (Q18 a), faite.
- **Force** (`strength`) : ajoutée (Q2 a), faite.
- **Score** : complétée (score négatif jusqu'à −10), faite.
- **Recalcul de l'ELO** : recalcule aussi la chance de victoire de tous les matchs (Q16 a), faite.
- Le glossaire de kicker-app, commun, garde les anciennes définitions de « Chance de victoire » et « Score » et n'a pas
  « Force » : report prévu au suivi de l'ADR 0009 (« Recalcul de l'ELO » est à reporter aussi).

## Faits trouvés

- Calcul actuel de la chance : ELO avant match pondéré 70 % saisonnier / 30 % global, ELO global non visible remplacé
  par la valeur de départ, moyenne par équipe (`KickerMatchServiceDefault.java:334-436`, pondération ligne 435,
  remplacement ligne 428). Recalculé à chaque lecture de la liste (`:227`) et du détail (`:294`).
- La réponse à la création relit le match avec ses chances de victoire (`docs/architecture/overview.md:66`).
- Champs `Double winChanceTeamA` / `winChanceTeamB` (`KickerMatchResponseDTO.java:30-31`), documentés dans
  `docs/architecture/api.md:71-72` ; règle actuelle dans `docs/architecture/elo-and-stats.md:82-83` et visibilité de
  l'ELO `:66-80` (à mettre à jour).
- kicker-app affiche `Math.round(winChance * 100)%`, en vert pour l'équipe gagnante
  (`kicker-app/src/modules/history/components/MatchCard.tsx:137-144`) ; type `number` non nullable
  (`kicker-app/src/types/Match.type.ts:14-15`) : une chance vide s'afficherait « 0 % ».
- La page d'aide de kicker-app ne parle pas de la chance de victoire, mais dit « Si le résultat est meilleur que prévu,
  l'ELO augmente » (`kicker-app/src/modules/statHelper/StatHelper.tsx:112`).
- Le gain d'ELO a son propre résultat attendu : ELO global seul pour le gain global, saisonnier seul pour le saisonnier
  (`GlobalKickerEloService.java:81-85`, `SeasonalKickerEloService.java:86-90`).
- Un match est en 1 contre 1 ou en 2 contre 2, rien d'autre (`KickerMatches.java:63-64`).
- La suppression d'un match n'a pas de limite d'âge côté API (`KickerMatchServiceDefault.java:130-144`) ; kicker-app
  la limite à 7 jours (`MatchCard.tsx:28`, `HistoryColumns.tsx:15`).
- Le recalcul de l'ELO trie les matchs par `created_at` seul, sans départage (`KickerMatchRepository.java:152-156`,
  appelé par `KickerEloRecalculationServiceDefault.java:45`).
- Glossaire à jour : « Score » (`docs/glossary.md:54-56`), « Recalcul de l'ELO » (`:85-89`), « Chance de victoire »
  (`:95-97`), « Force » (`:99-102`).
- Glossaire de kicker-app inchangé : « Score » sans score négatif (`kicker-app/docs/glossary.md:54-55`), « Chance de
  victoire … déduite de l'ELO » (`:88-89`), pas de « Force ».
- ADR 0009 (Proposé) reprend les décisions des tours 1 et 2, dont le calcul à chaque démarrage (`:45`) ; son suivi
  prévoit de reporter « Chance de victoire », « Force » et « Score » dans le glossaire de kicker-app (`docs/decisions/0009-chance-de-victoire-ecart-de-buts.md:53-54`).
- Mesures sur les 1 493 matchs de production, méthode écart de buts 120 j / 7 / 4 appliquée à tous les matchs
  (paramètres en partie choisis avec le recul ; script temporaire
  `C:\Users\L.GOUCHON\AppData\Local\Temp\claude\s\226794032497\scratchpad\metier_check.py`) :
  - chance du favori jusqu'à 99,86 % ; 5 matchs s'afficheraient « 100 % / 0 % » sans borne, le favori les a tous
    gagnés ; 33 matchs à 98 % ou plus, 33 victoires du favori ;
  - 43 matchs en 1 contre 1 (Brier 0,157 contre 0,213 aujourd'hui, petit échantillon), 1 450 en 2 contre 2 (0,175
    contre 0,206) ;
  - 185 matchs avec un joueur de moins de 10 matchs (0,171 contre 0,211) ; 27 avec un joueur à son premier match ;
  - 242 matchs importés partagent 3 instants (98, 100 et 44 matchs, saison 2025-T2) ;
  - 10 retours après plus de 120 jours d'absence, la plus longue absence fait 349 jours.

## Questions ouvertes

- aucune
