# Tours de questions : protection des API publiques

## Demande

je voudrais mettre en place des protections sur les API publiques. Je pense qu'à l'avenir on protégera toutes les routes afin d'être forcément connecté pour avoir accès aux APIs. En attendant, je voudrais essayer de mieux protéger mes APIs. qu'est ce que je pourrais mettre en place ?

## Personas

- **Métier** : besoin, scénarios, rôles, règles métier, hors périmètre, vocabulaire.
- **Tech** : existant réutilisable, données et contrats, conventions, décision structurante ; branches du profil
  « Contrat d'API » et « Données ».
- **QA** : états et erreurs, cas limites, tests, critères d'acceptation et preuves.
- **Sécurité** : droits refusés, données sensibles, exposition, secrets, entrées non fiables ; branche du profil
  « Sécurité ».

## Tour 1

> **[Métier] - Q1 · Menace prioritaire**
> Quel problème veux-tu réduire d'abord ? Aujourd'hui, n'importe qui sur internet peut lire le prénom et le nom de tous les joueurs, l'historique des matchs et les statistiques. Il peut aussi essayer des codes d'accès pour enregistrer un match, sans limite d'essais. Plusieurs réponses sont possibles, mais il faut un ordre de priorité.
>
> - **a. Données personnelles exposées** (noms et prénoms des collègues, leurs résultats) : on limite ou on masque ce qu'un anonyme voit.
> - **b. Saisie abusive de matchs** (code d'accès deviné ou partagé, faux matchs qui faussent l'ELO) : on durcit la saisie par code.
> - **c. Abus et coût serveur** (aspiration massive, rafales de requêtes sur le VPS) : on limite le débit, sans changer ce qui est visible.
> - **d. Pas d'incident ni de crainte précise, c'est de la prévention** : on prend des mesures légères et sans risque pour le front.
>
> 👉 **Reco : a puis b.** Un faux match fausse l'ELO, et une fuite des noms touche des personnes réelles : ce sont les deux risques avec un vrai impact. Sur une petite base, le coût serveur est secondaire.

✅ a puis b.

> **[Métier] - Q2 · Usages anonymes réels**
> kicker-app laisse un visiteur non connecté consulter l'accueil, le classement, l'historique, la fiche joueur, les duos et les mathématiques, et enregistrer un match avec un code. Qui utilise vraiment ces pages sans se connecter ?
>
> - **a. Des collègues qui consultent vite** (sur leur téléphone, près du baby-foot) sans vouloir se connecter : la lecture anonyme doit continuer de marcher.
> - **b. Un écran ou une tablette partagés** près du baby-foot (affichage du classement, saisie des matchs) : il faut garder un accès sans compte personnel, ou prévoir un compte dédié.
> - **c. Un tiers ou un script** (bot Slack, tableur, autre app) : son accès est à garder ou à encadrer explicitement.
> - **d. Personne en pratique, tout le monde a un compte** : on peut fermer plus vite sans rien casser.
>
> 👉 **Reco : réponds selon la réalité, plusieurs choix possibles.** C'est ce qui décide de ce qui ne doit pas casser : avec « d », la solution la plus simple serait d'avancer directement la fermeture.

✅ a. Sans doute c à l'avenir, mais les comptes de service seront pour plus tard.

> **[Métier] - Q3 · Ambition de l'étape intermédiaire**
> Jusqu'où va-t-on avant la fermeture totale prévue plus tard ?
>
> - **a. Protéger sans changer ce qu'un anonyme peut faire** (limiter le débit, limiter les essais de code, fermer ce que le front n'utilise pas sans connexion, comme la liste des joueurs sans compte qui sert seulement aux invitations) : kicker-app n'a rien à changer.
> - **b. Réserver une partie de la lecture aux connectés** (par exemple la fiche et les stats détaillées d'un joueur), en gardant public le classement et l'historique : il faut adapter kicker-app pour les pages concernées.
> - **c. Fermer toute la lecture dès maintenant**, en ne gardant public que la saisie par code : cela revient à la cible future, avec un gros changement côté front et pour les usages anonymes.
>
> 👉 **Reco : a.** C'est cohérent avec ton « en attendant », ça ne casse aucun usage, et la fermeture totale reste hors périmètre comme étape à part.

✅ a.

> **[Métier] - Q4 · Avenir de la saisie par code d'accès**
> Quand toutes les routes demanderont une connexion, est-ce que l'enregistrement d'un match avec un code d'accès, sans être connecté, existera encore ?
>
> - **a. Oui, c'est une exception durable** (joueurs sans compte, invités, écran partagé) : on la protège pour qu'elle reste ouverte à long terme.
> - **b. Non, elle disparaîtra avec la fermeture** : on se contente d'un minimum d'ici là, et on prévoit de la retirer.
>
> 👉 **Reco : a.** Le glossaire prévoit qu'un joueur peut exister sans compte. Sans cette exception, ses matchs ne pourraient plus être saisis que par quelqu'un d'autre.

✅ a. On pourra toujours enregistrer un match via un QR code lié au code d'accès.

> **[Tech, QA, Sécurité] - Q5 · Proxy devant l'API en production**
> L'API est servie en HTTPS sur `api.hubscore.leogouchon.com`, donc quelque chose termine le TLS avant le conteneur. Sa configuration n'est pas dans le dépôt. Aujourd'hui l'API ne lit aucun en-tête de proxy. Elle voit donc l'IP du proxy et non celle du client, et une limite par IP mettrait tout le monde dans un seul compteur. Qu'est-ce qui tourne devant le conteneur sur le VPS ?
>
> - **a. Nginx ou Caddy sur le VPS, qui pose `X-Forwarded-For`** : l'API fera confiance à ce seul proxy pour lire l'IP du client. HSTS devient actif en même temps.
> - **b. Cloudflare (ou un autre CDN) devant le VPS** : l'IP du client se lit dans `CF-Connecting-IP`. Un rate limiting côté Cloudflare devient aussi possible.
> - **c. Traefik ou un autre proxy Docker** : même principe que a, avec la config propre à ce proxy.
> - **d. Je ne sais pas, à vérifier sur le VPS** : la question bloque le choix de la clé de limitation jusqu'à ta vérification.
>
> 👉 **Reco : a**, si c'est bien le cas. C'est la configuration la plus courante et il suffit d'un réglage Spring (`server.forward-headers-strategy`), mais seul toi peux le confirmer.

✅ a. C'est un nginx ; sa configuration est dans le dépôt d'infra (cloné dans `C:/Users/lgouc/orca/vps-infra`, GitHub `LeoGouchon/vps-infra` : `nginx/nginx.conf`, `nginx/conf.d/api.conf`, `compose.yml`).

> **[Tech] - Q6 · Où limiter le débit** [ADR]
> La limitation peut se faire dans l'application, au proxy du VPS, ou aux deux endroits. L'API tourne en une seule instance, donc un compteur en mémoire suffit (pas de Redis ni de table).
>
> - **a. Dans l'application, avec Bucket4j (+ Caffeine pour les compteurs par IP)** : un filtre Spring avec des seuils dans un `record` `@ConfigurationProperties`. C'est versionné, testable en MockMvc, et ça suit le code quand on déménagera. Cela ajoute deux dépendances, donc un ADR.
> - **b. Dans l'application, avec un filtre maison** : pas de dépendance, mais il faut écrire et maintenir l'algorithme, le nettoyage des IP inactives et la gestion de la concurrence.
> - **c. Au proxy du VPS (`limit_req` de Nginx, rate limit Cloudflare…)** : rien à coder et l'abus est bloqué avant Java. En revanche, la config n'est pas dans le dépôt, elle n'est pas testée et elle est invisible en revue.
> - **d. Les deux : un plafond large au proxy, des règles fines dans l'application** : c'est la meilleure défense, mais il y a deux endroits à régler.
>
> 👉 **Reco : a**, parce que la règle reste dans le dépôt, testée et relue, et qu'une librairie éprouvée évite de réécrire un algorithme délicat. Un plafond au proxy (d) pourra s'ajouter plus tard.

✅ c. On a déjà nginx : la protection dessus en premier est bien pour commencer. La modification se fait dans le dépôt d'infra, sur une branche à lui.

> **[Tech, QA] - Q7 · Réponse quand la limite est atteinte** [convention]
> kicker-app ne gère aucun `429`. React Query relance par défaut 3 fois une requête en échec, ce qui aggrave la charge sur une IP déjà limitée. Un `429` produit par un filtre ne passe pas par `GlobalExceptionHandler`. Quel contrat ?
>
> - **a. `429` + en-tête `Retry-After` + corps `ApiErrorResponseDTO` (`{ "message": "Too many requests" }`) écrit par le filtre ; PR kicker-app séparée (pas de relance sur `429`, message à l'utilisateur)** : le format reste cohérent avec l'ADR 0006 et le front est prévenu.
> - **b. `429` + `Retry-After` sans corps** : c'est plus simple, mais on ajoute un écart au format commun, comme les `401` / `403` actuels (dette P3).
> - **c. `429` sans adapter le front** : rien à faire côté front, mais un utilisateur limité ne comprend pas pourquoi l'écran échoue, et les relances aggravent le blocage.
> - **d. (QA) Comme a, avec en plus les en-têtes `RateLimit-Limit` / `RateLimit-Remaining` sur chaque réponse** : le client voit son quota avant d'être bloqué, mais ces en-têtes ajoutent du contrat sur toutes les réponses publiques et quelque chose de plus à tester partout.
>
> 👉 **Reco : a**, parce que c'est la convention du format d'erreur, et que la relance automatique du front annulerait une partie de l'effet.

✅ a. `429` + `Retry-After` + corps `ApiErrorResponseDTO`, PR kicker-app séparée (via AskUserQuestion).

> **[Tech] - Q8 · Bornes d'entrée des routes publiques**
> La pagination est déjà plafonnée (`size` ≤ 50, et le front utilise justement 50 pour la liste des joueurs : on ne baisse pas). D'autres entrées ne sont pas bornées : `playerIds` et `filter.groups[].playerIds` de `GET /kicker/matches`, le `code` de `POST /kicker/matches/public` (seulement `@NotBlank`), et la taille des corps JSON (aucune limite configurée). Que borne-t-on ?
>
> - **a. Tout : `@Size` sur les listes (par exemple 20 joueurs et 10 groupes), `code` ≤ 64 caractères (comme à la création), corps des `POST` ≤ 16 Ko** : `400` au format habituel au-delà. C'est sans effet sur le front, qui reste bien en deçà.
> - **b. Seulement les listes et le `code`** : la taille des corps est laissée au proxy.
> - **c. Rien pour l'instant** : on compte sur le rate limiting seul.
>
> 👉 **Reco : a**, parce que c'est peu de code et que ça ferme les requêtes anormalement lourdes que le rate limiting ne voit pas (une seule requête énorme).

✅ a. Attention : vérifier avec le front que la recherche de joueur à la création d'un match ne posera pas de problème si on pagine la recherche (comme la liste des joueurs des classements).

> **[Tech, Sécurité] - Q9 · Réserver `GET /api/v1/players/unlinked`** [convention]
> Ce `GET` est public par la règle « tout `GET` sous `/players/**` est public ». Pourtant kicker-app ne l'appelle que depuis la page Invite, réservée à l'administration. Il renvoie aussi des entités JPA (dette P2).
>
> - **a. `@PreAuthorize` `ADMIN` ou `MODERATOR` (les mêmes rôles que la création d'invitation) + test `401` / `403`** : une route publique en moins, sans casser le front. C'est une exception explicite à la règle des `GET` publics, documentée dans `api.md`.
> - **b. Simplement authentifié** : c'est moins strict, et n'importe quel compte peut lister les joueurs sans compte.
> - **c. Laisser public** : aucun changement, et la liste reste visible par tous.
>
> 👉 **Reco : a**, parce qu'elle colle à l'usage réel et qu'elle prépare la fermeture générale que tu envisages.

✅ a. Réservé à `ADMIN` ou `MODERATOR`, exception documentée (via AskUserQuestion).

> **[Tech] - Q10 · Dette de la zone à inclure**
> Trois points de dette touchent directement le sujet : le secret de provisioning est comparé avec `String.equals` (P1, attaque par mesure du temps), le CORS est déclaré deux fois (la version MVC autorise tous les en-têtes et méthodes), et `POST /kicker/matches/public` distingue un code inconnu (« Invalid ») d'un code inactif (« not active »), ce qui révèle quels codes existent.
>
> - **a. Les trois dans cette feature** : ce sont de petits changements sur la même zone, testés ensemble, et ils sont retirés de `tech-debt.md`.
> - **b. Seulement le secret de provisioning (P1)** : les deux autres restent en dette.
> - **c. Aucun, PR `fix` séparées** : la feature reste centrée sur le rate limiting.
>
> 👉 **Reco : a**, parce que les trois relèvent de la même protection et ne coûtent que quelques lignes chacun. Le message unique sur le code d'accès ne change que le texte d'un `401` que kicker-app ne lit pas.

✅ a.

> **[Tech] - Q11 · Cache des statistiques publiques**
> `GET /kicker/stats/global`, `/season/...` et `/duo` sont publiques, sans cache et coûteuses (requêtes N+1, dette P2). Ce sont les routes les plus chères à appeler en boucle.
>
> - **a. Hors périmètre : le rate limiting suffit pour l'instant, et on note le cache comme piste dans `tech-debt.md`** : la feature reste ciblée.
> - **b. Cache en mémoire invalidé à chaque écriture de match** : l'abus coûte beaucoup moins cher, mais ça ajoute une mécanique d'invalidation (création, suppression, recalcul de l'ELO) et un ADR de plus.
>
> 👉 **Reco : a**, parce que c'est un sujet de performance à part entière, qui mérite son propre cadrage.

✅ a.

> **[QA] - Q12 · Prouver un dépassement en test**
> Comment les tests automatiques prouvent-ils le seuil et la réouverture ?
>
> - **a. Seuils configurables (petits dans le profil `test`) et horloge `Clock` contrôlée** : un test MockMvc montre que N requêtes passent, que la N+1-ième reçoit le `429` convenu et qu'une requête repasse une fois la fenêtre écoulée, sans attente réelle. Un test unitaire couvre le calcul du seuil et du `Retry-After`.
> - **b. Test unitaire de l'algorithme + un seul test MockMvc du `429`** : plus court, mais le passage de N à N+1 et la réouverture ne sont pas prouvés de bout en bout.
> - **c. Tests avec de vraies attentes (`sleep`)** : rien à rendre configurable, mais les tests sont lents et instables en CI.
>
> 👉 **Reco : a**, c'est la seule option qui prouve la frontière exacte et la réouverture de façon fiable et rapide.

✅ a. Question de l'utilisateur : si on ajoute le rate limiting dans nginx, on ne pourra pas le tester directement en local ?

> **[QA] - Q13 · Vérification en conditions réelles**
> Avec quels seuils prouve-t-on le refus sur l'API lancée par `make dev` ?
>
> - **a. Avec les seuils de production, par une boucle `curl`** : on vérifie que la N+1-ième requête reçoit le `429` avec son `Retry-After` et son corps, puis qu'une requête repasse après le délai. On prouve ainsi les vraies valeurs, ce qui demande des seuils par défaut connus dans le code ou la config d'exemple.
> - **b. Avec des seuils abaissés dans le `config/application.yml` local** : la boucle est rapide, mais on ne prouve pas les valeurs de production.
> - **c. Seulement les tests automatiques** : la configuration réelle (filtre bien branché, proxy) n'est pas vérifiée.
>
> 👉 **Reco : a**, une boucle de quelques centaines de `curl` coûte peu et c'est la seule option qui prouve la configuration livrée.

✅ (question de l'utilisateur) Quand fait-on la vérification en conditions réelles ?

> **[QA] - Q14 · Non-régression kicker-app**
> Comment prouve-t-on qu'un usage normal n'est jamais refusé ?
>
> - **a. Mesure puis checklist** : tu relèves dans l'onglet réseau du navigateur le nombre d'appels de la page la plus lourde (classement, profil joueur, stats). Ce nombre sert à dimensionner les seuils. Ensuite, checklist : kicker-app pointé sur l'API locale, naviguer vite et recharger cette page plusieurs fois, aucun `429`.
> - **b. Checklist seule, sans mesure** : plus rapide, mais les seuils sont choisis à l'aveugle et le risque de bloquer de vrais utilisateurs reste.
> - **c. Vérification après déploiement en production** : c'est l'usage réel, mais un mauvais seuil touche directement les utilisateurs.
>
> 👉 **Reco : a**, sans la mesure on ne peut ni fixer ni justifier un seuil qui ne casse pas kicker-app.

✅ a. URL de production : `babyfoot.leogouchon.com`.

> **[Sécurité] - Q15 · Périmètre de la feature**
> Quel lot de protections veux-tu dans cette feature ? Voici les menaces par ordre d'intérêt :
> 1. Le code d'accès de la saisie publique peut être deviné par force brute : rien ne limite le nombre d'essais, et un code peut ne faire que 4 caractères.
> 2. La route de provisioning permet de relier un compte à n'importe quel joueur. Elle n'est protégée que par un secret, qui a une valeur par défaut faible.
> 3. Un script qui appelle en boucle les statistiques publiques (calculées à chaque appel, sans pagination) peut saturer la base. Le pool n'a que 5 connexions.
> 4. Une erreur inattendue renvoie son message brut à un anonyme, parfois avec du SQL.
> 5. Les noms des joueurs et l'historique daté de leurs matchs sont publics.
>
> - **a. Durcir les points 1, 2 et 4, plus une limitation de débit globale sur les routes publiques (3)** : c'est ce qui protège le plus pour un coût modéré. Les données publiques et le contrat avec kicker-app ne changent pas, sauf les nouveaux `429`.
> - **b. Points 1, 2 et 4 seulement** : c'est le plus rapide. Le scraping et la saturation par les lectures restent possibles.
> - **c. a, plus une réduction des données publiques (5)** : c'est la protection la plus complète, mais elle change des contrats lus par kicker-app et demande une coordination avec le front.
> - **d. Tout passer en authentifié dès maintenant** : c'est la cible finale. Les pages publiques de kicker-app (classement, matchs) cessent de marcher sans connexion, et la saisie publique par code ne fonctionne plus.
>
> 👉 **Reco : a**, car les vrais risques sont l'écriture (fausser l'ELO, prendre le contrôle d'un joueur) et la disponibilité, pas la lecture de données que l'app affiche déjà.

✅ a.

> **[Sécurité] - Q16 · Durcissement du code d'accès**
> Aujourd'hui, les essais sont illimités, un code peut ne faire que 4 caractères (1,7 million de combinaisons, ou un mot choisi par l'admin), et la réponse dit si un code inconnu est inactif ou inexistant.
>
> - **a. Limiter les essais échoués par IP (par exemple 10 par quart d'heure, puis `429`), donner un message unique pour « invalide » et « inactif », et tracer les échecs dans les logs (sans le code saisi)** : bloque la force brute. Le seul changement visible par le front est le `429`.
> - **b. a, plus une longueur minimale portée à 6 pour les nouveaux codes** : 2,2 milliards de combinaisons. Un admin qui demande un code de 4 ou 5 caractères reçoit un `400` : à vérifier dans l'écran d'admin de kicker-app. Les codes existants restent valides.
> - **c. a, plus un plafond de matchs par code et par heure** : limite les dégâts d'un code divulgué. Il faut fixer une valeur, qui risque de gêner un vrai tournoi.
>
> 👉 **Reco : b**, car limiter les essais et allonger le code se complètent, pour un coût faible.

✅ b.

> **[Sécurité] - Q17 · Durcissement de la route de provisioning**
> La route est publique et protégée seulement par un secret. Celui qui le connaît peut relier un compte à n'importe quel joueur.
>
> - **a. Comparaison à temps constant, refus de démarrer si le secret est absent, trop court (moins de 32 caractères) ou égal à la valeur par défaut, et corps validé (`@Valid`)** : tout se règle dans le dépôt, sans rien changer pour l'identity server.
> - **b. a, plus une limitation de débit sur cette route** : une protection en plus contre la force brute du secret, utile seulement si le secret est faible.
> - **c. a, plus un blocage de `/api/internal/**` au reverse proxy (accessible seulement depuis le réseau Docker ou l'IP de l'identity server)** : la meilleure protection, mais elle se règle sur le VPS, hors du dépôt, et seulement si l'identity server est sur la même machine.
>
> 👉 **Reco : a**, et c en plus si l'identity server tourne sur le même VPS : un secret long et sans valeur par défaut rend la force brute inutile.

✅ a.

> **[Sécurité] - Q18 · Noms des joueurs exposés publiquement** [convention]
> Prénom, nom et historique daté des matchs sont lisibles par n'importe qui. La convention actuelle veut que tout `GET` sous `/api/v1/kicker/**` et `/api/v1/players/**` soit public.
>
> - **a. Ne rien changer pour l'instant, et régler la question lors du passage de tout en authentifié** : respecte la convention et le contrat avec kicker-app.
> - **b. Pour un appel anonyme, ne renvoyer que l'initiale du nom** : réduit l'exposition, mais change les réponses et oblige le front à gérer deux formes de nom.
> - **c. Mettre en authentifié les lectures par joueur (fiche, succès, matchs filtrés par joueur)** : protège le profilage d'une personne, mais casse les pages publiques de joueur.
>
> 👉 **Reco : a**, car le gain est faible pour une app interne déjà affichée publiquement, et la cible « tout authentifié » règle la question proprement.

✅ a. Ne rien changer pour l'instant (via AskUserQuestion).

## Tour 2

Faits remontés par les personas après lecture de `vps-infra` :

- nginx est le seul service qui publie des ports (80 et 443). L'API ne publie pas le 8080, et les bases n'écoutent
  que sur `127.0.0.1`.
- nginx pose `X-Real-IP`, `X-Forwarded-For` et `X-Forwarded-Proto`, sans CDN devant. Il ne fait aucune limitation de
  débit, ne pose aucun en-tête de sécurité ni HSTS, et laisse `client_max_body_size` à sa valeur par défaut (1 Mo).
- `/api/internal/**` est joignable depuis Internet. L'identity server tourne sur le même VPS et partage un réseau
  Docker avec l'API.
- Le formulaire de match charge la page 0 de 50 joueurs et filtre côté navigateur. Les bornes de Q8 ne le touchent
  pas.
- vps-infra n'a pas de CI : le déploiement est manuel. La conf charge les certificats du VPS et ne démarre pas telle
  quelle en local.

> **[Métier] - Q19 · Limites et adresse IP partagée du bureau**
> La limite de débit au proxy et la limite d'essais de code échoués se comptent par adresse IP. Si les collègues utilisent l'app depuis le réseau du bureau, ils partagent sans doute la même adresse IP publique. Ils consomment alors ensemble la même limite, et une personne qui se trompe plusieurs fois de code pourrait bloquer la saisie pour tout le bureau. D'où se connectent-ils surtout ?
>
> - **a. Surtout depuis le réseau du bureau (Wi-Fi d'entreprise)** : on règle les limites pour un bureau entier derrière une seule IP. Le débit est généreux, assez pour des dizaines de personnes, et le blocage après échecs reste court (par exemple 15 minutes).
> - **b. Surtout en données mobiles ou depuis des réseaux variés** : on peut garder les limites individuelles proposées par Sécurité (10 échecs par quart d'heure, par exemple).
> - **c. Je ne sais pas** : on règle comme pour « a », qui est sans risque pour l'usage, et on resserre plus tard d'après les logs.
>
> 👉 **Reco : a (ou c)**, parce qu'une limite trop serrée bloquerait le scénario anonyme qui ne doit pas casser, alors qu'une limite large freine quand même un script.

✅ b. Surtout en données mobiles ou depuis des réseaux variés.

> **[Métier] - Q20 · Ce que veut dire « protéger les données personnelles » dans cette feature**
> Tu as mis les données personnelles en priorité 1 (Q1), mais aussi choisi de garder les noms publics (Q18 a). Dans cette feature, la protection des données personnelles se limiterait donc à : freiner l'aspiration massive (limite de débit), réserver la liste des joueurs sans compte, et ne plus renvoyer de message d'erreur brut. Ce critère de réussite te convient-il ?
>
> - **a. Oui** : les noms et l'historique restent lisibles un par un. On empêche seulement l'extraction en masse et les fuites annexes. La vraie protection viendra avec la fermeture de toutes les routes.
> - **b. Non, il faut aller plus loin dès maintenant** : on rouvre Q18, avec par exemple l'initiale du nom pour un anonyme. Il faudrait alors changer les contrats lus par kicker-app.
>
> 👉 **Reco : a**, c'est cohérent avec Q3 et Q18, à condition de le noter explicitement dans le brief pour ne pas laisser croire que les noms sont protégés.

✅ a.

> **[Métier, Tech] - Q21 · Formulaire de match au-delà de 50 joueurs**
> Le formulaire de match, connecté ou par code, ne charge que la page 0 de 50 joueurs, puis cherche côté navigateur. Les bornes de Q8 ne touchent pas `size` : cette feature ne change rien. Mais au-delà de 50 joueurs kicker, les suivants n'apparaissent déjà pas. Que fait-on ?
>
> - **a. Hors périmètre, noté en dette** : à reprendre seulement si on approche des 50 joueurs. Cette feature ne l'aggrave pas.
> - **b. Le corriger maintenant** : recherche côté serveur (`GET /players?search=`) et recherche avec délai de frappe dans le front. Il faut un nouveau contrat, une PR front, et chaque frappe devient une requête soumise à la limite de débit.
>
> 👉 **Reco : a**, ce défaut n'a pas de lien avec la protection des API. Métier ajoute : b si la production compte déjà près de 50 joueurs kicker.

✅ a.

> **[Métier] - Q22 · QR code de saisie**
> Tu évoques un QR code lié au code d'accès (Q4). Il n'existe pas aujourd'hui. Fait-il partie de cette feature ?
>
> - **a. Hors périmètre, à traiter dans une feature à part** : les protections de cette feature (limite d'essais, 6 caractères minimum) le préparent déjà. Un QR code affiché près du baby-foot rendrait le code quasi public, et c'est surtout la limite de débit qui le protégerait.
> - **b. Dans cette feature** : il faudrait cadrer le contenu du QR code (URL avec le code ?), sa génération par l'admin et l'écran de kicker-app. Le périmètre s'élargit nettement.
>
> 👉 **Reco : a**, pour garder une feature centrée sur la protection.

✅ a.

> **[Sécurité, Tech] - Q23 · Limite de la saisie par code d'accès** [ADR]
> nginx ne voit que des `401`, pas la raison de l'échec : il ne peut limiter que **toutes** les saisies par IP, pas les seuls échecs (Q16 b). Avec des codes d'au moins 6 caractères, il y a 2,2 milliards de combinaisons.
>
> - **a. (Sécurité) Limite nginx propre à `POST /api/v1/kicker/matches/public`, plus stricte que la limite globale (par exemple 10 par minute et par IP)** : rien à coder dans l'application. Une force brute prendrait des siècles. Une vraie partie dure plusieurs minutes, donc la limite ne gêne pas, même si tout le bureau partage une IP.
> - **b. (Tech) Dans l'application : un compteur en mémoire des seuls échecs par IP, écrit à la main (fenêtre fixe, `Clock` injecté, nettoyage des entrées expirées), réglages dans un `record` `@ConfigurationProperties`, exception nommée traduite en `429` + `Retry-After` calculé** : seuls les échecs comptent, aucune dépendance, testable en MockMvc (Q12 a). Il faut la vraie IP (Q26).
> - **c. a et b ensemble** : limite stricte au proxy, plus un blocage plus long après des échecs répétés. Il faut du code, un état en mémoire et des tests.
> - **d. Dans l'application avec Bucket4j + Caffeine** : algorithme éprouvé, mais deux dépendances pour un seul compteur.
>
> 👉 **Reco Sécurité : a**, car avec des codes de 6 caractères, une limite stricte au proxy suffit. **Reco Tech : b**, car compter les seuls échecs est ce que Q16 b demande, et une salle qui enchaîne des matchs derrière la même IP ne doit pas être bloquée. Tech propose un ADR (règle répartie entre vps-infra et l'application).

✅ a. « Étant donné que le rate limiting se fait sur nginx au vu des réponses précédentes, j'aurais laissé toute la gestion du rate limit sur nginx uniquement pour l'instant. Ça sera toujours mieux que ce qu'il y a actuellement (rien du tout). »

> **[Sécurité] - Q24 · Bloquer `/api/internal/` depuis l'extérieur**
> Aujourd'hui, nginx relaie `/api/internal/identity-users` sur Internet. L'identity server tourne sur le même VPS et partage un réseau Docker avec l'API : il peut l'appeler directement sur `http://hubscore-backend:8080`. La vraie valeur de `IDENTITY_PROVISIONING_URL` est sur le VPS, et l'exemple pointe vers une URL publique.
>
> - **a. nginx répond `404` sur `/api/internal/` pour hubscore, et `IDENTITY_PROVISIONING_URL` pointe vers `http://hubscore-backend:8080/api/internal/identity-users`** : la route n'est plus attaquable depuis Internet, même si le secret fuite. Le changement se fait dans vps-infra, et les deux modifications doivent partir ensemble, sinon le provisioning casse.
> - **b. On garde la route exposée, avec seulement le durcissement du secret (Q17 : a)** : rien ne change sur le VPS. La protection repose entièrement sur le secret.
>
> 👉 **Reco : a**, car cette route permet de relier un compte à n'importe quel joueur : elle n'a aucune raison d'être joignable depuis Internet.

✅ a. Attention : une autre application tourne aussi et utilise l'identity server.

> **[Sécurité] - Q25 · En-têtes de sécurité et HSTS**
> L'application pose déjà les en-têtes de Spring Security (`X-Content-Type-Options`, `X-Frame-Options`, `Cache-Control`). HSTS manque : nginx ne le pose pas, et l'application ne l'envoie pas, puisqu'elle reçoit du HTTP depuis le proxy. nginx affiche aussi sa version.
>
> - **a. Dans le bloc hubscore de nginx : `Strict-Transport-Security` (1 an, sans `preload`) et `server_tokens off`** : le changement est dans vps-infra, au même endroit que la limitation, et l'API squash comme l'identity server ne sont pas touchés.
> - **b. Mêmes en-têtes posés dans le bloc `http`, pour les trois API** : plus homogène, mais on modifie squash et l'identity server dans une feature hubscore.
> - **c. Ne rien faire** : HSTS reste absent.
>
> 👉 **Reco : a**, car HSTS ne se pose bien qu'au point qui termine le HTTPS, et en se limitant à hubscore on reste dans le périmètre de la feature.

✅ a. L'utilisateur demande une explication de HSTS (faite par un agent à part).

> **[Sécurité, Tech] - Q26 · Vraie IP du client dans l'application**
> Derrière nginx, l'application ne voit que l'IP du proxy et se croit servie en HTTP. Il faut la vraie IP pour les logs des échecs (Q16) et pour un éventuel compteur dans l'application (Q23).
>
> - **a. `server.forward-headers-strategy: native`** : une ligne de configuration. Tomcat lit `X-Forwarded-For` et `X-Forwarded-Proto` et ne leur fait confiance que si la requête vient d'un réseau privé (le réseau Docker). C'est sûr en production, puisque seul nginx atteint le conteneur. En local (`make dev`), un en-tête forgé serait cru, ce qui reste sans enjeu.
> - **b. `framework` (`ForwardedHeaderFilter`)** : même effet au niveau de Spring, mais sans liste de proxys de confiance par défaut, donc n'importe quel client peut se faire passer pour une autre IP.
> - **c. Ne rien changer** : les logs d'échec ne montrent que l'IP du proxy, et il faut recouper avec le log d'accès de nginx.
>
> 👉 **Reco : a**, une seule ligne de configuration, avec une confiance limitée au réseau Docker.

✅ a.

> **[QA, Tech] - Q27 · Banc de test nginx local** (suite de Q12)
> Comment prouver la conf nginx hors production, alors que `api.conf` dépend des certificats et des hôtes Docker du VPS, et que `make dev` n'a pas de nginx ?
>
> - **a. Dans vps-infra, mettre les règles hubscore (limites, `413`, `429` JSON) dans un fichier inclus par `api.conf`, et ajouter un petit compose local (nginx en HTTP, qui inclut ce même fichier, devant l'API de `make dev`) avec un script de vérification (`nginx -t` + boucle `curl`)** : on prouve en local exactement les règles livrées, avant le déploiement manuel.
> - **b. Une conf de test locale à part, copiée à la main (ou un nginx ajouté au compose de hubscore)** : plus rapide, mais elle s'écarte de la production au premier changement, et la preuve ne vaut plus rien.
> - **c. Pas de banc local : `nginx -t` sur le VPS et checklist en production seulement** : rien à construire, mais la première vraie preuve a lieu en production, sur les utilisateurs.
>
> 👉 **Reco : a**, c'est la seule option où le test local prouve la conf réellement déployée.

✅ a.

> **[Tech, QA] - Q28 · Réponse `429` émise par nginx et CORS** [convention]
> nginx ne calcule pas de `Retry-After` : la valeur sera fixe. Ses réponses d'erreur n'ont pas d'en-tête CORS (le CORS est géré par Spring). Or kicker-app est sur une autre origine : le navigateur cache donc le `429` au front, qui ne voit qu'une erreur réseau et ne peut appliquer Q7 ni lire `Retry-After`.
>
> - **a. Une `location` nommée renvoie le JSON `{ "message": "Too many requests" }` avec un `Retry-After` fixe égal à la fenêtre, plus `Access-Control-Allow-Origin` pour les seules origines autorisées (prod : `https://babyfoot.leogouchon.com`) et `Access-Control-Expose-Headers: Retry-After`** : le contrat de Q7 est tenu et le front peut lire le `429`. La liste des origines est écrite à deux endroits (Spring et nginx), à noter en dette.
> - **b. Comme a, mais sans en-tête CORS** : rien à dupliquer, mais le front ne voit qu'une erreur réseau. Ni message dédié ni arrêt des relances sur `429`.
> - **c. Le `429` par défaut de nginx (page HTML, sans `Retry-After`)** : rien à écrire, mais le contrat de Q7 n'est pas respecté.
> - **d. Déplacer tout le CORS de Spring vers nginx** : une seule source, mais c'est un changement de contrat plus large, hors du but de la feature.
>
> 👉 **Reco : a**, c'est le plus petit changement qui rend le `429` réellement utilisable par le front.

> **[QA] - Q29 · Code valide pendant un blocage**
> Une IP a fait 10 essais échoués et elle est bloquée. Elle envoie maintenant un code **valide** : que se passe-t-il ?
>
> - **a. `429` jusqu'à la fin du quart d'heure, et un succès ne remet pas le compteur à zéro** : aucune réponse ne révèle qu'un code est bon pendant le blocage. En contrepartie, un vrai joueur qui partage l'IP de l'attaquant (même wifi) attend la fin de la fenêtre.
> - **b. Le code valide passe toujours** : aucune gêne pour un vrai joueur, mais l'attaquant continue de tester des codes, puisqu'un `201` lui confirme qu'il a trouvé le bon. Le blocage ne sert plus à rien.
> - **c. Comme a, mais un succès avant le blocage remet le compteur à zéro** : on pardonne les fautes de frappe d'un vrai joueur, mais un attaquant qui connaît un code valide peut remettre son compteur à zéro autant qu'il veut.
>
> 👉 **Reco : a**, c'est la seule option où le blocage protège vraiment contre la force brute.

✅ a (sans objet si aucun compteur dans l'application, cf. Q23 a).

> **[QA] - Q30 · Dépassement volontaire en production**
> La checklist post-déploiement doit-elle provoquer un vrai `429` sur `api.hubscore.leogouchon.com` ?
>
> - **a. Oui, depuis ta machine** : une boucle `curl` sur un `GET` public jusqu'au `429`, en vérifiant l'en-tête et le corps, puis connexion et navigation dans kicker-app une fois le délai écoulé. Cela prouve la conf réellement chargée sur le VPS, mais ton IP (et celle du bureau si tu y es) est bloquée pendant la durée de `Retry-After`.
> - **b. Non, seulement de la non-régression** (navigation dans kicker-app, connexion, aucun `429`) : sans risque, mais on ne vérifie pas que la limite est active en production.
>
> 👉 **Reco : a**, ce test coûte une minute de blocage sur ta seule IP et c'est l'unique preuve que la conf déployée fonctionne.

✅ a.

> **[Tech] - Q31 · Clé de la limite globale nginx**
> Limite-t-on toutes les requêtes ou seulement les requêtes sans jeton ?
>
> - **a. Toutes les requêtes par IP, avec un seuil large** : simple et impossible à contourner. Un utilisateur connecté au bureau partage le compteur de l'IP, d'où le seuil large.
> - **b. Seulement les requêtes sans en-tête `Authorization`** : les connectés ne sont jamais limités. En revanche, un faux jeton suffit à contourner la limite, même si l'API répond alors `401`.
>
> 👉 **Reco : a**, plus simple, sans contournement, et le seuil large protège l'usage normal.

✅ a.

> **[Tech] - Q32 · Corps trop gros**
> Q8 a demandait un plafond de 16 Ko avec un `400`. Le plus simple est `client_max_body_size` dans nginx, mais nginx répond alors `413` et non `400`.
>
> - **a. `client_max_body_size 16k` sur le bloc hubscore de nginx, `413` avec le même corps JSON et les mêmes en-têtes CORS que le `429`** : rien à coder. Tous les corps actuels de l'API sont de petits JSON, très en deçà.
> - **b. Un filtre dans l'application qui répond `400` au-delà de 16 Ko** : c'est le statut annoncé en Q8, mais il faut écrire et tester un filtre.
>
> 👉 **Reco : a**, `413` est le statut prévu pour ce cas, et il n'y a pas de code à maintenir.

✅ Q28 : a (via AskUserQuestion), avec une question de l'utilisateur : « comment peut-on faire pour éviter d'avoir les origines autorisées en double ? »

✅ a.

> **[PO] - Q28 bis · Éviter la liste des origines en double**
> Faits : en production, Spring lit ses origines dans `CORS_ALLOWED_ORIGINS` (`vps-infra/env/hubscore-service/hubscore.env`). kicker-app n'envoie aucun cookie ni `credentials` : ses appels passent le jeton dans l'en-tête `Authorization`.
>
> - **a. `Access-Control-Allow-Origin: *` sur les seules réponses d'erreur de nginx (`429`, `413`)** : aucune liste dans nginx. C'est sans risque, car ces réponses sont statiques (un message fixe) et ne portent aucune donnée. Le navigateur accepte `*` tant que l'appel n'est pas « avec credentials ». Si kicker-app passait un jour aux cookies, il faudrait revenir à une liste.
> - **b. Une seule variable lue par les deux** : un fichier d'environnement partagé (`CORS_ALLOWED_ORIGINS`) donné au conteneur Spring et au conteneur nginx, que l'image nginx transforme au démarrage (gabarit `envsubst` et petit script d'entrée) en `map $http_origin`. Il n'y a qu'une seule source, mais un script à écrire et tester dans vps-infra.
> - **c. Garder la liste en double, côte à côte dans vps-infra** : les deux listes sont dans le même dépôt, et un commentaire renvoie de l'une à l'autre. C'est simple, mais il faut penser à les changer ensemble.
>
> 👉 **Reco : a**, il n'y a aucune liste à maintenir, et la réponse ne contient rien qui mérite d'être restreint à une origine.

✅ a.

## Tour 3

Métier : aucune question. Sécurité a vérifié Q24 : l'autre application est squash. Elle a son propre bloc nginx et sa
propre entrée dans l'identity server. Le blocage de `/api/internal/` côté hubscore ne la touche donc pas, à deux
conditions : vérifier sur le VPS la configuration réelle de l'identity server, et déployer d'abord la nouvelle URL de
provisioning, puis le blocage nginx.

> **[Sécurité] - Q33 · Routes internes de l'identity server et de squash**
> Avec Q24, on ne ferme `/api/internal/` que pour hubscore. Mais nginx relaie aussi tout le trafic vers l'identity server et vers squash. Leurs routes internes restent donc probablement joignables depuis Internet : le provisioning de squash, et `/api/internal/invitations` côté identity server, que hubscore appelle aujourd'hui par l'URL publique de l'identity server (valeur par défaut de `identity.internal-url`).
>
> - **a. Hors périmètre, noté dans la dette de vps-infra pour une prochaine passe** : cette feature ne touche que hubscore, comme pour HSTS (Q25 : a). Leur protection repose sur leur secret en attendant.
> - **b. Fermer aussi `/api/internal/` dans les blocs squash et identity server, et faire passer `IDENTITY_INTERNAL_URL` de hubscore et de squash par le réseau Docker (`http://identity-backend:8080`)** : plus de route interne exposée nulle part, mais il faut toucher deux autres applications et vérifier leurs invitations et leur provisioning.
>
> 👉 **Reco : a**, on garde la feature centrée sur hubscore. La même recette pourra ensuite s'appliquer aux deux autres, une fois qu'elle aura fait ses preuves sur hubscore.

✅ a.

> **[Tech] - Q34 · Adresse de provisioning de squash**
> Dans l'identity server, `identity.oauth-clients` est une liste : chaque client a sa propre `provisioning-url` et son propre secret. L'exemple de vps-infra ne déclare qu'un client, alimenté par la variable `IDENTITY_PROVISIONING_URL`. Squash a aussi un secret de provisioning, c'est donc sans doute un second client. Le vrai `application.yml` de l'identity server est sur le VPS, hors du dépôt. Si les deux clients lisent la même variable, la changer pour hubscore (Q24 a) casse le provisioning de squash. Comment est-il configuré sur le VPS ?
>
> - **a. Chaque client a sa propre adresse (valeur en dur ou variable distincte)** : on ne change que celle de hubscore, en `http://hubscore-backend:8080/api/internal/identity-users`, et squash ne bouge pas.
> - **b. Les deux clients partagent `IDENTITY_PROVISIONING_URL`** : il faut d'abord la séparer en deux variables (par exemple `IDENTITY_HUBSCORE_PROVISIONING_URL` et `IDENTITY_SQUASH_PROVISIONING_URL`) dans vps-infra, puis ne changer que celle de hubscore.
> - **c. Je ne sais pas** : on ajoute une étape à la checklist de mise en production : lire ce fichier sur le VPS avant de toucher à la variable, puis appliquer a ou b.
>
> 👉 **Reco : c si tu n'as pas le fichier sous la main**. La vérification prend une minute sur le VPS et évite de casser l'inscription sur squash.

✅ c. Vérification sur le VPS en tête de la checklist de mise en production.

> **[QA] - Q35 · Mesure de la page la plus lourde**
> Le seuil global est par IP sur toutes les requêtes (Q31 a). Il doit laisser passer l'usage normal de kicker-app, et le brief ne doit laisser aucune valeur « à confirmer ». Quand mesure-t-on le nombre d'appels de la page la plus lourde (Q14 a) ?
>
> - **a. Maintenant, avant de valider le brief** : sur babyfoot.leogouchon.com, onglet Réseau du navigateur (filtre `api.hubscore`, cache désactivé), tu notes le nombre de requêtes au chargement de la page la plus lourde (classement, profil joueur ou stats), connecté et déconnecté. Le seuil et la rafale sont fixés dans le brief à partir de ce nombre, avec une marge (par exemple 5 rechargements de suite).
> - **b. Valeur large provisoire dans le plan (par exemple 10 requêtes/s avec une rafale de 50), validée en phase 4 par la checklist locale** : tu n'as rien à faire maintenant, mais le seuil n'est justifié qu'après coup et peut devoir être corrigé pendant la vérification.
>
> 👉 **Reco : a**, deux minutes dans le navigateur suffisent, et la valeur livrée aura une justification.

✅ a. « Tu peux le faire toi-même via le navigateur d'Orca. » Aucun outil de navigateur n'est disponible dans la session : le PO compte les appels par page dans le code de kicker-app, et l'utilisateur confirme dans le navigateur.

> **[QA] - Q36 · Preuve du provisioning après déploiement**
> Après Q24 a, l'identity server appelle l'API par le réseau Docker, et nginx répond `404` sur `/api/internal/`. Si `IDENTITY_PROVISIONING_URL` est mal réglé, les nouveaux comptes ne sont plus reliés à hubscore, et rien ne le signale. Le code de l'identity server n'est pas dans ce dépôt, et rien ne le lance dans `make dev`. Comment prouve-t-on que le provisioning marche ?
>
> - **a. En production, juste après le déploiement : une invitation de test vers une adresse à toi, puis inscription.** On vérifie la ligne dans `users` (`docker compose exec hubscore-postgres psql`), et `curl https://api.hubscore.leogouchon.com/api/internal/identity-users` → `404`. Ensuite, on supprime le compte de test. C'est la seule preuve directe, et elle demande un compte de test temporaire en production.
> - **b. Sur le VPS, un `curl` vers `http://hubscore-backend:8080/api/internal/identity-users` lancé depuis le conteneur de l'identity server** (`docker compose exec identity-backend …`), sans le secret : la réponse attendue est `401`. On prouve que la route est joignable par le réseau Docker sans rien écrire en base, mais pas que la valeur de `IDENTITY_PROVISIONING_URL` est la bonne. Il faut aussi que l'image contienne `curl` ou `wget`.
> - **c. Attendre la prochaine vraie inscription** : rien à faire, mais une panne passerait inaperçue jusque-là et toucherait un vrai utilisateur.
>
> 👉 **Reco : a** (complété par b si l'image le permet), car seule une vraie inscription prouve la chaîne complète.

✅ a, « si tu peux le faire toi-même ». L'agent ne crée pas de compte et ne saisit aucun identifiant en production : la preuve va dans la checklist de l'utilisateur.

> **[QA] - Q37 · Pré-requêtes CORS et limite globale**
> Spring ne fixe pas de `Access-Control-Max-Age` : les navigateurs ne gardent une pré-requête que 5 secondes. Chaque appel de kicker-app avec jeton est donc presque toujours précédé d'un `OPTIONS`. Un utilisateur connecté consomme ainsi deux fois plus de quota. De plus, une pré-requête refusée en `429` apparaît au front comme une erreur réseau, et non comme le `429` lisible voulu en Q28.
>
> - **a. Ne pas compter les `OPTIONS` dans la limite globale** (clé vide dans nginx pour cette méthode) : les connectés ne sont pas pénalisés, et le front voit toujours le vrai `429` sur l'appel lui-même. Une pré-requête ne touche pas la base : Spring y répond par le filtre CORS, à bas coût.
> - **b. a, plus `setMaxAge(3600)` dans la configuration CORS de Spring** : beaucoup moins de pré-requêtes pour les connectés et des pages plus rapides. C'est un changement applicatif d'une ligne, avec son test MockMvc (en-tête `Access-Control-Max-Age`).
> - **c. Les compter, et dimensionner le seuil en conséquence** : la conf nginx est plus simple, mais le seuil doit doubler pour les connectés, et un dépassement donne une erreur réseau illisible côté front.
>
> 👉 **Reco : b**, car ce sont deux petits changements qui gardent le `429` lisible et réduisent le trafic inutile.

✅ b.

> **[PO] - Q38 · Durée HSTS au démarrage** (suite de l'explication de HSTS)
> Q25 a prévoit HSTS à 1 an d'emblée. Si le HTTPS de l'API casse (renouvellement Let's Encrypt raté), les navigateurs qui ont reçu l'en-tête refusent l'accès sans contournement jusqu'à la fin de `max-age`.
>
> - **a. Montée progressive** : `max-age=300` au déploiement, puis 1 jour, puis 1 an une fois le renouvellement automatique des certificats vérifié. Les deux dernières étapes vont dans la checklist d'après déploiement.
> - **b. 1 an directement** : une seule étape, mais une erreur de certificat bloque les navigateurs pendant un an.
>
> 👉 **Reco : a**, c'est la pratique recommandée, pour deux petites modifications de plus.

✅ a.

### Mesure de Q35 (analyse statique de kicker-app, à confirmer dans le navigateur)

- Page la plus lourde : l'accueil, **3 requêtes à froid déconnecté, 4 connecté** (`/kicker/stats/season/{a}/{t}`,
  `/kicker/stats/global`, `/kicker/matches?size=3`, `/me`), toutes en parallèle. Aucune page ne dépasse 4 requêtes,
  aucune ne lance de requête par élément, et il n'y a aucun polling.
- Connecté, chaque appel porte `Authorization` : on compte jusqu'à 2 fois plus de requêtes avec les `OPTIONS`
  (traité par Q37 b).
- React Query garde ses défauts : `retry: 3`, avec relance au retour sur l'onglet et `staleTime: 0` (sauf les matchs,
  60 s, et la matrice, 1 h). La navigation et le retour sur l'onglet relancent donc les requêtes. Un `429` est retenté
  3 fois, d'où la PR kicker-app prévue en Q7.
- Ordre de grandeur proposé : `rate=10r/s`, `burst=30`, `nodelay`, par IP.

## Tour 4

Métier, Tech et Sécurité : aucune question.

> **[QA] - Q39 · Valeur de `Retry-After` par zone**
> Le `Retry-After` de nginx est une valeur fixe, puisqu'un seau percé n'a pas de « fenêtre ». Le critère de la phase 4 (« une requête repasse après `Retry-After` ») et la future PR kicker-app (arrêt des relances, message d'attente) dépendent de cette valeur. Laquelle pour chaque zone ?
>
> - **a. Le temps de libération d'une place dans chaque zone** : `1` seconde pour la limite globale (`10r/s`), `6` secondes pour la limite stricte (10 par minute). Une requête qui attend ce délai repasse, ce qui se prouve directement avec le banc (on attend `Retry-After`, puis une requête → `2xx`).
> - **b. Une valeur unique et prudente, `60` secondes, pour les deux zones** : un seul nombre à documenter, et le front patiente plus longtemps que nécessaire. Le critère se prouve aussi, mais chaque vérification coûte une minute d'attente.
> - **c. Pas de `Retry-After`** : rien à fixer, mais c'est un écart à Q7 a et Q28 a, et le front ne sait plus combien de temps attendre.
>
> 👉 **Reco : a**, c'est le délai juste pour chaque zone, et le critère « repasse après `Retry-After` » est rapide à prouver.

✅ a.
