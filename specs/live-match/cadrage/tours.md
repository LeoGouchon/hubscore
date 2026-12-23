# Tours de questions : Match en direct

## Demande

> je vais vouloir mettre en place un système pour enregistrer un match en direct. Inspiré de
> https://apps.apple.com/us/app/kicktrack-foosball-scores/id1397163195
>
> L'objectif côté utilisateur : on pose le téléphone à côté du baby, on rentre les 4 joueurs qui participent au match.
> On note le défenseur et l'attaquant de chaque côté.
>
> Lorsqu'il y a un but, on clique sur le joueur qui a marqué. Il y aurait un bouton également pour intervertir
> l'attaquant du défenseur.
> Est-ce qu'on enregistre via une API en une seule fois ou bien via WS pour avoir un suivi continu ?
> Il faut prévoir d'enregistrer les résultats dans une nouvelle table (quel format de table).
>
> Pour le moment, on enregistre seulement, les stats nous serviront plus tard. L'objectif de la feature est de
> seulement pouvoir enregitrer le match en direct avec des résultats + précis

## Contexte trouvé par le PO

KickTrack, d'après sa seule page App Store (texte de présentation, comportement non vérifié) : parties en 1 contre 1 ou
2 contre 2, « Tap to count each goal and record who scored it », écran gardé allumé pendant la partie, « The match saves
itself a few seconds after the last goal ». La page ne dit rien des postes par joueur, de l'échange de postes, de
l'annulation d'un but, des buts contre son camp, d'un chronomètre ni du score de fin. Un avis d'utilisateur de 2019
réclame l'échange attaquant / défenseur en cours de partie.

## Personas

- **Métier** : besoin, scénarios, rôles, règles métier, hors périmètre, vocabulaire.
- **Tech** : existant réutilisable, données et contrats, conventions, décision structurante ; branches du profil
  **Contrat d'API** et **Données** (dont les deux questions de la demande : envoi unique ou WebSocket, format de table).
- **QA** : états et erreurs, cas limites, tests, critères d'acceptation et leurs preuves.
- **Sécurité** : droits refusés, données sensibles, exposition, entrées non fiables ; branche du profil **Sécurité**.

Pas d'UX : aucune interface dans ce dépôt (l'écran de saisie vit dans kicker-app).

## Tour 1

> **[Métier] - Q1 · Lien avec le match et l'ELO** [glossaire]
> Le glossaire définit un _Match_ comme toute partie gagnée à 10 buts, et chaque match enregistré change aussitôt l'ELO.
> Un match en direct terminé est-il un match comme les autres ?
>
> - **a. Oui, c'est un match normal, avec le détail des buts en plus** : il apparaît dans l'historique et compte pour
>   l'ELO, les classements et les succès. Personne ne ressaisit le score.
> - **b. Non, il est enregistré à part** : aucun effet sur l'ELO ni l'historique. Il faut aussi saisir le score dans le
>   formulaire actuel pour que la partie compte.
> - **c. Au choix à la fin de la partie** : « compte pour l'ELO » ou « amical ». Cela crée une notion de match amical,
>   qui n'existe pas aujourd'hui.
>
> 👉 **Reco : a**, c'est la même partie, seulement mieux renseignée ; une double saisie serait oubliée ou incohérente.

✅ a

> **[Tech, Métier] - Q2 · Envoi du match : en une fois ou en continu**
> Quand le téléphone envoie-t-il le match à l'API ? La précision enregistrée est la même dans tous les cas, car chaque
> but porte son heure. Seuls changent le suivi à distance (quelqu'un d'autre doit-il voir le score évoluer ?) et la
> reprise sur un autre appareil.
>
> - **a. Une seule fois, à la fin, par l'API REST** : une coupure réseau pendant le match est sans effet, et hubscore ne
>   connaît que des matchs terminés. En contrepartie, personne ne suit le match à distance, et kicker-app doit garder une
>   copie locale pour survivre à un rechargement de la page.
> - **b. Un appel REST par action** (but, échange, annulation) : le match peut être repris ailleurs et suivi en
>   interrogeant l'API. Il faut gérer côté serveur les matchs en cours, leur abandon et leurs droits, et côté téléphone
>   une file de renvoi.
> - **c. WebSocket** : suivi instantané sur d'autres écrans. Même gestion des matchs en cours que b, plus une
>   dépendance, une authentification propre, la reconnexion et un réglage du nginx de `vps-infra`. Demande un ADR.
>
> 👉 **Reco : a**, c'est le plus simple et le plus fiable pour « seulement enregistrer », et un suivi en continu pourra
> s'ajouter plus tard sans refaire les tables.

✅ a

> **[Métier] - Q3 · 1 contre 1**
> La demande parle de 4 joueurs, mais un match peut aussi se jouer en 1 contre 1. Le match en direct le permet-il ?
>
> - **a. 2 contre 2 et 1 contre 1** : en 1 contre 1, le joueur n'a pas de poste et le bouton d'échange n'existe pas.
> - **b. 2 contre 2 seulement** : chaque but a toujours un poste. Un 1 contre 1 passe par le formulaire actuel, sans
>   détail des buts.
>
> 👉 **Reco : b**, c'est ce que tu as décrit, et le 1 contre 1 pourra s'ajouter plus tard.

✅ a

> **[Sécurité, Métier] - Q4 · Qui peut enregistrer un match en direct**
> Aujourd'hui, un match s'enregistre par tout utilisateur connecté (même s'il ne joue pas), ou sans compte avec un code
> d'accès. Le match en direct suit-il les mêmes droits ?
>
> - **a. Mêmes droits : connecté (tout rôle) ou code d'accès** : le téléphone posé près du baby peut servir sans compte.
>   Un match saisi par code reste sans auteur. Il faudra ensuite trancher le cas du code qui expire pendant la partie.
> - **b. Connecté seulement** : aucune nouvelle écriture anonyme et un auteur connu quand le compte existe dans hubscore.
>   Les joueurs sans compte ne peuvent pas lancer de match en direct et gardent la saisie du score final par code.
> - **c. Connecté et joueur du match seulement** : le plus strict, mais un spectateur ne peut pas tenir le téléphone et
>   un compte non lié à un joueur est refusé.
>
> 👉 **Reco : a**, le match en direct produit le même résultat qu'une saisie classique, donc un droit différent serait
> surprenant sans mieux protéger l'ELO (cette reco suppose un envoi unique : avec un WebSocket, je recommanderais b).

✅ b

> **[Métier] - Q5 · Score négatif**
> Le glossaire autorise un score jusqu'à −10 (« règle de bar ») sans dire comment on perd un but, et le formulaire
> actuel ne propose que 0 à 10. Qu'est-ce qui retire un but à une équipe pendant une partie ?
>
> - **a. Une action qui coûte un but à l'équipe du joueur (gamelle, par exemple)** : il faut un second type d'appui,
>   « but retiré », attribué à un joueur. Donne-moi la règle exacte : quelle action, quelle équipe, combien de buts.
> - **b. Rien dans vos parties** : chaque appui ajoute un but et le score va de 0 à 10. Une partie jouée avec la règle de
>   bar passe par le formulaire actuel.
> - **c. Un simple bouton « −1 » par équipe** : le score reste juste, mais on ne sait pas qui ni pourquoi.
>
> 👉 **Reco : a si cette règle se joue chez vous, sinon b**, car sans elle le score saisi en direct serait faux.

✅ b

> **[Métier] - Q6 · But contre son camp**
> Un joueur met la balle dans son propre but. Que note-t-on ?
>
> - **a. Un but contre son camp, au nom du joueur fautif** : le but compte pour l'équipe adverse et ne sera jamais pris
>   pour un but marqué. Il faut une action de plus à l'écran.
> - **b. Un but de l'équipe adverse, sans buteur** : le score est juste, mais on ne sait pas qui est fautif.
> - **c. Rien de spécial** : on appuie sur un adversaire. C'est le plus simple, mais un joueur reçoit un but qu'il n'a pas
>   marqué, et les futures statistiques seront faussées.
>
> 👉 **Reco : a**, cette information ne se retrouve pas après coup.

✅ a

> **[Métier] - Q7 · Détail conservé**
> Au-delà du buteur, que garde-t-on de la partie pour les futures statistiques ? Ce qui n'est pas enregistré maintenant
> sera perdu.
>
> - **a. Pour chaque but : ordre, moment, buteur et poste des 4 joueurs ; plus chaque échange de postes avec son moment** :
>   on pourra calculer la durée, les séries, le temps passé à chaque poste et les buts encaissés par défenseur.
> - **b. Pour chaque but : ordre, moment, buteur et son poste seulement** : plus léger, mais on ne sait pas qui défendait
>   en face.
> - **c. Seulement un total de buts par joueur et par poste** : ni ordre, ni durée, ni séries.
>
> 👉 **Reco : a**, le téléphone connaît déjà tout cela, sans aucun appui de plus.

✅ a

> **[Métier] - Q8 · Erreur de saisie**
> On appuie sur le mauvais joueur, ou on oublie un échange de postes. Que peut-on corriger avant l'enregistrement ?
>
> - **a. Annuler la dernière action, autant de fois que nécessaire (but ou échange)** : on revient en arrière puis on
>   ressaisit. L'action annulée disparaît, sans trace.
> - **b. Modifier n'importe quel but de la partie** : on corrige un vieux but sans défaire les suivants, mais il faut un
>   écran de liste et recalculer la suite.
> - **c. Comme a, en gardant la trace des annulations** : cela n'apporte rien au résultat.
>
> 👉 **Reco : a**, une erreur se voit presque toujours tout de suite. Une fois le match enregistré, la règle actuelle
> resterait : seul un admin peut le supprimer.

✅ a

> **[Métier] - Q9 · Fin de partie et abandon**
> Quand le match est-il enregistré, et que devient une partie arrêtée avant qu'une équipe atteigne 10 ?
>
> - **a. Confirmation à 10 buts ; une partie abandonnée n'est pas enregistrée** : à 10, plus aucun but ne s'ajoute, on
>   peut encore annuler le dernier, puis on valide. L'historique ne contient que des matchs finis, comme aujourd'hui.
> - **b. Enregistrement automatique au 10e but ; une partie abandonnée n'est pas enregistrée** : un appui de moins, mais
>   une erreur sur le dernier but fausse le match et l'ELO, et seul un admin peut le supprimer.
> - **c. Confirmation à 10 buts ; les parties abandonnées sont gardées, sans compter pour l'ELO** : cela crée un nouvel
>   état de match, à exclure partout.
>
> 👉 **Reco : a**, elle évite qu'un appui de trop change l'ELO et garde la définition actuelle d'un match.

✅ a

> **[Tech] - Q10 · Format des nouvelles tables** [ADR]
> Sous quelle forme garder le détail du match ? Ce qui n'est pas enregistré maintenant sera perdu pour les statistiques
> futures. Dans tous les cas, `kicker_matches` ne change pas, ni l'ELO, les succès ou la vue matérialisée, et supprimer
> un match supprime son détail.
>
> - **a. Un journal d'événements, en deux tables** : une ligne par match (début, fin, attaquant de départ de chaque
>   équipe) et une ligne par action (numéro d'ordre, but ou échange de postes, équipe, buteur, poste du buteur, heure).
>   Buts par joueur, buts par poste et chronologie se lisent directement ; le temps joué à chaque poste se calcule entre
>   deux échanges. Un nouveau type d'action s'ajoute facilement.
> - **b. Une table des buts et une table des périodes de poste** (joueur, poste, début, fin) : le temps par poste se lit
>   directement. La chronologie demande de fusionner deux tables, et la base ne garantit pas que les périodes se suivent
>   sans trou.
> - **c. Un document JSON par match** : le plus rapide à écrire, mais sans contrôle des joueurs en base et avec des
>   statistiques plus lourdes à calculer.
>
> 👉 **Reco : a**, il garde tout ce qui s'est passé, dans l'ordre, et couvre toutes les statistiques citées.

✅ a

> **[Tech] - Q11 · Endpoint existant ou nouveau**
> Si le match est envoyé une seule fois à la fin, par où passe-t-il ? (Sans objet si l'envoi se fait en continu.)
>
> - **a. Un champ facultatif `live` sur les deux routes existantes** (`POST /kicker/matches` et
>   `POST /kicker/matches/public`) : rien ne change pour la saisie actuelle de kicker-app. La saisie par code d'accès
>   fonctionne sans nouvelle route publique et garde sa limite de débit. L'API vérifie que les événements redonnent le
>   score envoyé, sinon elle répond `400`. Si le direct doit être réservé aux personnes connectées, il faudra refuser ce
>   champ sur la route par code.
> - **b. De nouvelles routes dédiées** (`POST /kicker/matches/live`, plus une route publique si le code d'accès est
>   accepté) : contrat plus net, où l'API calcule elle-même le score. Avec le code d'accès, il faut ouvrir une route
>   publique de plus et étendre à la main la limite de débit dans `vps-infra`.
>
> 👉 **Reco : a**, un match en direct est un match ordinaire avec un détail en plus, et aucune nouvelle route publique
> n'est à protéger.

✅ a, mais uniquement sur `/kicker/matches` et pas sur la route publique

> **[QA] - Q12 · Buts et score final**
> La liste des événements du match doit-elle expliquer tout le score final ? Le glossaire autorise un score négatif
> jusqu'à −10 (règle de bar) : de simples buts ne suffisent pas à l'obtenir.
>
> - **a. Oui, strictement** : le score est calculé à partir des événements, et tout ce qui le fait bouger en est un (but,
>   et malus si la règle de bar est gardée en direct). Score et détail ne peuvent pas se contredire. En contrepartie, un
>   but oublié doit être corrigé avant la fin du match.
> - **b. Oui, mais un but peut être « sans buteur »** : même calcul, avec un but attribué à l'équipe seule quand personne
>   n'a vu qui a marqué. Les futures stats par joueur auront des trous, mais visibles.
> - **c. Non, écart toléré** : le score final est saisi à part et le détail peut être incomplet. Rien ne bloque la saisie,
>   mais les stats par buteur ne seront pas fiables.
>
> 👉 **Reco : a**, car le but de la feature est d'avoir des résultats précis, et un écart accepté maintenant ne se
> rattrape plus ensuite.

✅ b, « ça permet par exemple de commencer avec un bonus pour une équipe »

> **[QA] - Q13 · Double envoi du même match**
> Le réseau coupe au moment de l'envoi, ou on appuie deux fois : le même match arrive deux fois. Aujourd'hui, l'API crée
> deux matchs et l'ELO compte double. Que doit faire le match en direct ?
>
> - **a. Reconnaître le match** : le téléphone lui donne un identifiant unique au coup d'envoi. Le second envoi renvoie le
>   match déjà enregistré, sans doublon ni double ELO, et le téléphone peut réessayer sans risque. kicker-app doit fournir
>   cet identifiant.
> - **b. Refuser le second envoi (`409`)** : même identifiant et même protection, mais kicker-app doit comprendre que ce
>   refus veut dire « déjà enregistré ».
> - **c. Comme la saisie classique** : rien à prévoir, mais un doublon doit être supprimé par un admin, ce qui recalcule
>   tout l'ELO.
>
> 👉 **Reco : a**, car un match saisi pendant toute une partie doit pouvoir être renvoyé sans crainte après une coupure.

✅ a

> **[Sécurité] - Q14 · Qui voit le détail des buts**
> Tout `GET` sous `/api/v1/kicker/**` est public par défaut. Le détail (qui a marqué, quand, à quel poste) est une donnée
> nominative plus fine que le score. Qui peut le lire dès cette feature ?
>
> - **a. Personne pour l'instant** : le détail est enregistré, mais aucune route ne le renvoie. Le match et son score
>   restent publics comme aujourd'hui, et la visibilité se décide avec les stats.
> - **b. Public, comme les matchs** : le front peut afficher le déroulé tout de suite, mais n'importe qui sur Internet
>   peut lire les performances détaillées de chaque joueur.
> - **c. Réservé aux utilisateurs connectés** : affichage possible, avec une lecture à protéger explicitement (exception à
>   la règle des `GET` publics).
>
> 👉 **Reco : a**, la demande dit « on enregistre seulement » : ne rien exposer évite d'ouvrir une donnée sans besoin.

✅ a

> **[Sécurité] - Q15 · Date du match et heures des buts**
> Aujourd'hui, le serveur date le match à la réception, et l'ELO suit cet ordre. En direct, le téléphone connaît l'heure
> de chaque but, mais son horloge peut être fausse ou falsifiée. Que croit le serveur ?
>
> - **a. Date du match fixée par le serveur, buts situés par le temps écoulé depuis le début** : l'ordre de l'ELO reste
>   infalsifiable. Les temps écoulés viennent du téléphone, à titre indicatif ; le serveur vérifie qu'ils sont croissants
>   et plausibles. Un match envoyé en retard porte la date de l'envoi.
> - **b. Date et heures fournies par le téléphone, avec des bornes** (jamais dans le futur, pas plus de quelques heures
>   dans le passé) : date plus juste en cas d'envoi tardif, mais un match peut s'insérer avant d'autres déjà comptés, ce
>   qui oblige à recalculer l'ELO.
> - **c. Aucune heure, seulement l'ordre des buts** : rien à falsifier, mais aucune stat de rythme ou de durée ne sera
>   possible plus tard.
>
> 👉 **Reco : a**, elle garde de quoi faire des stats de rythme sans laisser un client réécrire l'ordre des matchs.

✅ a

## Tour 2

> **[Métier] - Q16 · Bonus de départ** [glossaire]
> Un but sans buteur est un but marqué pendant la partie, mais dont personne ne sait qui l'a mis. Tu cites aussi
> « commencer avec un bonus pour une équipe ». Exemple : l'équipe A démarre à 3-0 parce qu'elle est moins forte. Est-ce
> bien ce que tu veux dire, et comment le noter ? Dans tous les cas, l'ELO ne regarde aujourd'hui que le score final : un
> 10-8 obtenu avec 3 points d'avance compte comme un 10-8 normal.
>
> - **a. Un bonus de départ, distinct des buts** : on le choisit avant le coup d'envoi, et le score final vaut bonus +
>   buts. Les futures statistiques ne le confondront pas avec des buts, et on saura quels matchs ont été joués avec un
>   bonus. C'est une notion de plus à enregistrer et à afficher dans kicker-app. Il restera à fixer son maximum et son
>   effet éventuel sur l'ELO.
> - **b. Des buts sans buteur ajoutés au début** : rien de plus à prévoir et le score est juste. En revanche, rien ne
>   distinguera un bonus de vrais buts que personne n'a vus : nombre de buts, buts encaissés et séries seront faussés.
> - **c. Pas de bonus en direct** : un but sans buteur est toujours un vrai but. Une partie avec bonus passe par le
>   formulaire actuel, sans déroulé.
>
> 👉 **Reco : a si vous jouez vraiment avec un bonus, sinon c**, car un avantage donné avant la partie n'est pas un but,
> et la différence ne se retrouve pas après coup.

✅ « Ne l'ajoute pas au glossaire, c'est contrôlé de manière officieuse pour l'instant. » Compris par le PO comme b : aucune
notion de bonus dans l'API ni au glossaire ; un bonus se note, si besoin, par des buts sans buteur.

> **[Sécurité, Tech, QA] - Q17 · Identifiant déjà utilisé, mais envoi différent**
> Tu as décidé qu'un second envoi renvoie le match déjà enregistré (Q13). Reste le cas où cet envoi n'est pas identique.
> Exemple : la réponse du premier envoi se perd, on annule le dernier but, on le ressaisit avec un autre buteur, puis on
> renvoie. Autre exemple : la session expire et une autre personne se connecte sur le téléphone avant le renvoi. Que
> répond l'API ?
>
> - **a. Seul le contenu compte** : avec un contenu identique, l'API renvoie le match existant, quel que soit le compte
>   connecté, et l'auteur reste celui du premier envoi. Avec un contenu différent, elle refuse (`409`) et le match
>   enregistré ne change pas. kicker-app doit alors afficher « ce match est déjà enregistré avec un autre contenu ». Seul
>   un admin peut supprimer le match pour le corriger.
> - **b. Le contenu et le compte comptent** : comme a, mais un renvoi depuis un autre compte est aussi refusé (`409`).
>   C'est plus strict, mais cela bloque un renvoi légitime après un changement de compte. La règle ne peut pas non plus
>   s'appliquer aux matchs sans auteur (compte inconnu de hubscore).
> - **c. Toujours renvoyer le match existant** : rien à gérer dans kicker-app, mais une correction est ignorée en silence
>   et l'utilisateur la croit enregistrée.
> - **d. Remplacer le match par la nouvelle version** : la correction passe, mais un match enregistré devient modifiable
>   par un non-admin, et tout l'ELO est recalculé.
>
> 👉 **Reco : a**, car une correction n'est jamais perdue sans prévenir, et bloquer un autre compte ne protégerait rien :
> le match renvoyé est déjà public.

✅ a

> **[Sécurité] - Q18 · Limites d'un match en direct**
> Le serveur doit borner ce qu'il accepte, pour qu'un envoi abusif ou un téléphone déréglé ne remplisse pas la base. Mais
> une limite trop basse ferait refuser une vraie partie (`400`) au moment de l'enregistrer. Un match compte au plus 19
> buts, le reste étant des échanges de postes. Quelles limites fixer ?
>
> - **a. 100 événements et 24 heures** : cela laisse au moins 81 échanges de postes et couvre une partie interrompue puis
>   reprise dans la journée. Seul l'absurde est refusé. Une durée aberrante de quelques heures peut passer, et les futures
>   statistiques devront l'écarter.
> - **b. 100 événements et 2 heures** : les durées enregistrées sont plus fiables, mais une partie mise en pause trop
>   longtemps ne peut plus être enregistrée en direct. Il faut alors saisir le score final et perdre le détail.
> - **c. 100 événements, sans limite de durée** : aucune partie n'est refusée pour sa durée, mais une horloge déréglée peut
>   enregistrer un match de plusieurs années.
>
> 👉 **Reco : a**, car les temps sont seulement indicatifs (Q15) : mieux vaut garder une durée douteuse que perdre une
> vraie partie.

✅ b, avec 50 événements au plus au lieu de 100 (et 2 heures)

## Relecture du brief

- **Q13 et Q17 révisées** : « en fait revoit, on refuse le match si on l'a déjà validé ». Tout `live.id` déjà enregistré
  est refusé en `409`, contenu identique ou non. Les fichiers des personas gardent l'ancienne règle (`200` pour un renvoi
  identique) : c'est `1-brief.md` qui fait foi.
- **Bonus de départ** noté par des buts sans buteur, compté dans l'ELO : confirmé.
- **Travail côté kicker-app** (connexion avant le coup d'envoi, partie gardée sur le téléphone) : confirmé.
- **Contrat de `live`** : validé, et le brief avec lui.
