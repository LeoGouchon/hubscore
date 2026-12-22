# Persona QA : protection des API publiques

## Ce que je retiens

À jour des réponses des tours 1 à 4 (Q1 à Q39 et Q28 bis de `tours.md`).

### Rappel des décisions qui touchent la preuve

- **Toute la limitation de débit est dans nginx** (Q6 c, Q23 a), sur une branche de `vps-infra`. L'application n'a
  aucun compteur.
  - **Limite globale** : par IP, sur toutes les requêtes sauf `OPTIONS` (Q31 a, Q37 b), `rate=10r/s`, `burst=30`,
    `nodelay` (Q35 a).
  - **Limite stricte** : sur `POST /api/v1/kicker/matches/public`, de l'ordre de 10 par minute et par IP (Q23 a).
- **Mesure de Q35** (analyse statique de kicker-app, à confirmer dans le navigateur) : la page la plus lourde est
  l'accueil, avec 3 requêtes à froid sans connexion et 4 une fois connecté, toutes en parallèle. Aucune page ne
  dépasse 4 requêtes, il n'y a pas de polling, et React Query garde ses défauts (`retry: 3`, relance au retour sur
  l'onglet).
- **Refus `429`** (Q7 a, Q28 a, Q28 bis a) : émis par nginx, avec un corps JSON au format `ApiErrorResponseDTO`, un
  `Retry-After` fixe par zone (Q39 a) : `1` pour la limite globale, `6` pour la limite stricte, `Access-Control-Allow-Origin: *` et
  `Access-Control-Expose-Headers: Retry-After`. Ces en-têtes CORS ne sont posés que sur les réponses d'erreur de nginx.
- **Corps trop gros** (Q32 a) : `client_max_body_size 16k` sur le bloc hubscore, réponse `413` avec le même format
  JSON et les mêmes en-têtes CORS.
- **Pré-requêtes CORS** (Q37 b) : les `OPTIONS` ne comptent pas dans la limite, et Spring renvoie
  `Access-Control-Max-Age: 3600`.
- **`/api/internal/`** (Q24 a) : nginx répond `404` pour hubscore, et l'identity server appelle l'API par le réseau
  Docker. La configuration du provisioning de squash est lue sur le VPS en tête de la checklist de mise en production,
  avant de toucher à la variable (Q34 c). Les routes internes de l'identity server et de squash sont hors périmètre,
  notées en dette `vps-infra` (Q33 a).
- **HSTS** (Q25 a, Q38 a) : sur le bloc hubscore seulement, avec `server_tokens off`. Montée progressive :
  `max-age=300` au déploiement, puis 1 jour, puis 1 an une fois le renouvellement des certificats vérifié.
- **Vraie IP dans l'application** (Q26 a) : `server.forward-headers-strategy: native`.
- **Côté application** :
  - message unique pour un code invalide ou inactif, logs des échecs sans le code saisi, 6 caractères minimum pour un
    nouveau code (Q16 b sans le compteur) ;
  - bornes d'entrée (Q8 a) ;
  - `GET /players/unlinked` réservé à `ADMIN` / `MODERATOR` (Q9 a) ;
  - dette de la zone (Q10 a) ;
  - durcissement du provisioning (Q17 a) ;
  - `setMaxAge(3600)` dans la configuration CORS (Q37 b).
- **Banc nginx local** dans `vps-infra` (Q27 a) : les règles hubscore sont dans un fichier inclus par `api.conf` et par
  un compose local en HTTP placé devant `make dev`, avec un script (`nginx -t` + boucle `curl`).
- **Production** : la checklist post-déploiement provoque un vrai `429` (Q30 a) et prouve le provisioning par une
  inscription de test faite par l'utilisateur (Q36 a). L'agent ne crée aucun compte et ne saisit aucun identifiant.
- **Hors périmètre** : formulaire au-delà de 50 joueurs (dette, Q21), QR code (Q22), cache des stats (Q11), noms des
  joueurs publics (Q18, Q20), routes internes d'identity et de squash (Q33). La PR kicker-app est séparée (Q7).

### États et erreurs

- **Succès** : sous les seuils, chaque route répond exactement comme aujourd'hui.
- **`429` de nginx** : corps `{"message":"Too many requests","errors":{}}`, `Retry-After: 1` (globale) ou `Retry-After: 6` (stricte),
  `Access-Control-Allow-Origin: *`, `Access-Control-Expose-Headers: Retry-After`, `Content-Type: application/json`.
- **`413` de nginx** : même format et mêmes en-têtes CORS, sans `Retry-After`.
- **`OPTIONS`** : jamais refusé par la limite ; la réponse de Spring porte `Access-Control-Max-Age: 3600`.
- **`/api/internal/` depuis Internet** : `404`.
- **Code invalide ou inactif** : même statut (`401`) et même message.
- **Code trop court à la création** (< 6) : `400` au format `ApiErrorResponseDTO`, avec l'erreur sur `code`.
- **Redémarrage de nginx** : les compteurs repartent de zéro (accepté).

### Cas limites

- **Limite globale** : une rafale de 31 requêtes simultanées (1 + `burst` 30) passe ; au-delà, `429` immédiat
  (`nodelay`) ; une requête repasse après `Retry-After`. Le banc teste la frontière avec une marge, car la boucle `curl`
  n'est pas instantanée.
- **Limite stricte** : sous la limite, `POST /api/v1/kicker/matches/public` passe ; au-delà, `429`. Les `GET` publics
  et la création de match avec jeton ne sont pas touchés.
- Une rafale d'`OPTIONS` au-delà du seuil n'est jamais refusée.
- Deux IP ont des compteurs séparés. Un `X-Forwarded-For` forgé par le client n'a aucun effet sur nginx, qui compte
  sur `$remote_addr`.
- Les blocs squash et auth du même nginx ne sont ni limités ni modifiés (HSTS, `413`, `404 /api/internal/`).
- Corps de 16 Ko exactement : il passe ; juste au-dessus : `413`.
- Accueil de kicker-app rechargé cinq fois de suite, connecté : environ 20 requêtes `GET` hors `OPTIONS`, sous la
  rafale de 30 : aucun `429`.

### Tests

- **Application** (`./mvnw -B test` → `BUILD SUCCESS`, 0 échec) : tests unitaires et MockMvc des seuls changements
  applicatifs :
  - le message unique invalide/inactif ;
  - la longueur minimale du code (`400`) ;
  - les bornes d'entrée ;
  - les droits de `/players/unlinked` (`401` sans jeton, `403` pour `USER`, `200` pour `MODERATOR` et `ADMIN`) ;
  - le provisioning ;
  - l'en-tête `Access-Control-Max-Age: 3600` sur une pré-requête `OPTIONS` venant d'une origine autorisée.
- **nginx** : pas de test JVM. Le script du banc local de `vps-infra` (`nginx -t` + boucle `curl`) sert de preuve
  automatique pour la partie proxy.

### Quand a lieu chaque vérification

- **Phase 3 (Implémenter)** : tests automatiques tâche par tâche ; le script du banc nginx est écrit et lancé avec la
  tâche nginx.
- **Phase 4 (Vérifier), avant les PR** :
  - `./mvnw -B test` ;
  - appels `curl` directs sur `make dev` ;
  - script du banc nginx local devant `make dev` ;
  - checklist kicker-app en local à travers le banc (aucun `429` en usage normal, nombre de requêtes de l'accueil
    confirmé dans l'onglet Réseau).
- **Mise en production** (manuelle, `vps-infra` et image hubscore ensemble à cause de Q24), dans la checklist de
  l'utilisateur :
  1. Avant tout changement : lire la configuration du provisioning de squash sur le VPS (Q34 c).
  2. Après déploiement : `429` volontaire, `404` sur `/api/internal/`, HSTS à 300 s, inscription de test, connexion à
     kicker-app et à squash.
  3. Plus tard : `certbot renew --dry-run`, puis HSTS à 1 jour, puis à 1 an.

### Critères d'acceptation

- [ ] Au-delà de la rafale globale, une IP reçoit de nginx le `429` convenu (corps JSON, `Retry-After: 1`, en-têtes
  CORS), puis une requête repasse après 1 seconde : prouvé par le script du banc local (phase 4), puis par une
  boucle `curl` d'au moins 50 `GET` publics en parallèle en production (checklist) ; moyens : Docker.
- [ ] Les `OPTIONS` ne sont jamais limités : prouvé par le script du banc local (rafale d'`OPTIONS` au-delà du seuil,
  aucun `429`) ; moyens : Docker.
- [ ] Les pré-requêtes portent `Access-Control-Max-Age: 3600` : prouvé par un test MockMvc et par
  `curl -X OPTIONS -H "Origin: …" -H "Access-Control-Request-Method: GET"` sur `make dev` ; moyens : aucun.
- [ ] Au-delà de la limite stricte, `POST /api/v1/kicker/matches/public` reçoit `429` avec `Retry-After: 6`, alors
  que les `GET` publics passent toujours, et un `POST` repasse après 6 secondes : prouvé par le script du banc local ;
  moyens : Docker.
- [ ] Un corps de plus de 16 Ko reçoit `413` au même format, et un corps de 16 Ko ou moins passe : prouvé par le
  script du banc local ; moyens : Docker.
- [ ] Le `429` et le `413` sont lisibles par un navigateur sur une autre origine : prouvé par
  `curl -H "Origin: https://babyfoot.leogouchon.com"` sur le banc (`Access-Control-Allow-Origin: *` et
  `Access-Control-Expose-Headers: Retry-After` présents) ; moyens : Docker.
- [ ] `/api/internal/**` répond `404` à travers nginx : prouvé par le banc local et par `curl` en production ; moyens :
  aucun.
- [ ] Le provisioning fonctionne toujours, pour hubscore comme pour squash : prouvé par la checklist de l'utilisateur
  (configuration de squash lue sur le VPS avant le changement ; après le déploiement, invitation de test, inscription,
  ligne présente dans `users` via `docker compose exec hubscore-postgres psql`, puis suppression du compte de test) ;
  moyens : accès au VPS, une adresse e-mail de l'utilisateur.
- [ ] HSTS à `max-age=300` et version de nginx masquée sur `api.hubscore` seulement : prouvé par `curl -I` en
  production (`Strict-Transport-Security: max-age=300`, `Server: nginx` sans version), et `api.squash` / `api.auth`
  sans HSTS ajouté ; moyens : aucun. Les montées à 1 jour puis 1 an, après `certbot renew --dry-run` réussi, vont dans
  la checklist d'après déploiement.
- [ ] Les blocs squash et auth sont inchangés : prouvé par la relecture du diff `vps-infra`, puis par une connexion
  réussie à kicker-app et à squash (checklist) ; moyens : comptes de l'utilisateur.
- [ ] L'application voit la vraie IP du client : prouvé par la ligne de log d'un échec de code d'accès, sans le code
  saisi. En local à travers le banc, l'IP est celle de l'hôte et non celle du conteneur nginx ; en production, c'est
  l'IP publique de l'utilisateur (checklist) ; moyens : Docker, accès aux logs du VPS.
- [ ] Codes invalide et inactif : même statut et même message : prouvé par un test MockMvc et par `curl` sur
  `make dev` ; moyens : un code révoqué en base de dev.
- [ ] Création d'un code de moins de 6 caractères → `400`, et les codes existants restent valides : prouvé par un test
  MockMvc et un test unitaire ; en conditions réelles avec un jeton `ADMIN` s'il est fourni, sinon dans la checklist ;
  moyens : jeton `ADMIN`.
- [ ] L'usage normal de kicker-app n'est jamais refusé : prouvé par la checklist en local à travers le banc, puis en
  production. On y navigue vite, on recharge l'accueil cinq fois en étant connecté, on saisit un match par code, et
  l'onglet Réseau confirme 3 ou 4 requêtes au plus par page ; moyens : kicker-app local, navigateur.
- [ ] Les autres changements applicatifs (bornes, `/players/unlinked`, provisioning, dette) ont leurs tests, et les
  contrats sont inchangés sous les seuils : prouvé par `./mvnw -B test` (`BUILD SUCCESS`) ; moyens : aucun.

## Faits trouvés

- nginx est le seul service qui publie des ports (`vps-infra/compose.yml:5-14`). `api.hubscore.leogouchon.com`
  résout directement vers le VPS, sans CDN : `$remote_addr` est la vraie IP du client.
- Un seul fichier de sites pour les trois API ; le bloc hubscore pose `X-Real-IP`, `X-Forwarded-For` et
  `X-Forwarded-Proto` (`vps-infra/nginx/conf.d/api.conf:38-55`). `conf.d/*.conf` est inclus dans `http`
  (`vps-infra/nginx/nginx.conf:18`).
- `api.conf` charge les certificats Let's Encrypt et les hôtes Docker du VPS : il ne démarre pas en local
  (`vps-infra/nginx/conf.d/api.conf:44-48`). `vps-infra` n'a pas de CI.
- Par défaut, `limit_req` de nginx répond `503` sans `Retry-After` : il faut `limit_req_status 429` et une
  `error_page` dédiée. Avec un seau percé (`rate` + `burst`), il n'y a pas de « fenêtre » : `Retry-After` est une
  valeur fixe choisie par zone.
- Spring gère le CORS sans `setMaxAge` (`common/config/SecurityConfig.java:72-83`) : pas d'`Access-Control-Max-Age`,
  donc les navigateurs gardent une pré-requête 5 secondes seulement.
- kicker-app relance 3 fois par défaut une requête en erreur (`kicker-app/src/main.tsx:23`). L'écran de saisie
  publique lit `error.response?.data?.message`
  (`kicker-app/src/modules/publicNewMatch/PublicNewMatch.tsx:21`).
- Le provisioning se fait par `POST /api/internal/identity-users`, protégé par un secret partagé
  (`user_service/controller/IdentityProvisioningController.java:26-30`).
- Codes invalide et inactif : aujourd'hui `401` avec des messages distincts (`GlobalExceptionHandler.java:35-41`).

## Questions ouvertes

- aucune
