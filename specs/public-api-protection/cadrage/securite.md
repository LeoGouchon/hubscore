# Persona Sécurité : protection des API publiques

## Ce que je retiens

### Contexte et objectif (angle sécurité)

À terme, toutes les routes exigeront une connexion. D'ici là, on réduit ce qu'un client anonyme peut faire avec les
surfaces publiques, sans changer les données publiques (Q18) ni les usages anonymes de kicker-app. CORS ne protège de
rien ici : il ne bride que les navigateurs.

### Périmètre retenu (Q15 : a)

Toute la limitation de débit se fait au proxy nginx (Q6 : c, Q23 : a). Il n'y a aucun compteur dans l'application.

1. **Code d'accès** (Q16 : b, revu par Q23 : a) :
   - une limite nginx propre à `POST /api/v1/kicker/matches/public`, plus stricte que la limite globale (de l'ordre
     de 10 par minute et par IP), qui compte toutes les saisies, réussies ou non ;
   - un seul message pour « code invalide » et « code inactif » ;
   - les échecs sont tracés dans les logs avec l'IP du client, sans le code saisi ;
   - la longueur minimale des nouveaux codes passe à 6 (`400` en dessous), et les codes existants restent valides.
2. **Provisioning** :
   - durcissement du secret (Q17 : a) : comparaison à temps constant ; refus de démarrer si le secret est absent, trop
     court ou égal à la valeur par défaut ; corps validé ;
   - blocage au proxy (Q24 : a) : nginx répond `404` sur `/api/internal/` dans le seul bloc hubscore, et l'identity
     server appelle hubscore par le réseau Docker (`http://hubscore-backend:8080`). Les deux changements partent
     ensemble.
3. **Limitation de débit globale** au proxy (Q31 : a) : toutes les requêtes, par IP, avec un seuil large, car le
   bureau et les réseaux mobiles partagent des IP (Q19 : b). Ordre de grandeur (Q35 : a) : 10 requêtes par seconde,
   rafale de 30, sans délai.
   - Les pré-requêtes `OPTIONS` ne sont pas comptées, et Spring met leur réponse en cache côté navigateur pendant une
     heure (Q37 : b). C'est acceptable pour la sécurité : une `OPTIONS` est traitée par le filtre CORS sans toucher à
     la base.
   - Le `429` porte `Retry-After` et un corps `ApiErrorResponseDTO` (Q7, Q28). `Retry-After` vaut 1 s pour la
     limite globale et 6 s pour la limite de la saisie par code (Q39 : a).
   - Seules les réponses d'erreur de nginx (`429`, `413`) portent `Access-Control-Allow-Origin: *` (Q28 bis).
4. **En-têtes** (Q25 : a) : HSTS sans `preload` et `server_tokens off`, dans le seul bloc hubscore de nginx. HSTS
   monte par paliers (Q38 : a) : 300 s, puis 1 jour, puis 1 an.
5. **Vraie IP du client dans l'application** (Q26 : a) : `server.forward-headers-strategy: native`.
6. **Erreurs** : une exception inattendue donne un `500` générique, sans message brut (Q10 : a).
7. **Bornes d'entrée** : listes de joueurs et de groupes, `code` et corps des `POST` (Q8 : a, Q32 : a).
8. **`/players/unlinked`** réservé à `ADMIN` et `MODERATOR` (Q9 : a).

### Hors périmètre

- Les noms et l'historique des joueurs restent publics (Q18 : a, Q20 : a).
- Le cache des statistiques (Q11 : a).
- Le formulaire de plus de 50 joueurs (Q21, en dette) et le QR code (Q22).
- Les comptes de service (Q2).
- squash et l'identity server : rien ne change pour eux dans nginx, ni en-têtes ni blocage. Leurs routes
  `/api/internal/**` restent exposées : à noter dans la dette de vps-infra (Q33 : a).

### Droits

- Rien ne change pour les rôles, hormis `/players/unlinked`.
- Le refus est garanti par le serveur (application et proxy), sans dépendre de kicker-app.

### Secrets

- Le secret de provisioning vient des fichiers d'environnement du VPS, sans valeur par défaut en production. Il
  n'apparaît jamais dans un log ni dans une réponse.
- Le basculement de l'URL de provisioning ne change pas le secret.

### Points de vigilance au déploiement (pour le plan et la checklist)

- Dans la configuration réelle de l'identity server (sur le VPS, pas dans vps-infra), on change **seulement** l'entrée
  `oauth-clients` de hubscore. squash a sa propre entrée et sa propre URL : il ne faut pas y toucher.
- Il faut vérifier que l'identity server résout bien `hubscore-backend` sur le réseau `identity-server`.
- En tête de la checklist de mise en production : vérifier sur le VPS l'adresse de provisioning de squash (Q34 : c).
- Le provisioning se prouve dans la checklist de l'utilisateur (Q36 : a).
- Ordre de déploiement : d'abord la nouvelle URL de provisioning (redémarrer l'identity server), ensuite le blocage
  nginx. Puis tester une inscription de bout en bout sur hubscore et sur squash.

## Faits trouvés

### Dépôt hubscore

- Routes publiques : `OPTIONS /**`, `/api/v1/ping`, `POST /api/v1/kicker/matches/public`,
  `POST /api/internal/identity-users`, `GET /api/v1/kicker/**`, `GET /api/v1/players/**`
  (`src/main/java/com/leogouchon/hubscore/common/config/SecurityConfig.java:98-110`).
- Code d'accès : longueur de 4 à 64, valeur choisie libre (`KickerMatchAccessCodeCreateRequestDTO.java:19-23`).
  Génération par `SecureRandom` (`KickerMatchAccessCodeServiceDefault.java:23-24,103-113`). Les deux messages d'échec
  sont distincts, en `401` (`KickerMatchAccessCodeServiceDefault.java:66-73`, `GlobalExceptionHandler.java:35-41`).
- Provisioning : `String.equals`, corps sans `@Valid`. Un `playerId` relie le compte au joueur
  (`user_service/controller/IdentityProvisioningController.java:26-42`). Valeur par défaut `hubscore-secret`
  (`config/application.example.yml`).
- `RuntimeException` traduite en `400` avec son message (`GlobalExceptionHandler.java:62-68`).
- `server.forward-headers-strategy` n'est pas défini (`config/application.example.yml`) : derrière nginx,
  l'application voit l'IP du proxy, pas celle du client.

### Dépôt vps-infra (`C:/Users/lgouc/orca/vps-infra`, commit `379a0b0`)

- Seul nginx publie des ports (`80` et `443`). `hubscore-backend` ne publie pas `8080`. Les bases PostgreSQL ne sont
  liées qu'à `127.0.0.1` (`15431` pour hubscore) (`compose.yml`).
- Le vhost `api.hubscore.leogouchon.com` relaie **tout** (`location /`) vers `hubscore-backend:8080`, donc
  `/api/internal/**` est joignable depuis Internet (`nginx/conf.d/api.conf`).
- Port 80 : redirection `301` vers HTTPS, sauf pour les challenges ACME (`nginx/conf.d/api.conf`).
- En-têtes transmis : `Host`, `X-Real-IP`, `X-Forwarded-For` (`$proxy_add_x_forwarded_for`, qui ajoute à la valeur
  envoyée par le client) et `X-Forwarded-Proto` (`nginx/conf.d/api.conf`).
- Absents : `limit_req` / `limit_conn`, HSTS (`Strict-Transport-Security`), `server_tokens off`, `ssl_protocols`
  explicite, `client_max_body_size` (1 Mo par défaut), délais du proxy (`nginx/nginx.conf`, `nginx/conf.d/api.conf`).
- L'identity server tourne sur le même VPS (`identity-backend`). Il partage le réseau Docker `identity-server` avec
  `hubscore-backend` et pourrait appeler `http://hubscore-backend:8080` sans passer par Internet (`compose.yml`).
- L'URL de provisioning vient de `IDENTITY_PROVISIONING_URL`. L'exemple pointe vers une URL publique HTTPS
  (`env/identity-service/identity-server.env.example:23`). La valeur réelle est sur le VPS, pas dans le dépôt.
- Le même nginx sert aussi squash et l'identity server, chacun dans son bloc `server`. Une règle posée dans le bloc
  `http` de `nginx.conf` s'appliquerait aux trois API, une règle posée dans le bloc hubscore ne toucherait que lui.

- squash (`squash-backend`) reçoit ses utilisateurs de l'identity server comme hubscore : même bloc de configuration
  `identity` (`provisioning-secret`, client `squash-hub-client`). Il a donc sans doute sa propre route
  `/api/internal/identity-users` (`env/squash-service/application.yml.example:32-38`).
- squash a son propre bloc `server` nginx (`api.squash.leogouchon.com`). Bloquer `/api/internal/` dans le bloc
  hubscore ne le touche pas (`nginx/conf.d/api.conf`).
- L'identity server déclare une entrée `oauth-clients` par client, chacune avec ses propres `provisioning-url` et
  `provisioning-secret`. L'exemple n'en montre qu'une (`auth-portal`), alimentée par la variable unique
  `IDENTITY_PROVISIONING_URL` (`env/identity-service/application.yml.example:47-53`,
  `identity-server.env.example:21-23`). La configuration réelle, avec ses entrées hubscore et squash, n'est que sur le
  VPS.
- `squash-backend` et `hubscore-backend` sont tous deux sur le réseau Docker `identity-server`, à côté de
  `identity-backend` (`compose.yml`).
- Dans l'autre sens, hubscore appelle `POST <identity.internal-url>/api/internal/invitations`. Par défaut,
  `internal-url` vaut l'URL publique de l'émetteur (`env/hubscore-service/application.yml.example`). Le bloc nginx de
  l'identity server relaie tout : ses routes `/api/internal/**` sont donc probablement joignables depuis Internet
  (`nginx/conf.d/api.conf`).

## Questions ouvertes

- aucune
