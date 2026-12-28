# Sécurité

Hubscore est un resource server OAuth 2.0 : il ne gère ni mot de passe ni session, il valide les jetons JWT émis par
l'identity server et en déduit l'utilisateur et son rôle.

## Fichiers clés

- `common/config/SecurityConfig.java` : décodeur JWT, conversion en rôle, routes publiques, CORS, en-têtes de
  sécurité, réponses 401/403.
- `user_service/service/IdentityUserSynchronizer.java` : met à jour l'utilisateur à partir des claims du jeton.
- `user_service/service/impl/IdentityProvisioningServiceDefault.java` : création d'utilisateur appelée par l'identity
  server (secret vérifié par `IdentityProvisioningProperties`).
- `user_service/service/InvitationService.java` : création d'invitation déléguée à l'identity server.
- `user_service/entity/Users.java`, `UserRole.java` : compte et rôle.

## Validation du jeton

`jwtDecoder` construit un `NimbusJwtDecoder` sur `identity.jwk-set-uri` et vérifie :

- la signature (clés publiées par l'identity server) ;
- l'émetteur (`identity.issuer`) et les dates de validité ;
- l'audience : le claim `aud` doit contenir `identity.audience` (`default-api` en local).

La session est **sans état** (`STATELESS`), CSRF est désactivé. Une requête sans jeton valide sur une route protégée
reçoit `401 Unauthorized`, un rôle insuffisant `403 Forbidden`. Le refus d'un `@PreAuthorize` n'est pas traduit par
`GlobalExceptionHandler` : il le relance (`rethrowSecurityException`) et Spring Security répond `401` ou `403` (voir
[overview.md](overview.md#gestion-des-erreurs)).

## Du jeton au rôle

À chaque requête authentifiée, le convertisseur :

1. appelle `IdentityUserSynchronizer.synchronize(jwt)` : si un utilisateur a `identity_user_id = sub`, son e-mail et
   le prénom / nom de son joueur sont mis à jour depuis les claims (`email`, `given_name` / `firstName`,
   `family_name` / `lastName`) ;
2. cherche l'utilisateur par `sub` et donne l'autorité `ROLE_<role>` (`USER`, `MODERATOR` ou `ADMIN`) ;
3. à défaut d'utilisateur, donne `ROLE_USER`.

Le principal de la requête reste le `Jwt`. Un controller qui a besoin de l'utilisateur le retrouve par
`jwt.getSubject()` (comme `MeController`). `@AuthenticationPrincipal Users` ne fonctionne pas avec ce principal (voir
[../tech-debt.md](../tech-debt.md)).

## Rôles et routes

Règles de `SecurityConfig`, dans l'ordre :

| Route                                        | Accès                                    |
| -------------------------------------------- | ---------------------------------------- |
| `OPTIONS /**`                                | public (pré-requêtes CORS)               |
| `GET /api/v1/ping`                           | public                                   |
| `POST /api/v1/kicker/matches/public`         | public (protégé par un code d'accès)     |
| `POST /api/internal/identity-users`          | public (protégé par un secret partagé)   |
| `GET /api/v1/kicker/**`, `GET /api/v1/players/**` | public                              |
| tout le reste                                | authentifié                              |

Les restrictions par rôle sont posées sur la méthode ou la classe du controller avec `@PreAuthorize`
(`@EnableMethodSecurity`) :

- `ADMIN` : gestion des comptes (`/api/v1/users`), codes d'accès, suppression de match ou de joueur, recalcul de
  l'ELO, changement de rôle ;
- `ADMIN` ou `MODERATOR` : création de joueur, création d'invitation, liste des joueurs sans compte
  (`GET /api/v1/players/unlinked`, seul `GET` réservé sous une route publique).

Le détail par endpoint est dans [api.md](api.md).

## Provisioning et invitations

- **Provisioning** : quand un compte est créé côté identity server, celui-ci appelle
  `POST /api/internal/identity-users` avec l'en-tête `X-Identity-Provisioning-Secret`. Le controller délègue à
  `IdentityProvisioningService` : le secret est comparé en temps constant (`MessageDigest.isEqual`), un secret faux
  ou absent donne `401` (`InvalidProvisioningSecretException`). Le corps, un `record`, n'est validé qu'ensuite, par le
  service (`ConstraintViolationException`, `400`) : sans le secret, un appelant n'apprend rien des champs attendus. Hubscore crée ou
  met à jour l'utilisateur (`identity_user_id`, e-mail) et, si un `playerId` est fourni, le relie à ce joueur. En
  production, nginx répond `404` à tout `/api/internal/` venu d'Internet : l'identity server appelle l'API par le
  réseau Docker.
- **Invitation** : `POST /api/v1/admin/invitation` (`{ playerId }`) refuse un joueur déjà lié à un compte (`409`),
  puis appelle `POST <identity.internal-url>/api/internal/invitations` avec le même secret et le client
  `identity.identity-client-id`. La réponse (jeton, URL d'inscription) est renvoyée telle quelle au front.

Le secret est partagé avec l'identity server ; chaque backend peut avoir le sien. `identity.provisioning-secret`
(`BACKEND_PROVISIONING_SECRET`) est obligatoire et fait au moins 32 caractères : sinon l'API refuse de démarrer, avec
un message qui ne contient pas la valeur.

## CORS

Le CORS est déclaré **une seule fois**, dans `SecurityConfig.corsConfigurationSource`, appliqué par Spring Security
(`.cors(...)`) avant l'authentification :

- origines : `hubscore.cors.allowed-origins` (`CorsProperties`) ;
- méthodes : `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS` ; en-têtes : `Authorization` et `Content-Type`
  (ceux qu'envoie kicker-app) ; credentials autorisés ;
- `maxAge` d'une heure : le navigateur garde la réponse d'une pré-requête (`Access-Control-Max-Age: 3600`), ce qui
  économise une requête `OPTIONS` par appel.

Une pré-requête d'une origine absente de la liste reçoit `403`. Il n'y a plus de CORS côté Spring MVC
(`WebMvcConfigurer`) : une règle ajoutée là ne s'appliquerait qu'après les filtres de sécurité.

## Derrière nginx : HTTPS, HSTS et IP du client

En production, l'API est derrière le nginx de `vps-infra`, qui termine le HTTPS.

- **HSTS** : posé par nginx seul. Spring Security ne l'envoie pas (`httpStrictTransportSecurity` désactivé) : il
  enverrait son propre en-tête (1 an, `includeSubDomains`) dès qu'il voit la requête en HTTPS, ce qui empêcherait de
  monter la durée par paliers.
- **IP et schéma du client** : `server.forward-headers-strategy: native` (`config/application.example.yml` en local,
  variable `SERVER_FORWARD_HEADERS_STRATEGY` du `compose.yml` de `vps-infra` en production) active le
  `RemoteIpValve` de Tomcat. `request.getRemoteAddr()` (log d'un code d'accès refusé) et `request.isSecure()`
  reprennent alors `X-Forwarded-For` et `X-Forwarded-Proto`. Le valve ne fait confiance qu'aux proxys des réseaux
  privés et locaux (`internalProxies` par défaut : `10/8`, `172.16/12`, `192.168/16`, `127/8`…) : un client qui
  joint l'API directement depuis Internet ne peut pas forger son IP. nginx, lui, écrase `X-Forwarded-For` par l'IP
  qu'il voit : l'API ne reçoit jamais une valeur forgée par le client.
- **Limitation de débit, plafond de corps, route interne fermée** : règles nginx du bloc `api.hubscore`, voir
  [l'ADR 0010](../decisions/0010-limitation-debit-proxy-nginx.md). L'application n'a pas de limiteur.
