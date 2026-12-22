# ELO et statistiques

Comment un match fait évoluer l'ELO global et saisonnier, quand tout est recalculé, et d'où viennent les classements
et statistiques.

## Fichiers clés

- `kicker_match_service/service/impl/EloCalculatorDefault.java` : les formules.
- `kicker_match_service/service/impl/GlobalKickerEloService.java` (`@Qualifier("globalEloService")`) et
  `SeasonalKickerEloService.java` (`@Qualifier("seasonalEloService")`) : deux implémentations de `KickerEloService`.
- `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java` : façade, point d'entrée unique de
  toute écriture de match (création, suppression, recalcul) : appelle chaque `KickerEloService` dans l'ordre de leur
  `@Order` (global puis saisonnier), calcule la chance de victoire, évalue les succès ([achievements.md](achievements.md)),
  rafraîchit la vue.
- `kicker_match_service/service/impl/WinChanceCalculatorServiceDefault.java` : calcul de la chance de victoire et ses
  paramètres ; `KickerWinChanceServiceDefault.java` : borne et stockage dans `kicker_match_win_chances`.
- `kicker_match_service/scheduling/KickerWinChanceScheduler.java` : recalcul des chances au démarrage.
- `kicker_match_service/service/impl/KickerMatchServiceDefault.java` : création, suppression, lecture des matchs.
- `kicker_match_service/service/KickerEloVisibilityRules.java` : `MIN_RANKED_MATCHES = 10`,
  `ACTIVE_PLAYER_WINDOW_DAYS = 90`.
- `kicker_match_service/service/impl/KickerStatServiceDefault.java`, `EloMatrixServiceDefault.java` : statistiques.
- `kicker_match_service/service/impl/KickerMatchAccessCodeServiceDefault.java` : codes d'accès.

## Les formules

Pour un match entre l'équipe A et l'équipe B (1 contre 1 ou 2 contre 2) :

- **ELO d'équipe** : moyenne de l'ELO courant de ses joueurs (1500 pour un joueur sans historique).
- **Résultat attendu** : `1 / (1 + 10^((eloB - eloA) / 600))`.
- **Score réel** : pas 1 ou 0, mais un facteur entre 0,7 et 1 pour le vainqueur, selon l'écart relatif de score
  (`0.7 + 0.3 * (écart / score max)^0.1`) ; le perdant reçoit le complément.
- **Facteur K** : dépend de l'écart de buts, `round(15 * ln(écart + 1))`, écart borné entre 1 et 20.
- **Variation** : `round(K * (réel - attendu))`, la même pour chaque joueur d'une équipe.

`GET /api/v1/kicker/stats/matrix-score` expose ces variations pour des écarts d'ELO de -600 à +600 et des écarts de
buts de 1 à 10.

## ELO global et saisonnier

Chaque match produit deux séries de lignes, une par joueur :

- `kicker_elo` : depuis le premier match ;
- `kicker_elo_seasonal` : depuis le début de la **saison** du match (trimestre civil de `created_at`), chaque saison
  repartant de 1500.

L'ELO courant de chaque joueur est aussi copié dans `player_kicker_informations`.

## Créer, supprimer, recalculer

Toute écriture de match passe par la façade `KickerEloRecalculationService`, qui enchaîne les données dérivées.

- **Création** (connecté ou par code d'accès) : le service verrouille `kicker_matches` (`lockForEloRecalculation`)
  avant de dater le match, puis l'enregistre ; deux créations simultanées passent donc l'une après l'autre, dans
  l'ordre de leurs dates. Ensuite la façade (`handleMatchCreated`) calcule
  l'ELO global puis saisonnier de ce match, puis sa chance de victoire, dans la même transaction. Après le commit, elle évalue les succès des
  joueurs du match (dans une nouvelle transaction : un échec est journalisé et ne retire pas le match), puis rafraîchit
  la vue matérialisée.
- **Suppression** (admin) : le match est supprimé (ses lignes d'ELO et sa chance avec lui, `ON DELETE CASCADE`), puis le recalcul
  complet est relancé dans la même transaction : si le recalcul ou la réévaluation des succès échoue, le match n'est
  pas supprimé.
- **Recalcul complet** (admin, `POST /api/v1/kicker/matches/recalculate-elo`, au démarrage en profil `dev` et à chaque
  suppression) : la façade `KickerEloRecalculationService` verrouille `kicker_matches` jusqu'au commit
  (`lockForEloRecalculation`) : une création ou une suppression de match concurrente attend la fin du recalcul, les
  lectures continuent. Elle lit ensuite tous les matchs une fois, dans l'ordre chronologique, et les passe à chaque
  implémentation de `KickerEloService`. Chacune fait sa passe en mémoire (ELO courant de chaque
  joueur, par saison pour le saisonnier), efface sa table en une requête, réinsère ses lignes par lots JDBC et écrit
  les ELO courants par `PlayerService` (un joueur sans match revient à 1500). La façade recalcule ensuite la chance de
  victoire de tous les matchs, puis réévalue les succès de **tous** les joueurs. Le tout tient dans une seule transaction ; la vue matérialisée est rafraîchie après le commit.

L'ordre des matchs est celui de `created_at` (obligatoire depuis `V23`), puis de `id` pour les matchs enregistrés au même instant. Un match ne peut pas être inséré dans le passé.

## Chance de victoire

Chaque match porte la chance de victoire de chaque équipe avant le match, distincte du résultat attendu de l'ELO
([ADR 0009](../decisions/0009-chance-de-victoire-ecart-de-buts.md)).

- **Méthode** : chaque joueur a une **force**, l'écart de buts qu'il apporte à son équipe face à un joueur moyen
  (jamais exposée). Les forces sont estimées ensemble par une régression bayésienne (ridge) sur l'écart de buts des
  matchs passés, pondérés par un oubli exponentiel ; une équipe de deux vaut la moyenne de ses joueurs. La chance de
  l'équipe A est la probabilité que l'écart attendu soit en sa faveur, compte tenu de l'incertitude (loi normale).
- **Paramètres** (constantes de `WinChanceCalculatorServiceDefault`, réglés par
  `specs/win-chance-goal-difference/analysis/tune.py`) : demi-vie de l'oubli 90 jours, écart-type a priori de la force
  7 buts, bruit sur l'écart de buts 4 buts.
- **Données** : tous les matchs **strictement antérieurs** (`created_at` plus petit), même sans joueur commun ; des
  matchs du même instant ne se voient pas. Aucun seuil de 10 matchs, aucune remise à zéro par saison, aucun avantage à
  l'équipe A. Écart de buts plafonné à ±20 (protège d'une faute de frappe). Un joueur sans historique vaut un joueur
  moyen : un match entre joueurs tous nouveaux vaut 50 % / 50 %.
- **Stockage** : la chance de l'équipe A, bornée entre 0,01 et 0,99, est écrite dans `kicker_match_win_chances` ; celle
  de B vaut `1 - A`. La liste et le détail d'un match la lisent telle quelle (une requête par page), sans rien
  calculer ; un match sans ligne est renvoyé avec `winChanceTeamA` / `winChanceTeamB` à `null`. Elle est calculée à la création (dans la transaction de l'ELO), recalculée pour tous les matchs à
  la suppression et au recalcul, et à chaque démarrage (`KickerWinChanceScheduler`, hors profil `test`) :
  `recalculateWinChances` verrouille les écritures de match et réécrit toutes les chances sans l'ELO ; un échec est
  journalisé, l'application démarre et garde les valeurs précédentes.
- **Créations simultanées** : la création prend le verrou des écritures de match avant de dater le match ; le second
  match attend le commit du premier, a une date plus tardive et le voit dans son historique.

## Visibilité de l'ELO

Un ELO n'est montré qu'à partir de `MIN_RANKED_MATCHES` (10) matchs joués :

- dans la liste des matchs, l'ELO avant match d'un joueur n'apparaît que s'il avait déjà 10 matchs (global ou dans la
  saison) ; sinon le champ est vide ;
- les classements ne classent que les joueurs qui ont au moins 10 matchs ; les autres sont renvoyés avec `rank = 0` ;
- l'historique d'ELO d'un joueur (global ou d'une saison) est vide sous ce seuil.

Le seuil ne s'applique pas à la [chance de victoire](#chance-de-victoire) : tout joueur y compte dès son premier match.

**Classement général** (`GET /api/v1/kicker/stats/global`) : un joueur n'y est classé que s'il a 10 matchs **et** un
match dans les 90 derniers jours (`ACTIVE_PLAYER_WINDOW_DAYS`, borne incluse). Les autres gardent `rank = 0`, sans
trou dans la numérotation ; `currentElo` reste renvoyé dès 10 matchs, ce qui distingue un joueur inactif d'un joueur
sous le seuil. La même règle, évaluée à la coupure du lundi 00:00, donne `rankLastWeek` ; `eloLastWeek` est renvoyé
dès 10 matchs à la coupure, actif ou non. La borne est calculée en Java dans le fuseau de la JVM, comme `created_at`.
Les classements de saison ne sont pas concernés.

## Statistiques

| Endpoint (`/api/v1/kicker/stats`) | Contenu                                                                               |
| --------------------------------- | ------------------------------------------------------------------------------------- |
| `/global`                         | classement global : matchs, victoires, taux, ELO, rang, 5 derniers résultats, évolution depuis lundi |
| `/season/{year}/{quarter}`        | même chose pour une saison                                                            |
| `/season`                         | liste des saisons (matchs, joueurs), saison courante ajoutée même vide                |
| `/player/{id}`                        | fiche joueur : partenaires, adversaires, saisons, historique d'ELO                |
| `/duo`                            | statistiques par paire de partenaires                                                 |
| `/matrix-score`, `/matrix-score/results` | matrice théorique, et score du perdant selon l'écart d'ELO réel                |

## Codes d'accès

Un admin crée un code (fourni ou généré, 4 à 64 caractères alphanumériques, mis en majuscules), avec une date
d'expiration facultative. `POST /api/v1/kicker/matches/public` crée un match avec ce code : le code est verrouillé en
lecture, refusé s'il est inconnu (`401`), révoqué ou expiré (`401`), puis son compteur d'usages augmente et sa date de dernière utilisation prend la date du match
(rien ne change si la création du match échoue). Un code expiré
passe au statut `REVOKED` (raison `EXPIRED`) à sa prochaine lecture ; un admin peut le révoquer (raison `MANUAL`).
