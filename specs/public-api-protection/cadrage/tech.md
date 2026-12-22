# Persona Tech : protection des API publiques

## Ce que je retiens

**Besoin (angle tech)** : réduire ce qu'un client anonyme peut faire subir à l'API tant que des routes restent
publiques (tour 1 : force brute du code d'accès d'abord, puis saturation). On ne ferme pas les `GET` publics que
kicker-app appelle sans connexion ; la fermeture générale viendra plus tard (comptes de service plus tard aussi).

**Décisions (tours 1 et 2, angle tech)** :

- **Toute la limitation de débit est au reverse proxy nginx du VPS** (Q6 c, Q23 a), dans le dépôt `vps-infra`, sur
  une branche de ce dépôt pendant la phase Implémenter. **Aucun compteur dans l'application**. Seuils :
    - **limite globale**, sur toutes les requêtes de `api.hubscore.leogouchon.com` par IP (Q31 a), sauf les
      pré-requêtes `OPTIONS` (Q37 b) : `rate=10r/s`, `burst=30`, `nodelay` (Q35 a : 4 requêtes au plus par page,
      jusqu'à 8 avec les `OPTIONS` hors cache, 3 relances React Query) ; `Retry-After: 1` (Q39 a) ;
    - **saisie par code** `POST /api/v1/kicker/matches/public`, par IP, en plus de la limite globale (Q23 a) :
      `rate=10r/m`, `burst=10`, `nodelay` ; `Retry-After: 6`, une place se libérant toutes les 6 s (Q39 a).
- **Réponses d'erreur de nginx** (Q28 a, Q28 bis a, Q32 a) : `429` et `413` (corps > 16 Ko, `client_max_body_size`)
  renvoient `{ "message": "..." }` au format `ApiErrorResponseDTO`, un `Retry-After` fixe (sur le `429`) et
  `Access-Control-Allow-Origin: *` sur ces seules réponses, sans liste d'origines dans nginx.
- **`/api/internal/`** : nginx répond `404` pour hubscore ; l'identity server appelle l'API par le réseau Docker
  (`http://hubscore-backend:8080`) (Q24 a). Les deux changements partent ensemble.
- **HSTS** posé (Q25 a), avec une montée progressive de `max-age` : 300 s, puis 1 jour, puis 1 an (les deux
  dernières étapes dans la checklist post-déploiement) (Q38 a) ; **IP du client** lue par Spring avec `server.forward-headers-strategy: native` (Q26 a), pour
  les logs des échecs du code d'accès et HSTS.
- **Bornes d'entrée** (Q8 a) : listes du filtre des matchs bornées (`@Size`), `code` ≤ 64 caractères ; `size` reste
  plafonné à 50.
- **`GET /api/v1/players/unlinked`** réservé à `ADMIN` ou `MODERATOR` (Q9 a) : exception assumée à la règle des `GET`
  publics, documentée dans `api.md`, test `401` / `403`.
- **Code d'accès** (Q16 b sans le compteur, Q23 a) : message unique pour un code inconnu ou inactif, échecs tracés
  dans les logs (IP, sans le code), longueur minimale 6 pour les nouveaux codes (les codes existants restent valides).
- **Provisioning** (Q17 a) : comparaison en temps constant, refus de démarrer sur un secret absent, de moins de 32
  caractères ou égal à la valeur par défaut, corps validé.
- **Dette** (Q10 a) : CORS déclaré une seule fois (Spring Security), avec `maxAge` de 3600 s pour que le navigateur
  garde en cache les pré-requêtes `OPTIONS` (Q37 b, test MockMvc de l'en-tête `Access-Control-Max-Age`).
- **Hors périmètre, en dette** : cache des statistiques (Q11 a), formulaire de match limité à 50 joueurs (Q21 a),
  routes internes de l'identity server et de squash exposées par nginx (Q33 a, dette `vps-infra`).
- **Tests** : banc nginx local dans `vps-infra` (règles hubscore dans un fichier inclus, compose HTTP local devant
  `make dev`, boucle `curl`) (Q27 a) ; dépassement volontaire en production après déploiement (Q30 a).

**Contrat d'API** :

- `429 Too Many Requests` (nginx) + `Retry-After` fixe (1 s en global, 6 s sur la saisie par code) +
  `{ "message": "Too many requests" }` + `Access-Control-Allow-Origin: *` + `Access-Control-Expose-Headers:
  Retry-After` (sans lui, le front ne peut pas lire `Retry-After`). kicker-app adapté dans une PR séparée : pas de relance sur `429`, message (Q7 a).
- `413 Payload Too Large` (nginx) au-delà de 16 Ko, même forme de corps et même en-tête CORS.
- `401` de code d'accès : un seul message (« Invalid access code »), qu'il soit inconnu ou inactif.
- `400` au format habituel pour les bornes et pour un code créé avec moins de 6 caractères.
- `GET /api/v1/players/unlinked` : `401` sans jeton, `403` pour `USER`.
- `/api/internal/**` : `404` depuis Internet ; inchangé sur le réseau Docker.

**Données** : aucune table, colonne ni migration. Pas d'effet sur l'ELO, les statistiques ni la vue matérialisée.

**Configuration et mise en production** :

- hubscore : `server.forward-headers-strategy: native` dans la configuration livrée ; le secret de provisioning du VPS
  doit faire au moins 32 caractères **avant** de déployer la nouvelle version, sinon l'API refuse de démarrer.
- vps-infra : règles nginx du bloc hubscore, adresse de provisioning du client hubscore dans l'identity server.
  Déploiement manuel (pas de CI). **En tête de la checklist** : lire le vrai `application.yml` de l'identity server
  sur le VPS ; si hubscore et squash partagent `IDENTITY_PROVISIONING_URL`, la séparer en deux variables avant de
  changer celle de hubscore (Q34 c). Preuve du provisioning (création d'un compte) dans la checklist de
  l'utilisateur (Q36 a).

**ADR** : toujours justifié. La limitation n'est plus répartie entre deux dépôts, mais elle vit entièrement hors du
dépôt hubscore. Un développeur qui lit ce dépôt ne voit aucun rate limiting, alors que le contrat annonce des `429`.
Le choix est un vrai compromis (pas de code ni d'état, contre une limite qui compte aussi les saisies réussies et
n'est testable qu'avec le banc nginx). Proposition : « Limitation de débit au reverse proxy nginx (`vps-infra`) »,
avec un renvoi depuis `docs/architecture/security.md`.

## Faits trouvés

- Routes `permitAll` : `OPTIONS /**`, `/api/v1/ping`, `POST /api/v1/kicker/matches/public`,
  `POST /api/internal/identity-users`, `GET /api/v1/kicker/**`, `GET /api/v1/players/**`
  (`common/config/SecurityConfig.java:99-108`).
- Aucune limitation de débit, aucun cache et aucune dépendance de ce type dans `pom.xml`. Pas d'actuator. SpringDoc
  (`/v3/api-docs`, `/swagger-ui`) n'est pas en `permitAll` et demande donc un jeton (`docs/architecture/api.md`).
- Aucun réglage `server.forward-headers-strategy` (`config/application.example.yml`) : derrière un proxy, l'API voit
  l'IP du proxy, pas celle du client, et croit être servie en HTTP. Une limite par IP sans ce réglage regrouperait
  tous les clients dans un seul compteur.
- Prod : l'API est servie en HTTPS sur `api.hubscore.leogouchon.com` (`.github/workflows/composeAndDeploy.yml:48`),
  donc un terminateur TLS est en amont. La conf du VPS (`docker-compose.yml`, proxy) n'est pas dans le dépôt
  (`docs/process/release.md:15`).
- En local, `docker-compose.yml` publie `8080` sans proxy.
- Une seule instance de l'API (`docker compose up -d hubscore-backend`) : un compteur en mémoire est cohérent.
- Codes d'accès : 8 caractères parmi 36 par défaut, mais un admin peut choisir un code de 4 caractères seulement
  (`KickerMatchAccessCodeCreateRequestDTO.java:17-23`). Un code inconnu répond `401 Invalid access code` et un code
  inactif `401 Access code is not active` : un attaquant distingue les deux
  (`KickerMatchAccessCodeServiceDefault.java:66,71`, `GlobalExceptionHandler.java:35-40`). Chaque tentative prend un
  verrou en base (`KickerMatchAccessCodeRepository.findLockedByCode`).
- `PublicKickerMatchRequestDTO.code` n'a que `@NotBlank`, sans taille maximale (`PublicKickerMatchRequestDTO.java:13`).
- Pagination déjà bornée : `size` de 1 à 50 sur les matchs et les joueurs
  (`KickerMatchController.java:63`, `PlayerControllerV1.java:47`). `page` n'a pas de maximum.
- `playerIds` et `filter.groups[].playerIds` de `GET /api/v1/kicker/matches` ne sont pas bornés
  (`KickerMatchController.java:64`, `PlayerFilterDTO`, `PlayerGroupDTO`).
- Aucune limite de taille des corps JSON n'est configurée (Spring Boot ne plafonne que les formulaires).
- Les stats publiques `GET /kicker/stats/global`, `/season/...`, `/duo` sont coûteuses (requêtes N+1, dette P2) et
  sans cache : ce sont les routes les plus chères à appeler en boucle (`KickerStatServiceDefault`).
- `GET /api/v1/players/unlinked` renvoie des entités `Players` (dette P2). Dans kicker-app, seule la page `Invite`
  l'appelle, sous `WithProtectionRoute isAdminRestricted` (`kicker-app/src/routes/index.tsx:75-80`,
  `src/hooks/useApiEndPoint/usePlayer.ts:25`).
- kicker-app appelle sans connexion : `GET /kicker/matches`, `GET /players?size=50` (formulaire de match, y compris la
  page publique), les stats, et `POST /kicker/matches/public` (`src/modules/newMatch/components/matchForm/MatchForm.tsx:51`,
  `src/hooks/useApiEndPoint/useMatch.ts:111`). Pas de polling. `staleTime` d'1 min sur les matchs, 1 h sur la matrice,
  0 ailleurs. `QueryClient` par défaut : relance sur retour d'onglet et 3 relances en cas d'erreur
  (`src/main.tsx:23`). Aucune gestion du `429` (`src/auth/http.ts:44` ne traite que le `401`).
- Le front est hébergé sur Vercel (`kicker-app/vercel.json`), sur une autre origine que l'API : les appels partent du
  navigateur de l'utilisateur, donc l'IP vue est celle de l'utilisateur.
- Spring Security ajoute déjà par défaut `X-Content-Type-Options`, `X-Frame-Options: DENY` et `Cache-Control: no-store`.
  HSTS n'est envoyé que si la requête est vue comme HTTPS (lié au réglage des en-têtes du proxy).
- CORS déclaré deux fois. La version MVC autorise toutes les méthodes et tous les en-têtes
  (`HubscoreApplication.java:28-34`, `SecurityConfig.java:70-80`, dette P3). Le CORS ne protège pas contre un
  client autre qu'un navigateur.
- Secret de provisioning comparé avec `String.equals` (`IdentityProvisioningController.java:29`, dette P1).
- Un `401` ou `403` des filtres de Spring Security sort hors du format `ApiErrorResponseDTO` (dette P3). Un `429`
  produit dans un filtre ne passera pas non plus par `GlobalExceptionHandler` : il faut l'écrire au format commun
  dans le filtre lui-même.
- Convention : configuration par `record` `@ConfigurationProperties` validé, injection par constructeur (`CLAUDE.md`).
  Un `GET` réservé sous `/api/v1/players/**` porte `@PreAuthorize` et un test `401` (`.claude/workflow.md`, Points de
  revue).
- **vps-infra** (`C:/Users/lgouc/orca/vps-infra`, commit `379a0b0`) : nginx (`nginx:alpine`) est le seul service à
  publier des ports (`80`, `443`, `compose.yml:9-11`). `hubscore-backend` n'en publie aucun : seuls nginx et les
  conteneurs des réseaux `hubscore` et `identity-server` l'atteignent (`compose.yml:35-59`).
- Le bloc `api.hubscore.leogouchon.com` pose `X-Real-IP`, `X-Forwarded-For` (`$proxy_add_x_forwarded_for`, qui
  **ajoute** l'IP à la valeur envoyée par le client) et `X-Forwarded-Proto` (`nginx/conf.d/api.conf:40-57`). nginx
  est en bord de réseau (pas de CDN) : `$binary_remote_addr` est l'IP réelle du client, bonne clé de limitation.
- Aucun `limit_req`, `limit_conn`, `client_max_body_size` (défaut nginx : 1 Mo, puis `413` en HTML), en-tête de
  sécurité, HSTS ni `server_tokens off` dans `nginx/nginx.conf` ou `api.conf`. Le même nginx sert squash et
  l'identity server : une zone `limit_req_zone` se déclare dans le contexte `http` (partagé) et s'applique par bloc.
- `limit_req` (seau percé) ne calcule pas de `Retry-After` : la valeur sera fixe, posée par un `error_page 429` vers
  une `location` nommée qui renvoie le JSON. Une réponse d'erreur nginx n'a pas d'en-tête CORS : sans
  `Access-Control-Allow-Origin` ajouté explicitement, le navigateur masque le `429` et kicker-app (Vercel, autre
  origine) ne voit qu'une erreur réseau, sans statut.
- `vps-infra` n'a pas de CI (pas de `.github/`) : déploiement manuel sur le VPS (`git pull`, rechargement de nginx).
  Ses `api.conf` utilisent des certificats Let's Encrypt montés depuis l'hôte : la conf ne démarre pas telle quelle
  en local.
- `hubscore/docker-compose.yml` n'a pas de nginx : `make dev` ne passe pas par le proxy, donc la limite globale ne se
  voit pas en local sans montage dédié.
- Spring Boot : avec `server.forward-headers-strategy: native`, Tomcat (`RemoteIpValve`) prend l'IP client dans
  `X-Forwarded-For` en ne faisant confiance qu'aux adresses privées (réseau Docker) : correct ici puisque seul nginx
  atteint le conteneur. Effets : `getRemoteAddr()` = IP client (logs, compteur d'échecs), requête vue en HTTPS (HSTS
  de Spring Security envoyé). En `make dev`, un appel via le port publié arrive depuis la passerelle Docker (adresse
  privée) : un `X-Forwarded-For` forgé serait cru, en local seulement.
- Bureau : les joueurs d'un même lieu sortent souvent par la même IP publique (NAT). Une limite par IP s'applique à
  tout le bureau : seuil global large, et compter seulement les **échecs** du code évite de bloquer une salle qui
  enchaîne des matchs réussis.
- Formulaire de match (connecté ou public) : `GET /players?page=0&size=50&sport=kicker`, puis filtre et tri **côté
  client** (`MatchForm.tsx:51-91`). Il n'existe pas de recherche côté serveur (`GET /players` n'a que `page`, `size`,
  `sport`, `teamId`). Q8 ne touche pas `size` : aucun effet. Au-delà de 50 joueurs kicker, les suivants manquent déjà
  au formulaire (limite existante, indépendante de cette feature).
- Vérification en conditions réelles (Q13) : selon le profil, en phase Vérifier sur `make dev` (API seule). La partie
  nginx ne peut se prouver que sur un nginx lancé avec la conf de `vps-infra` (en local ou sur le VPS après
  déploiement manuel). Un test en production depuis ton poste bloquerait ton IP (et celle du bureau) pendant la
  fenêtre.
- Identity server (`vps-infra/env/identity-service/application.yml.example:45-53`) : `identity.oauth-clients` est une
  **liste de clients**, chacun avec sa `provisioning-url` et son `provisioning-secret`. L'exemple n'en déclare qu'un, et
  il est alimenté par `IDENTITY_PROVISIONING_URL` (`identity-server.env.example:23`). L'application squash a aussi un
  secret de provisioning (`env/squash-service/application.yml.example:37`) : elle est sans doute un second client. Le
  vrai `application.yml` de l'identity server est sur le VPS, hors du dépôt : on ne peut pas savoir ici si les deux
  clients partagent la variable `IDENTITY_PROVISIONING_URL`.
- `identity-backend` et `hubscore-backend` partagent le réseau `identity-server` : `http://hubscore-backend:8080`
  est joignable depuis l'identity server (`compose.yml:57-59,105-107`). Un `404` sur `/api/internal/` placé dans le
  seul bloc `api.hubscore.leogouchon.com` ne touche pas le bloc squash (`api.conf:22-38`).
- Un appel de l'identity server par le réseau Docker n'a pas de `X-Forwarded-For` : avec la stratégie `native`,
  l'API voit son adresse Docker. Sans effet, puisqu'aucun compteur applicatif n'existe.
- `add_header` dans nginx ne s'applique aux réponses d'erreur qu'avec le paramètre `always` : nécessaire pour
  `Retry-After` et `Access-Control-Allow-Origin` sur les `429` et `413`.
- nginx : une `location` qui déclare son propre `limit_req` n'hérite plus de ceux du niveau `server`. La `location`
  de `POST /kicker/matches/public` doit donc déclarer les deux zones (globale et saisie par code). Une clé vide n'est
  pas comptée : une `map` de `$request_method` (`OPTIONS` → clé vide) exclut les pré-requêtes de la limite globale.
- Force brute avec la limite de saisie (10 par minute, environ 14 400 essais par jour et par IP) : un code de 6
  caractères (2,2 milliards de combinaisons) tient des siècles ; un **code existant de 4 caractères** (1,7 million)
  serait trouvé en 2 mois en moyenne depuis une seule IP. Les codes existants restent valides (Q16 b) : les révoquer
  ou les laisser expirer relève de l'administrateur.

## Questions ouvertes

- aucune
