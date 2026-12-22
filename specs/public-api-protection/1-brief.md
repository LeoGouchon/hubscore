# Brief : protection des API publiques

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `feat/public-api-protection` (et une branche du dépôt `vps-infra` pour la partie nginx)
- **Date** : 2026-12-20

## Besoin

À terme, toutes les routes exigeront une connexion. D'ici là, plusieurs routes de l'API restent ouvertes à
n'importe qui sur Internet : la lecture du classement, des matchs et des statistiques, la saisie d'un match par code
d'accès, et la route interne de provisioning. Rien n'y limite les abus. Un script peut aspirer les données des
joueurs, saturer la base, essayer des codes d'accès sans fin pour enregistrer de faux matchs qui faussent l'ELO, ou
viser la route qui relie un compte à n'importe quel joueur.

Priorités de l'utilisateur (Q1) : d'abord limiter l'exposition des données personnelles, ensuite empêcher la saisie
abusive de matchs. Contrainte : les collègues qui consultent l'app sans se connecter, surtout depuis leur téléphone,
ne doivent rien perdre (Q2 a, Q3 a).

## Solution retenue

Une étape intermédiaire : on protège sans changer ce qu'un anonyme peut voir ou faire (Q3 a, Q15 a). Les changements
se répartissent sur deux dépôts.

**Au reverse proxy nginx** (dépôt `vps-infra`, bloc `api.hubscore.leogouchon.com` seulement), voir
[ADR 0010](../../docs/decisions/0010-limitation-debit-proxy-nginx.md) :

- **Limite globale** par IP sur toutes les requêtes, sauf les pré-requêtes `OPTIONS` : 10 requêtes par seconde,
  rafale de 30, sans mise en attente (Q31 a, Q35 a, Q37 b).
- **Limite stricte** par IP sur `POST /api/v1/kicker/matches/public` : 10 par minute, en plus de la limite globale.
  Elle compte toutes les saisies, réussies ou non (Q23 a).
- **Corps de requête** plafonné à 16 Ko (Q8 a, Q32 a).
- **Refus lisibles par le front** : `429` et `413` en JSON, avec les en-têtes CORS (Q7 a, Q28 a, Q28 bis a, Q39 a).
- **`/api/internal/`** répond `404` depuis Internet. L'identity server appelle désormais l'API par le réseau Docker
  (Q24 a).
- **HSTS**, posé par paliers (Q25 a, Q38 a), et version de nginx masquée.
- **Banc de test local** : les règles hubscore sont dans un fichier inclus à la fois par la conf de production et par
  un petit montage local devant `make dev`, avec un script de vérification (Q27 a).

**Dans l'application hubscore** :

- **Code d'accès** (Q16 b, sans compteur d'échecs, cf. Q23 a) :
    - même réponse pour un code inconnu et un code inactif ;
    - échecs tracés dans les logs avec l'IP du client, sans le code saisi ;
    - au moins 6 caractères pour un nouveau code.
- **Provisioning** (Q17 a) :
    - comparaison du secret en temps constant ;
    - refus de démarrer si le secret est absent, fait moins de 32 caractères ou vaut la valeur par défaut ;
    - corps validé.
- **`GET /api/v1/players/unlinked`** réservé à `ADMIN` et `MODERATOR` (Q9 a).
- **Bornes d'entrée** sur les filtres de joueurs et sur le code (Q8 a).
- **Erreur inattendue** : un `500` générique, sans message brut (Q15 a).
- **Vraie IP du client** lue derrière nginx (Q26 a).
- **CORS** déclaré une seule fois, et pré-requêtes mises en cache 1 heure par le navigateur (Q10 a, Q37 b).
- **Dette de la zone** traitée (Q10 a) : comparaison du secret, CORS en double, messages distincts du code d'accès.

**Dans kicker-app**, une PR séparée, hors de cette branche (Q7 a) : ne pas relancer une requête sur `429`, et afficher
un message d'attente.

## Rôles et accès

| Rôle        | Voit                                                                                                          | Peut faire                                                                                  | Est refusé                                                                                                       |
| ----------- | ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| Anonyme     | Accueil, classements, historique, fiche et stats d'un joueur, duos, matrice, succès (noms en clair, inchangé) | Enregistrer un match avec un code d'accès                                                   | Joueurs sans compte (`401`) ; au-delà des limites (`429`) ; corps > 16 Ko (`413`) ; `/api/internal/` (`404`)     |
| `USER`      | Idem, plus ses propres données                                                                                | Enregistrer un match sans code, créer un joueur                                             | Joueurs sans compte (`403`) ; actions `MODERATOR` / `ADMIN` ; mêmes limites que l'anonyme                        |
| `MODERATOR` | Idem, plus les joueurs sans compte                                                                            | Idem, plus les invitations                                                                  | Actions `ADMIN` ; mêmes limites                                                                                  |
| `ADMIN`     | Tout                                                                                                          | Codes d'accès (au moins 6 caractères pour un nouveau code), suppression, recalcul, rôles    | Mêmes limites par IP                                                                                             |

Le refus est toujours garanti par le serveur (nginx ou API), jamais par kicker-app. Seule `/players/unlinked` change
de droits.

## Scénarios

1. En tant qu'anonyme, je veux consulter le classement, l'historique et la fiche d'un joueur sans me connecter, afin de
   suivre les résultats depuis mon téléphone. Rien ne doit changer pour moi tant que mon usage est normal.
2. En tant que joueur sans compte, je veux enregistrer un match avec un code d'accès, afin que mes matchs comptent.
   C'est une exception durable, qui restera ouverte après la fermeture générale (Q4 a).
3. En tant qu'admin, je veux créer un code d'accès d'au moins 6 caractères, afin qu'il ne puisse pas être deviné.
4. En tant qu'admin ou modérateur, je veux lister les joueurs sans compte pour les inviter. Personne d'autre ne les
   voit.
5. En tant qu'exploitant, je veux qu'un script qui martèle l'API ou essaie des codes en boucle soit arrêté par nginx
   avant d'atteindre l'API.

## Données et contrats

- **Réponse `429`, émise par nginx** (nouvelle) :
    - statut `429` ;
    - en-têtes `Content-Type: application/json`, `Retry-After: 1` (limite globale) ou `Retry-After: 6` (saisie par
      code), `Access-Control-Allow-Origin: *` et `Access-Control-Expose-Headers: Retry-After` ;
    - corps au format `ApiErrorResponseDTO` : `{ "message": "Too many requests", "errors": {} }`.
    - Les en-têtes CORS ne sont posés que sur les réponses d'erreur de nginx (`429`, `413`). Aucune liste d'origines
      dans nginx : kicker-app n'envoie pas de credentials.
- **Réponse `413`, émise par nginx** (nouvelle) : au-delà de 16 Ko, même forme et mêmes en-têtes CORS, sans
  `Retry-After`.
- **`POST /api/v1/kicker/matches/public`** :
    - code inconnu ou inactif → `401` avec un message unique (`Invalid access code`) ;
    - `code` de plus de 64 caractères → `400`.
- **Création d'un code d'accès** (`ADMIN`) : moins de 6 caractères → `400` au format habituel, avec l'erreur sur
  `code`.
- **`GET /api/v1/kicker/matches`** : `playerIds` limité à 20 identifiants, `filter.groups` à 10 groupes, chacun limité
  à 20 identifiants ; au-delà, `400`. `size` reste plafonné à 50, sans changement.
- **`GET /api/v1/players/unlinked`** : `401` sans jeton, `403` pour `USER`, `200` pour `MODERATOR` et `ADMIN`.
- **`/api/internal/**`** : `404` depuis Internet, inchangé sur le réseau Docker.
- **Pré-requêtes CORS** : la réponse porte `Access-Control-Max-Age: 3600`.
- **Identity server** (hors dépôt) : il appelle le provisioning de hubscore à
  `http://hubscore-backend:8080/api/internal/identity-users`. Seule l'entrée du client hubscore change ; celle de
  squash ne bouge pas. Le secret ne change pas, mais il doit faire au moins 32 caractères avant le déploiement de
  l'API.
- **kicker-app** : aucun contrat existant ne change sous les seuils. Le front n'appelle `/players/unlinked` que depuis
  la page Invite, réservée à l'administration.
- **Données** : aucune table, colonne ni migration. Aucun effet sur l'ELO, les statistiques ni la vue matérialisée.

## Règles métier et cas limites

- **Ce que la feature protège des données personnelles** (Q20 a) : elle freine l'extraction en masse, réserve la
  liste des joueurs sans compte et supprime les erreurs brutes. **Les noms et l'historique restent lisibles un par
  un.** La vraie protection viendra avec la fermeture de toutes les routes (Q18 a).
- **Limites par IP** : les utilisateurs se connectent surtout en données mobiles ou depuis des réseaux variés (Q19 b).
  Des utilisateurs derrière une même IP partagent la même limite, ce que le seuil large permet d'absorber.
- **Dimensionnement** : la page la plus lourde de kicker-app (l'accueil) fait 3 requêtes sans connexion et 4 une fois
  connecté. Aucune page ne dépasse 4, et l'app n'interroge pas l'API à intervalle régulier (Q35 a, analyse du code, à
  confirmer dans le navigateur). Recharger l'accueil 5 fois de suite reste sous la rafale de 30.
- **Pré-requêtes `OPTIONS`** : jamais comptées dans la limite, et mises en cache 1 heure. Un utilisateur connecté
  n'est pas pénalisé.
- **Saisie par code** : une vraie partie dure plusieurs minutes, donc la limite de 10 par minute ne gêne pas un
  enchaînement de matchs. Elle s'ajoute à la limite globale.
- **Codes existants de moins de 6 caractères** : ils restent valides. Un code de 4 caractères serait trouvé en environ
  2 mois depuis une seule IP à 10 essais par minute. Le révoquer ou le laisser expirer relève de l'admin.
- **Client qui falsifie son IP** : un `X-Forwarded-For` forgé ne change rien à la limite, que nginx compte sur l'IP
  réelle de la connexion. Côté API, l'en-tête n'est cru que s'il vient du réseau Docker.
- **Redémarrage de nginx** : les compteurs repartent de zéro (accepté).
- **squash et identity server** : leurs blocs nginx ne sont pas modifiés (ni limite, ni HSTS, ni `404`).

## États et erreurs

- **Succès** : sous les seuils, chaque route répond exactement comme aujourd'hui.
- **Limite dépassée** : `429` JSON de nginx avec `Retry-After` ; une requête repasse après ce délai.
- **Corps trop gros** : `413` JSON de nginx.
- **Code d'accès invalide ou inactif** : `401` avec le même message ; l'échec est tracé dans les logs avec l'IP du
  client, sans le code.
- **Entrée hors bornes, ou code trop court à la création** : `400` au format `ApiErrorResponseDTO`.
- **Droits refusés** : `401` / `403` de Spring Security, inchangés.
- **Erreur inattendue** : `500` générique, sans message interne ni SQL. Une erreur attendue qui passait jusqu'ici par
  une `RuntimeException` générique garde son statut grâce à une exception nommée (convention du projet).
- **Secret de provisioning faible ou absent** : l'API refuse de démarrer, avec un message clair dans les logs, sans
  afficher la valeur du secret.

## Tests

- **Application** (`./mvnw -B test` → `BUILD SUCCESS`) : un test unitaire ou MockMvc pour chaque changement
  applicatif :
    - message unique du code d'accès ;
    - longueur minimale d'un nouveau code (`400`), codes existants toujours acceptés ;
    - bornes d'entrée (`400`) ;
    - droits de `/players/unlinked` (`401`, `403`, `200`) ;
    - provisioning : comparaison du secret, corps validé, refus de démarrer sur un secret faible ;
    - `500` générique sur une erreur inattendue ;
    - en-tête `Access-Control-Max-Age: 3600` sur une pré-requête venant d'une origine autorisée.
- **nginx** : aucun test JVM (Q12). La preuve automatique est le script du banc local de `vps-infra`, avec `nginx -t`
  et une boucle `curl` (Q27 a).

## Critères d'acceptation

- [ ] Au-delà de la rafale globale, une IP reçoit le `429` convenu (corps JSON, `Retry-After: 1`, en-têtes CORS), et
  une requête repasse après 1 seconde : prouvé par le script du banc local, puis par une boucle d'au moins 50 `GET` en
  parallèle en production (checklist, Q30 a) ; moyens : Docker.
- [ ] Une rafale d'`OPTIONS` au-delà du seuil n'est jamais refusée : prouvé par le script du banc local ; moyens :
  Docker.
- [ ] Les pré-requêtes portent `Access-Control-Max-Age: 3600` : prouvé par un test MockMvc et par `curl -X OPTIONS`
  sur `make dev` ; moyens : aucun.
- [ ] Au-delà de la limite stricte, `POST /api/v1/kicker/matches/public` reçoit `429` avec `Retry-After: 6` alors que
  les `GET` passent toujours, et un `POST` repasse après 6 secondes : prouvé par le script du banc local ; moyens :
  Docker.
- [ ] Un corps de plus de 16 Ko reçoit `413` au même format, et un corps de 16 Ko passe : prouvé par le script du banc
  local ; moyens : Docker.
- [ ] Le `429` et le `413` sont lisibles depuis une autre origine (`Access-Control-Allow-Origin: *` et
  `Access-Control-Expose-Headers: Retry-After`) : prouvé par `curl -H "Origin: https://babyfoot.leogouchon.com"` sur
  le banc ; moyens : Docker.
- [ ] `/api/internal/**` répond `404` à travers nginx : prouvé par le banc local, puis par `curl` en production ;
  moyens : aucun.
- [ ] Le provisioning fonctionne toujours pour hubscore comme pour squash : prouvé par la checklist de l'utilisateur.
  Avant le changement, on lit sur le VPS la configuration de squash (Q34 c). Après le déploiement, on fait une
  invitation de test, l'inscription, on vérifie la ligne dans `users`, puis on supprime le compte de test (Q36 a) ;
  moyens : accès au VPS, une adresse e-mail de l'utilisateur.
- [ ] HSTS à `max-age=300` et version de nginx masquée sur `api.hubscore` seulement, sans HSTS ajouté sur
  `api.squash` ni `api.auth` : prouvé par `curl -I` en production. Le passage à 1 jour puis à 1 an, après un
  `certbot renew --dry-run` réussi, va dans la checklist ; moyens : aucun.
- [ ] Les blocs squash et auth de nginx sont inchangés : prouvé par la relecture du diff `vps-infra` et par une
  connexion réussie à kicker-app et à squash (checklist) ; moyens : comptes de l'utilisateur.
- [ ] L'API voit la vraie IP du client : prouvé par la ligne de log d'un échec de code, sans le code saisi. À travers
  le banc local, on voit l'IP de l'hôte et non celle du conteneur nginx ; en production, l'IP publique de
  l'utilisateur (checklist) ; moyens : Docker, logs du VPS.
- [ ] Un code invalide et un code inactif donnent le même statut et le même message : prouvé par un test MockMvc et par
  `curl` sur `make dev` ; moyens : un code révoqué en base de dev.
- [ ] Créer un code de moins de 6 caractères donne `400`, et les codes existants plus courts restent valides : prouvé
  par un test MockMvc et un test unitaire ; en conditions réelles avec un jeton `ADMIN` s'il est fourni, sinon dans la
  checklist ; moyens : jeton `ADMIN`.
- [ ] `/players/unlinked` répond `401` sans jeton, `403` pour `USER`, `200` pour `MODERATOR` et `ADMIN` : prouvé par
  des tests MockMvc et par `curl` sans jeton sur `make dev` ; moyens : jetons des rôles dans la checklist.
- [ ] Une entrée hors bornes donne `400`, et une erreur inattendue un `500` sans message interne : prouvé par des
  tests MockMvc ; moyens : aucun.
- [ ] L'API refuse de démarrer avec un secret de provisioning absent, trop court ou égal à la valeur par défaut, et la
  comparaison se fait en temps constant : prouvé par des tests unitaires ; moyens : aucun.
- [ ] L'usage normal de kicker-app n'est jamais refusé : prouvé par la checklist, en local à travers le banc puis en
  production. On navigue vite, on recharge l'accueil 5 fois en étant connecté, on saisit un match par code : aucun
  `429`, et l'onglet Réseau confirme 3 à 4 requêtes au plus par page ; moyens : kicker-app local, navigateur.
- [ ] Toute la suite passe et les contrats sont inchangés sous les seuils : prouvé par `./mvnw -B test`
  (`BUILD SUCCESS`) ; moyens : aucun.

## Hors périmètre

- La fermeture de toutes les routes (cible future) et les comptes de service pour des tiers (Q2).
- La réduction des données publiques, dont les noms des joueurs (Q18 a, Q20 a).
- Un compteur des échecs de code dans l'application (Q23 a : tout au proxy pour l'instant, voir l'ADR 0010).
- Le cache des statistiques publiques (Q11 a) : piste notée dans `docs/tech-debt.md`.
- Le formulaire de match limité à 50 joueurs dans kicker-app (Q21 a) : noté en dette.
- Le QR code de saisie lié à un code d'accès (Q22 a) : feature à part.
- Les routes `/api/internal/**` de l'identity server et de squash, encore joignables depuis Internet (Q33 a) : dette
  de `vps-infra`.
- HSTS et limites pour squash et l'identity server (Q25 a).
- La PR kicker-app (pas de relance sur `429`, message d'attente) : séparée (Q7 a).

## Décisions

- **Toute la limitation de débit se fait au proxy nginx, sans compteur dans l'API** (Q6 c, Q23 a) : nginx est déjà en
  place et c'est le seul point d'entrée. C'est toujours mieux que l'absence actuelle de limite.
  [ADR 0010](../../docs/decisions/0010-limitation-debit-proxy-nginx.md).
- **Les refus de nginx suivent le format `ApiErrorResponseDTO`** (Q7 a, Q28 a), conformément à
  l'[ADR 0006](../../docs/decisions/0006-format-des-erreurs.md). Ils portent `Retry-After: 1` ou `Retry-After: 6`, le
  temps qu'une place se libère dans chaque zone (Q39 a).
- **`Access-Control-Allow-Origin: *` sur les seules réponses d'erreur de nginx** (Q28 bis a) : il n'y a ainsi aucune
  liste d'origines en double. C'est sans risque, car ces réponses sont statiques. Si kicker-app passait un jour aux
  cookies, il faudrait revenir à une liste.
- **Les seuils sont dimensionnés sur kicker-app** (Q35 a) : 10 requêtes par seconde avec une rafale de 30 en global,
  10 par minute sur la saisie par code. Les `OPTIONS` ne comptent pas (Q37 b), et la limite globale s'applique à
  toutes les requêtes, connectées ou non (Q31 a), pour ne pas pouvoir être contournée avec un faux jeton.
- **Corps plafonné à 16 Ko par nginx, avec un `413`** (Q32 a) : ça remplace le `400` envisagé en Q8. C'est le statut
  prévu pour ce cas, et il n'y a pas de code à écrire.
- **Code d'accès** (Q16 b) : message unique, échecs tracés sans le code, 6 caractères minimum pour un nouveau code.
  Les codes existants restent valides.
- **`/players/unlinked` réservé à `ADMIN` et `MODERATOR`** (Q9 a) : **écart accepté** à la règle « tout `GET` sous
  `/api/v1/players/**` est public ». La donnée ne sert qu'aux invitations, et l'exception est documentée dans `api.md`.
- **Noms des joueurs inchangés** (Q18 a) : la convention des `GET` publics et le contrat de kicker-app sont respectés.
- **`/api/internal/` fermé depuis Internet pour hubscore**, et provisioning par le réseau Docker (Q24 a). Ordre de mise
  en production : d'abord vérifier la configuration de squash sur le VPS (Q34 c), puis changer l'URL de provisioning
  de hubscore, puis activer le blocage nginx.
- **Provisioning durci** (Q17 a), avec un secret d'au moins 32 caractères à poser sur le VPS avant le déploiement.
- **HSTS sur le seul bloc hubscore, par paliers** (Q25 a, Q38 a) : 300 s, puis 1 jour, puis 1 an. Sans
  `includeSubDomains` ni `preload`.
- **Vraie IP du client lue par l'API**, en ne faisant confiance qu'au réseau Docker (Q26 a).
- **Dette de la zone traitée dans la feature** (Q10 a) : comparaison du secret, CORS en double, messages distincts du
  code d'accès.
- **Erreur inattendue en `500` générique** (Q15 a), conformément à la convention des erreurs.
- **Ressource introuvable en `404`** (ajouté à la planification) : un joueur inconnu sur
  `GET /api/v1/kicker/stats/player/{id}` et un utilisateur inconnu sur `DELETE /api/v1/users/{id}` passent de `400` à
  `404`, par une exception nommée, comme le veut la convention. kicker-app ne distingue pas ces deux statuts et
  n'appelle pas `DELETE /users`.
- **Preuves** : banc nginx local dans `vps-infra` (Q27 a), dépassement volontaire en production (Q30 a), provisioning
  prouvé par l'utilisateur (Q36 a).
- **La description de la PR liste toutes les étapes du déploiement** (demande de l'utilisateur à la validation) :
  vérifier la configuration de provisioning de squash sur le VPS, poser un secret d'au moins 32 caractères avant de
  déployer l'API, changer l'URL de provisioning de hubscore puis activer les règles nginx dans cet ordre, puis la
  checklist d'après déploiement (`429` volontaire, `404` sur `/api/internal/`, inscription de test, HSTS par paliers).

## Glossaire

- Aucun terme ajouté ni modifié.
