# Tours de questions : chance de victoire par l'écart de buts

## Demande

> dans l'historique des parties, on renvoie actuellement un % de chance hypothétique de gagner. Maintenant que j'ai +
> de 1500 matchs, est-ce qu'on pourrait comparer les résultats reels des matchs avec les estimations pour voir si
> cette estimation est pertinente.

Puis, après l'analyse résumée ci-dessous :

> je veux d'abord juste mettre en place le calcul écart de but pour les matchs de l'historique. Mettre en place un
> endpoint particulier pour un match pas encore créé sera une évolution future (à mettre dans un ticket pour plus tard
> à la fin du développement de cette feature).

## Contexte établi avant le cadrage

Analyse faite en conversation le 2026-12-17, sur les 1 493 matchs de production lus par l'API publique
(`GET /api/v1/kicker/matches`). Le rejeu local de l'ELO redonne exactement les chances de victoire et les ELO de l'API.

- **Calcul actuel** : ELO avant match de chaque joueur, pondéré 70 % saisonnier et 30 % global quand l'ELO saisonnier
  est visible, ELO global non visible (moins de 10 matchs) remplacé par 1500, moyenne par équipe, puis
  `1 / (1 + 10^((eloB - eloA) / 600))`. Recalculé à chaque lecture de l'historique.
- **Mesure** (1 085 matchs des 5 dernières saisons, chaque match prédit avec les seuls matchs précédents) :

  | Méthode | Brier (0,25 = pile ou face) | Chance affichée du favori | Victoires réelles du favori |
  | --- | --- | --- | --- |
  | Actuel (70/30, 600) | 0,205 | 63,1 % | 69,5 % |
  | ELO 30/70, diviseur 440 | 0,195 | 70,7 % | 70,9 % |
  | Bradley-Terry avec oubli | 0,178 | 72,9 % | 73,4 % |
  | **Écart de buts** | **0,177** | 71,5 % | 73,2 % |

  L'écart de buts bat l'actuel et le réglage 30/70 sur chacune des 5 saisons (intervalle de confiance qui exclut 0),
  avec des paramètres choisis sur les seules saisons passées. L'ajout d'un bonus par duo n'améliore pas la prédiction.
- **Méthode écart de buts** : chaque joueur a un niveau exprimé en buts ; l'écart de buts attendu d'un match est le
  niveau moyen de l'équipe A moins celui de l'équipe B (un joueur seul compte entier, deux joueurs comptent pour moitié
  chacun). Les niveaux sont estimés par une régression bayésienne (ridge) sur l'écart de buts des matchs passés, avec
  un oubli exponentiel (demi-vie) ; la chance de victoire est la probabilité que l'écart soit positif, compte tenu de
  l'incertitude (loi normale). Pas de terme propre à l'équipe A : le vainqueur est souvent saisi en premier, c'est un
  biais de saisie à ignorer.
- **Paramètres retenus par le protocole** : demi-vie 120 jours (60 sur 2 saisons sur 5), écart-type a priori du niveau
  7 buts, bruit sur l'écart de buts 4 buts. Les deux derniers sont en limite de la grille testée : à affiner.
- **Coût mesuré (Python pur, sans bibliothèque)** : environ 3 ms par nouveau match, 2 s pour tout recalculer.
- **Scripts et données** (sans noms de joueurs, dossier temporaire) :
  `C:\Users\L.GOUCHON\AppData\Local\Temp\claude\s\226794032497\scratchpad` (`data/matches.json`, `replay.py`,
  `variants.py`, `methods.py` fonction `margin`, `goals.py`).
- **Évolutions futures évoquées, hors périmètre** : chance de victoire d'un match pas encore joué (endpoint dédié) ;
  estimation des buts du perdant (erreur moyenne 2 buts contre 2,1 pour une moyenne constante, sous-estimée de 0,5 à
  0,9 but).

## Personas

- **Métier** : besoin, scénarios, rôles, règles métier, hors périmètre, vocabulaire.
- **Tech** : existant réutilisable, données et contrats, conventions, décisions structurantes ; branches du profil
  **Contrat d'API** et **Données**.
- **QA** : états et erreurs, cas limites, tests, critères d'acceptation et leurs preuves.
- **Sécurité** : droits, données exposées, entrées non fiables ; branche du profil **Sécurité**.
- Pas d'UX : aucune interface de ce dépôt n'est touchée (kicker-app affiche déjà `winChanceTeamA` / `winChanceTeamB`).

## Tour 1

> **[Métier] - Q1 · Définition de « Chance de victoire »** [glossaire]
> Le glossaire (et celui de kicker-app, qui porte le même texte) définit la chance de victoire comme « déduite de l'ELO
> de ses joueurs ». Avec la nouvelle méthode, ce sera faux. Quelle définition retenir ?
>
> - **a. « La probabilité de victoire de chaque équipe avant le match, estimée d'après les écarts de buts des matchs
>   précédents de ses joueurs, les plus récents comptant davantage. Ce n'est pas le résultat attendu qui sert au calcul
>   de l'ELO. »** : dit d'où vient le chiffre et évite qu'on le confonde avec le gain d'ELO.
> - **b. La même phrase, sans la dernière** : plus courte, mais la différence avec l'ELO reste implicite.
>
> 👉 **Reco : a**, un joueur verra un favori annoncé à 75 % gagner peu d'ELO : la définition doit dire que ces deux
> « prévus » ne sont pas les mêmes.

✅ a

> **[Métier] - Q2 · Nommer le « niveau en buts » d'un joueur** [glossaire]
> La méthode donne à chaque joueur une valeur en buts : l'écart qu'il apporte à son équipe face à un joueur moyen. Elle
> n'est affichée nulle part, mais le brief, le code et le futur ticket en parleront. Le glossaire réserve « niveau »
> seul à un futur niveau de compte, et définit déjà l'ELO comme « la note de niveau d'un joueur ».
>
> - **a. « Force » (`strength`), ajoutée au glossaire** : « L'écart de buts qu'un joueur apporte à son équipe face à un
>   joueur moyen, estimé d'après ses matchs récents. Elle sert à la chance de victoire et n'est pas affichée. »
>   _À éviter_ : niveau, note, ELO.
> - **b. La garder interne, sans entrée au glossaire** : chacun risque de la nommer à sa façon.
> - **c. « Niveau en buts »** : deux « niveaux » pour un joueur, conflit avec le « niveau » réservé.
>
> 👉 **Reco : a**, la notion reviendra avec l'endpoint de prédiction.

✅ a

> **[Métier] - Q3 · Chances extrêmes**
> La nouvelle méthode monte jusqu'à 99,86 %. Arrondis par kicker-app, 5 matchs afficheraient « 100 % / 0 % » (le
> favori les a tous gagnés). Au-dessus de 98 % : 33 matchs, 33 victoires du favori.
>
> - **a. Borner la chance entre 1 % et 99 % dans l'API** : jamais de « 0 % » ni de « 100 % », rien à changer dans
>   kicker-app.
> - **b. Renvoyer la probabilité telle quelle** : un « 0 % » peut s'afficher.
> - **c. Telle quelle, et kicker-app affiche « > 99 % » / « < 1 % »** : évolution de kicker-app, hors de ce dépôt.
>
> 👉 **Reco : a**, une chance nulle n'existe pas au baby-foot, et rien n'est demandé au front.

✅ a

> **[Métier] - Q4 · Suivre la pertinence dans le temps**
> Le contrôle de pertinence a été fait une fois, hors ligne.
>
> - **a. L'ajouter au ticket de fin** : une mesure par saison (Brier, chance annoncée du favori contre ses victoires
>   réelles) à exposer plus tard ; rien de plus dans cette feature.
> - **b. Ne rien prévoir** et refaire l'analyse hors ligne au besoin.
>
> 👉 **Reco : a**, c'est le besoin qui a lancé la feature.

✅ b (pas de suivi prévu ; l'analyse se refait hors ligne au besoin, avec le script versionné de Q9)

> **[Sécurité, Métier] - Q5 · Joueurs à moins de 10 matchs dans la chance** [convention]
> Aujourd'hui, la chance remplace l'ELO d'un joueur à moins de 10 matchs par 1500. Ce masquage ne protège aucune
> donnée : l'ELO masqué se recalcule depuis l'API publique (1500 plus les `eloWinTeamA` / `eloWinTeamB` publiés), et
> le niveau en buts depuis les scores publics. C'est une règle d'affichage. 185 matchs de production comptent un
> joueur sous ce seuil.
>
> - **a. Niveau estimé, sans seuil** : variante mesurée (Brier 0,171 contre 0,211 sur ces 185 matchs) ; l'a priori
>   ramène déjà un nouveau joueur vers la moyenne. Écart au code et à la doc « Visibilité de l'ELO » : le seuil reste
>   une règle d'affichage de l'ELO, pas de la chance.
> - **b. Niveau neutre (0 but) pour ce joueur dans la chance publiée** : reproduit la règle du 1500, non mesuré,
>   moins bon.
> - **c. Pas de chance (`null`) pour un match avec un joueur à moins de 10 matchs** : les 9 premiers matchs de chaque
>   nouveau joueur n'ont plus de pourcentage.
>
> 👉 **Reco : a**, le masquage ne protège aucune donnée et c'est la seule variante mesurée.

✅ a. Niveau estimé, sans seuil (écart accepté : le seuil de 10 matchs reste une règle d'affichage de l'ELO, il ne
s'applique plus à la chance ; doc « Visibilité de l'ELO » à mettre à jour).

> **[Sécurité] - Q6 · Coût du calcul sur une route publique**
> L'historique se lit sans authentification, sans limite de débit ni cache. La chance d'un match dépend de tous les
> matchs qui le précèdent.
>
> - **a. Le calcul n'a lieu qu'après une écriture de match** (création, suppression, recalcul admin), puis il est
>   seulement lu. Tech choisit le support (valeur stockée ou cache rempli à l'écriture).
> - **b. Calcul à chaque lecture, accepté sous un plafond mesuré** (par exemple 100 ms pour tout l'historique en Java),
>   réévalué quand l'historique grandit.
>
> 👉 **Reco : a**, une route publique ne doit pas offrir à un anonyme un calcul coûteux à la demande.

✅ « on ne pourrait pas rendre le calcul persistent dans la DB sinon ? » : a, la chance est calculée à l'écriture et
stockée en base (support : Q7 b).

> **[Tech] - Q7 · Chance stockée ou calculée à la lecture**
> Mesuré en Java (code naïf, 31 joueurs) : environ 9 ms de calcul pour une page de 50 matchs, avec 1 500 comme avec
> 6 000 matchs d'historique, hors lecture de l'historique en base.
>
> - **a. Calcul à la lecture** : chaque lecture relit tout l'historique et le parcourt une fois. Ni migration, ni
>   données à remplir, ni changement de la façade. Limite signalée par un `shortcut:` ; stockage possible plus tard
>   sans toucher au contrat.
> - **b. Stockée dans une table dédiée** (une ligne par match) : migration, entité, insertion par lots ; calcul par un
>   service dédié appelé par la façade (pas un `KickerEloService`, ADR 0004) ; remplissage des 1 493 matchs ; recalcul
>   après chaque changement de paramètre.
> - **c. Colonne de `kicker_matches`** : comme b, plus le piège du contexte vidé par l'ELO saisonnier et la réécriture
>   de toute la table des matchs à chaque recalcul.
>
> 👉 **Reco : a**, le moins de code, sans données à remplir, pour quelques millisecondes par lecture.

✅ b, « ça va en adéquation avec la réponse 6 » : table dédiée, une ligne par match.

> **[Tech] - Q8 · Emplacement des paramètres**
>
> - **a. Constantes dans le code**, comme `KickerEloVisibilityRules` ou les constantes de l'ELO : mêmes valeurs en test
>   et en prod, changement par PR.
> - **b. `@ConfigurationProperties` validé** dans `config/application.yml` : modifiable sans release, mais chaque
>   environnement doit les définir, et la prod peut s'écarter des valeurs validées.
>
> 👉 **Reco : a**, ce sont des règles du modèle validées par la mesure, pas de la configuration d'environnement.

✅ a

> **[Tech, Métier] - Q9 · Script d'analyse et affinage des paramètres**
> Le script est dans un dossier temporaire ; deux paramètres (7 et 4) sont en limite de grille.
>
> - **a. Versionner et affiner** : scripts dans `specs/win-chance-goal-difference/analysis/` (précédent :
>   `specs/elo-recalculation/measurement-dataset.sql`), données hors du dépôt, retéléchargées par l'API publique sans
>   noms ; grille étendue avec le même protocole avant de figer les constantes. Python et numpy en outil de dev.
> - **b. Versionner sans affiner** : 120 j / 7 / 4 figés tels quels.
> - **c. Ne rien versionner** : un futur réglage repart de zéro.
>
> 👉 **Reco : a**, quelques minutes, et un changement après livraison recalculerait toutes les chances affichées.

✅ a

> **[Tech, Métier, QA] - Q10 · Matchs importés au même instant**
> 242 matchs importés partagent 3 instants (2025-05-01 00:00:00.000, .001 et .002 : 98, 100 et 44 matchs), toute la
> saison 2025-T2, hors des saisons évaluées. Ces matchs se voient-ils entre eux ?
>
> - **a. Seulement les matchs strictement antérieurs** : les 98 premiers valent 50 %, les 100 suivants voient ces 98,
>   les 44 derniers voient les 198. Déterministe, sans toucher à l'ELO, même règle que le futur calcul « à une date ».
> - **b. Un ordre arbitraire mais fixé** (date, puis identifiant) : plus progressif, sans sens métier ; appliqué aussi
>   à l'ELO, il changerait les ELO historiques.
>
> 👉 **Reco : a**, la seule règle qui ne dépend pas d'un ordre arbitraire.

✅ a

> **[Tech] - Q11 · ADR de la méthode** [ADR]
>
> - **a. ADR 0009 « Chance de victoire par l'écart de buts, distincte de l'ELO »** : mesure (Brier sur 1 085 matchs),
>   options écartées (actuel, ELO 30/70, Bradley-Terry), décision (dont stockage ou lecture), conséquences (l'ELO
>   classe, l'écart de buts prédit ; paramètres réajustés par le script).
> - **b. Pas d'ADR** : la mesure reste dans le brief, une phrase dans `docs/architecture/elo-and-stats.md`.
>
> 👉 **Reco : a**, la décision est surprenante sans son contexte.

✅ a

> **[QA] - Q12 · Prouver que la chance est juste et meilleure**
>
> - **a. Valeurs de référence figées + un rejeu unique** : test unitaire du calcul Java sur un petit scénario fictif
>   (1 contre 1, 2 contre 2, joueur nouveau, score négatif, même instant, longue pause), comparé au script Python à
>   1e-6 près ; pendant Vérifier, un rejeu des matchs de production (API publique) : écart Java/Python ≤ 1e-6 et Brier
>   ≤ 0,180 sur les 1 085 matchs (0,205 aujourd'hui), résultat dans `4-verification.md`.
> - **b. Données de production dans le dépôt et seuil de Brier en CI** : ~600 Ko de données versionnées, test lent.
> - **c. Propriétés seulement** (entre 0 et 1, symétrie, 50 % au premier match) : ne prouve ni la fidélité ni le gain.
>
> 👉 **Reco : a**, fidélité prouvée à chaque build sans donnée de production, gain reconfirmé une fois.

❓ « reformule je n'ai pas compris » : reposée reformulée ci-dessous (Q12 bis).

> **[QA] - Q13 · Écart de buts extrême**
> Le score n'est pas validé à la saisie (dette connue). En production, l'écart va de 1 à 16 (33 scores perdants
> négatifs, jusqu'à −6).
>
> - **a. Plafonner à 20 buts** (limite du facteur K de l'ELO) : aucun match actuel touché ; une faute de frappe
>   (10 à −1000) ne déplace plus que 4 matchs de plus de 5 points.
> - **b. Écart brut** : une faute de frappe affiche 0 % ou 100 % et déplace de plus de 5 points les 643 matchs
>   suivants, jusqu'à sa suppression.
> - **c. Valider le score à la saisie** : la dette « score non validé », dans sa propre PR.
>
> 👉 **Reco : a**, une ligne de protection sans effet sur les données réelles.

✅ a, avec une précision : « les scores négatifs sont tolérés jusqu'à 10 -10 (baby règle de bar) ». L'écart d'un
score valide va donc jusqu'à 20 : le plafond à 20 ne touche aucun score valide.

> **[QA] - Q14 · Chance absente après la mise en production**
> Si la chance est stockée, les matchs existants n'en ont aucune tant que rien ne la calcule ; kicker-app affiche alors
> « 0 % – 0 % ».
>
> - **a. Jamais de chance absente** : calcul de tous les matchs existants au premier démarrage, sans action d'admin
>   (rien à faire si le calcul est à la lecture).
> - **b. Absente jusqu'au recalcul** lancé par un admin après le déploiement.
> - **c. L'ancienne chance ELO en attendant** : deux calculs à garder et tester.
>
> 👉 **Reco : a**, aucun affichage faux et aucune action manuelle en production.

✅ a

> **[QA] - Q15 · Docker arrêté pour les preuves**
>
> - **a. Docker démarré pour Implémenter et Vérifier** : tests PostgreSQL locaux, conditions réelles, mesure du
>   recalcul ; la suppression réelle (jeton `ADMIN`) va dans ta checklist.
> - **b. Tests PostgreSQL laissés à la CI de la PR** : vérification locale incomplète.
>
> 👉 **Reco : a**, l'essentiel de la preuve ne tourne que sur PostgreSQL.

✅ a

> **[QA] - Q12 bis · Prouver que la nouvelle chance est juste** (Q12 reformulée)
> Deux choses à prouver : 1) le code Java calcule exactement ce que l'analyse Python a mesuré ; 2) sur les vrais
> matchs, la nouvelle chance fait mieux que l'ancienne. Comment le prouve-t-on ?
>
> - **a. Un petit test automatique + une mesure unique** : un test, joué à chaque build, fait tourner le calcul Java
>   sur une dizaine de matchs inventés et compare le résultat aux chances que donne le script Python sur ces mêmes
>   matchs (au millionième près). Une seule fois, pendant Vérifier, on rejoue les vrais matchs (lus par l'API publique)
>   et on mesure le Brier : il doit rester sous 0,180 (0,205 aujourd'hui). Aucune donnée de production dans le dépôt.
> - **b. Les vrais matchs dans le dépôt, mesure à chaque build** : on versionne l'historique de production (~600 Ko,
>   identifiants des joueurs, dates, scores) et un test vérifie le Brier à chaque build. Plus lent, données de prod
>   versionnées, seuil à revoir à chaque changement de paramètre.
> - **c. Seulement des vérifications de bon sens** (chance entre 0 et 1, les deux équipes font 100 %, 50 % pour deux
>   nouveaux joueurs) : le moins cher, mais rien ne prouve que le calcul est le bon ni qu'il est meilleur.
>
> 👉 **Reco : a**, le calcul est vérifié à chaque build sans donnée de production, et le gain est reconfirmé une fois.

✅ a

## Tour 2

Sécurité : `Aucune question.` Q12 bis reste posée (ci-dessus).

> **[Métier] - Q16 · Définition du « Recalcul de l'ELO »** [glossaire]
> Le glossaire définit le recalcul de l'ELO comme « l'opération qui efface puis recalcule l'ELO global et l'ELO
> saisonnier de tous les joueurs à partir de tous les matchs ». Selon Q6 et Q7, il recalculera aussi la chance de
> victoire de tous les matchs, et une suppression de match le déclenche toujours. Faut-il compléter la définition ?
>
> - **a. La compléter et garder le nom** : « L'opération qui efface puis recalcule l'ELO global et l'ELO saisonnier de
>   tous les joueurs, et la chance de victoire de tous les matchs, à partir de tous les matchs, dans l'ordre
>   chronologique. Un admin la lance, et la suppression d'un match la déclenche. » Le nom reste aligné sur l'endpoint
>   `recalculate-elo` et sur l'usage.
> - **b. La laisser telle quelle** : un lecteur du glossaire ne saura pas qu'une suppression de match change les
>   chances des matchs suivants.
>
> 👉 **Reco : a**, une phrase de plus suffit.

✅ a

> **[Tech, QA] - Q17 · Calcul des chances au démarrage**
> Q14 a tranché : tous les matchs existants reçoivent leur chance au démarrage, sans action d'admin. Reste à choisir
> quand ce calcul se lance. Il porte sur les seules chances (pas sur l'ELO) et bloque les écritures de match le temps
> du calcul, comme le recalcul. Un échec est journalisé sans empêcher le démarrage, comme le rattrapage des succès.
> Coût mesuré : environ 32 ms de calcul pour 1 500 matchs, plus la réécriture d'environ 1 500 lignes.
>
> - **a. À chaque démarrage, toutes les chances** : couvre le premier déploiement et tout changement de paramètre
>   (qui passe par une release, donc un redémarrage), comme l'annonce l'ADR 0009. La table est réécrite à chaque
>   redémarrage.
> - **b. Seulement si des matchs n'ont pas de chance** : seul le premier déploiement est couvert ; après un changement
>   de paramètre, il faut lancer le recalcul admin (ou vider la table par une migration dans la PR), sinon les
>   anciennes valeurs restent affichées sans que rien ne le signale.
> - **c. Enregistrer avec chaque chance la version des paramètres** : au démarrage, on ne recalcule que les chances
>   d'une ancienne version. Automatique, mais une colonne de plus, une comparaison et leurs tests.
>
> 👉 **Reco : a**, aucune action manuelle et aucune valeur périmée, pour un coût de l'ordre de la seconde au plus par
> démarrage. Relancer le recalcul complet, ELO compris, serait risqué : l'ordre des 242 matchs importés au même
> instant n'est pas garanti.

✅ a

> **[Tech] - Q18 · « De ses joueurs » dans la définition de la chance** [glossaire]
> La définition retenue dit « estimée d'après les écarts de buts des matchs précédents **de ses joueurs** ». En
> réalité, les forces sont estimées ensemble sur tous les matchs antérieurs : un match entre deux autres joueurs change
> la force estimée de leurs adversaires communs, et la suppression d'un match change la chance de tous les matchs
> suivants, même ceux où ses joueurs ne jouent pas.
>
> - **a. Retirer « de ses joueurs »** : « La probabilité de victoire de chaque équipe avant le match, estimée d'après
>   les écarts de buts des matchs précédents, les plus récents comptant davantage. Ce n'est pas le résultat attendu qui
>   sert au calcul de l'ELO. »
> - **b. Garder la phrase** : plus parlante, mais un admin qui supprime un match peut s'étonner de voir changer la
>   chance de matchs sans rapport.
>
> 👉 **Reco : a**, la définition reste courte et une suppression de match n'aura plus d'effet surprenant.

✅ a
