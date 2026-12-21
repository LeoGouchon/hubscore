# Rapport de vérification : protection des API publiques

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : hubscore `origin/dev...4073706` ; `vps-infra` `origin/main...27eaa34`
  (`feat/hubscore-api-protection`)

## Verdict

Prêt après la checklist ci-dessous. Tout ce qui se vérifie en local est prouvé, y compris les droits avec de vrais
jetons (comptes de seed de l'identity server local, à la demande de l'utilisateur). Restent : kicker-app dans le
navigateur, puis le déploiement et les vérifications en production.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (Docker démarré, avant les corrections) | `BUILD SUCCESS`, 300 tests, 0 échec, 0 erreur, 0 ignoré (Testcontainers lancés) |
| `./mvnw -B test` (après `075c990`) | `BUILD SUCCESS`, 301 tests, 0 échec, 0 erreur, 0 ignoré |
| `./mvnw -B test` (après `41c683a`, constats 3 à 5) | `BUILD SUCCESS`, 306 tests, 0 échec, 0 erreur, 0 ignoré ; sur l'API reconstruite : `teamId=abc` → `400` sans la saisie, `teamId=undefined` → `200` (inchangé) |
| `vps-infra/local/hubscore/check.sh` (banc nginx devant `make dev`) | 12 `PASS`, `All checks passed`, code de sortie 0 |

## Critères d'acceptation

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| `429` au-delà de la rafale globale (JSON, `Retry-After: 1`, CORS), `200` après 1 s | `check.sh` 2 (deux `PASS`) ; en production : checklist | ok en local, production à faire |
| Rafale d'`OPTIONS` jamais refusée | `check.sh` 3 : 60 `OPTIONS` en parallèle, 60 `200` | ok |
| Pré-requêtes avec `Access-Control-Max-Age: 3600` | `SecurityConfigTests` ; `curl -X OPTIONS` sur `make dev` (`Origin: http://localhost:5173`) → `200`, `Max-Age: 3600` ; origine inconnue → `403` | ok |
| `429` avec `Retry-After: 6` sur la saisie par code, `GET` toujours accepté, `POST` de nouveau accepté après 6 s | `check.sh` 4 (trois `PASS`) | ok |
| `413` au-delà de 16 Ko, 16 Ko accepté | `check.sh` 5 (16 385 octets → `413` JSON + CORS ; 16 384 → pas `413`) | ok |
| `429` et `413` lisibles depuis une autre origine | `check.sh` 2 et 5 ; `curl -H "Origin: https://babyfoot.leogouchon.com"` sur le banc : le `429` porte `Access-Control-Allow-Origin: *`, `Access-Control-Expose-Headers: Retry-After`, `Content-Type: application/json` | ok |
| `/api/internal/**` → `404` à travers nginx | `check.sh` 6 ; en production : checklist | ok en local, production à faire |
| Provisioning toujours fonctionnel pour hubscore et squash | API : `IdentityProvisioningControllerTests`, `IdentityProvisioningServiceDefaultTests` ; `curl` sans en-tête ou avec un mauvais secret → `401` `"Invalid provisioning secret"` | non vérifié : production (checklist) |
| HSTS `max-age=300` et version masquée sur `api.hubscore` seulement | `check.sh` 7 ; l'API seule n'envoie pas de HSTS (`curl` avec `X-Forwarded-Proto: https`, `SecurityConfigTests`) | ok en local, production à faire |
| Blocs squash et auth inchangés | revue du diff `vps-infra` (sous-agent) : seul le bloc `api.hubscore` change dans `api.conf` | ok à la relecture, connexions en checklist |
| Vraie IP du client dans l'API | à travers le banc : `Rejected access code (reason=unknown) from 172.24.0.1`, l'hôte vu par nginx (nginx : `172.24.0.2`) ; un `X-Forwarded-For: 6.6.6.6` forgé est ignoré ; le code saisi n'est pas dans le log. En production : grâce à `27eaa34` (voir la revue) | ok en local, production à faire |
| Code invalide et code inactif : même statut et même message | `KickerMatchControllerTests` ; `curl` sur `make dev` : `NOPE1234` et `DISABLED` (révoqué) → `401` `"Invalid access code"` ; logs `reason=unknown` / `reason=inactive` | ok |
| Code de moins de 6 caractères → `400`, anciens codes plus courts acceptés | `KickerMatchAccessCodeControllerTests`, `KickerMatchAccessCodeServiceDefaultTests` ; | `curl` avec un jeton `ADMIN` : `ABCDE` → `400` `errors.code`, `length: 5` → `400` `errors.length`, `VERIF6` → `201` ; codes plus courts : test unitaire | ok |
| `/players/unlinked` : `401`, `403`, `200` | `PlayerControllerV1Tests` (4 cas) ; `curl` : sans jeton → `401`, jeton invalide → `401`, `USER` → `403`, `MODERATOR` → `200`, `ADMIN` → `200` | ok |
| Entrée hors bornes → `400`, erreur inattendue → `500` sans message interne | tests MockMvc ; `curl` : `size=51`, 21 `playerIds`, index `groups[100000]`, score absent → `400` ; `teamId` valide (bug existant) → `500` `"Unexpected error"` sans détail | ok |
| Démarrage refusé sur un secret faible, comparaison en temps constant | `IdentityProvisioningPropertiesTests` (dont l'`ApplicationContextRunner`), `MessageDigest.isEqual` dans `IdentityProvisioningServiceDefault` | ok |
| Usage normal de kicker-app jamais refusé | à travers le banc, avec un jeton : 5 rechargements de l'accueil connecté enchaînés (4 pré-requêtes et 4 `GET` en parallèle chacun : `/me`, `/kicker/stats/global`, `/kicker/matches`, `/players`) → 40 `200`, aucun `429` | ok en simulation ; navigateur et production en checklist |
| Suite verte, contrats inchangés sous les seuils | `./mvnw -B test` → 301 tests, `BUILD SUCCESS` ; `GET /kicker/matches` sans filtre → `200` ; saisie par code valide → `201` + `Location` | ok |

**Règles métier et états** : réponses identiques sous les seuils (tests existants verts) ; `Retry-After: 6` quand la
zone globale refuse une saisie par code (point de vigilance 5) : accepté et documenté dans le README du banc. Chaque
tâche de logique a son test. Les tests des tâches 11, 12 et du correctif de vérification échouaient avant le
correctif.

## Revue de code

Sous-agent indépendant sur les deux diffs. Aucun bug bloquant. Chaque constat a été vérifié dans le code ou par `curl`.

- **Corrigés** (constats 1 et 2 pendant la vérification, puis 3 à 5 à la demande de l'utilisateur) :
    - **1. Échec de conversion renvoyé tel quel** (`GlobalExceptionHandler`) : `GET /kicker/matches?operator=XYZ`
      répondait avec le nom de la classe Java et la valeur saisie (ADR 0006). Désormais `"Invalid value"`. Test
      `should_return_400_without_class_name_or_value_when_filter_value_cannot_be_converted`, en échec avant le
      correctif ; `curl` sur l'API reconstruite → `{"errors":{"operator":"Invalid value"}}`. Commit `075c990`
      `fix(errors): never echo binding failures in validation errors`.
    - **2. Vraie IP non activée en production** : `server.forward-headers-strategy` n'était ajouté qu'au
      `application.yml.example`, alors que le vrai fichier n'est pas versionné sur le VPS. La variable
      `SERVER_FORWARD_HEADERS_STRATEGY: native` est ajoutée au `compose.yml` de `vps-infra` (YAML vérifié avec `yq`).
      Commit `vps-infra` `27eaa34` `fix(compose): read the forwarded client ip in the hubscore api`.
    - **3. Messages internes en `400`** : `GET /players?teamId=abc` (route publique) renvoyait
      `"Invalid UUID string: abc"` ; c'est maintenant `"Invalid value for parameter 'teamId'"`, toujours en `400`
      (`"undefined"` et `"null"` restent ignorés, comme avant). `EloCalculatorDefault` (« Missing elo for player … »)
      lève `IllegalStateException`, donc `500` au lieu de `400` ; ses appelants n'attrapent que `RuntimeException`.
      Test `should_throw_without_rejected_value_when_team_id_is_not_a_uuid`, qui échouait avant la correction.
      Commit `54e67fd`.
    - **4. Setters dans le provisioning** : `Users(email, identityUserId)`, `changeEmail`, `linkPlayer` et
      `Players.rename` (un nom `null` garde l'actuel, comme avant) ; le service n'appelle plus de setter. Tests des
      deux entités ; tests du provisioning inchangés et verts. Commit `47e28b9`.
    - **5. Test `size=51` sur `GET /players`** : ajouté (`400`, `errors.size`). Commit `51ec4bf`.
- **Non traités** : aucun. Décision de l'utilisateur : corriger les trois s'ils sont simples et sans régression.
- **Doc corrigée** (constat 6) : la ligne de dette du filtre `teamId` indiquait `400` ; c'est un `500`, confirmé
  par `curl`.
- **Points de vigilance du plan** : 1 ok (test et `curl`), 2 ok sur `/kicker/matches` (test et `curl`), sur `/players`
  par le même mécanisme, sans test (constat 5), 3 ok (test ; kicker-app n'envoie qu'`Authorization` et
  `Content-Type`), 4 ok (test unitaire), 5 confirmé et documenté. Le `Validator` du provisioning est bien le bean de
  Spring Boot (contexte complet chargé par `HubscoreApplicationTests`).

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| `make dev` (`docker compose up -d --build`), `GET /api/v1/ping` | `pong` ; image reconstruite après `075c990` |
| Endpoints publics (`curl`) | voir le tableau des critères : pré-requêtes, bornes, codes d'accès, `404` joueur inconnu, JSON mal formé → `400`, saisie valide → `201` |
| Endpoints protégés sans jeton | `GET /players/unlinked` → `401` ; `POST /api/v1/admin/kicker-match-codes` → `401` ; provisioning sans en-tête ou avec un mauvais secret → `401` |
| Endpoints protégés avec jeton | jetons obtenus par le flux PKCE de l'identity server local (`admin@gmail.com`, `user@gmail.com`, comptes de seed) ; `ADMIN` : `/me` → `200`, `unlinked` → `200`, codes → `400` / `201` ; `USER` : `unlinked` → `403`, création de code → `403`, `/kicker/matches` → `200` ; `MODERATOR` (rôle de `user@gmail.com` passé à `MODERATOR` le temps du test, puis remis à `USER`) : `unlinked` → `200`, création de code → `403` |
| Base | migrations jusqu'à `V23` (plus le seed `V9999`) appliquées, `success = t` ; match de test écrit par la saisie par code |
| Banc nginx | `check.sh` : 12 `PASS` ; CORS du `429` et IP du client vérifiés à la main |

**Données de test créées en local** (base de `make dev` de ce worktree) : un match John contre Jessica (10-6), saisi
avec le code `PUBLIC` (`57f839cd-ee9e-4d5d-a9c9-4e7b5515a1f1`) ; un code d'accès `VERIF6`. Le rôle de
`user@gmail.com` est revenu à `USER`. L'identity server local a été démarré (`docker compose up -d` dans
`identity-server`).

**À noter** : en local, une requête avec `Origin: https://babyfoot.leogouchon.com` reçoit `403` de l'API, car cette
origine n'est autorisée que dans la configuration de production. C'est attendu : seuls les refus de nginx portent
`*`.

## À faire par l'utilisateur

- [ ] **kicker-app dans le navigateur** (à travers le banc `http://localhost:8088`, puis en production) : naviguer
  vite, recharger l'accueil 5 fois connecté, saisir un match par code → aucun `429` ; l'onglet Réseau montre au plus 3
  à 4 requêtes par page et seulement `Authorization` et `Content-Type` dans les pré-requêtes ; la page Invite
  fonctionne pour un admin. Les droits par rôle sont déjà prouvés par `curl` avec de vrais jetons.
- [ ] **Déploiement**, dans l'ordre (à porter dans la description de la PR) :
    1. lire sur le VPS la configuration de provisioning de squash ;
    2. poser un `BACKEND_PROVISIONING_SECRET` d'au moins 32 caractères (la même valeur dans l'entrée hubscore de
       l'identity server) **avant** de déployer l'API ;
    3. faire pointer le provisioning hubscore de l'identity server sur
       `http://hubscore-backend:8080/api/internal/identity-users` ;
    4. déployer `vps-infra` (snippets nginx, `compose.yml` avec `SERVER_FORWARD_HEADERS_STRATEGY`), `nginx -t` sur le
       VPS, puis rechargement.
- [ ] **Après le déploiement** : une boucle d'au moins 50 `GET` en parallèle → `429` conforme ;
  `curl https://api.hubscore.leogouchon.com/api/internal/identity-users` → `404` ; `curl -I` → HSTS `max-age=300` et
  `Server: nginx` sans version, aucun HSTS sur `api.squash` ni `api.auth` ; une ligne `Rejected access code` avec
  ton IP publique dans les logs ; une invitation de test, l'inscription, la ligne dans `users`, puis la suppression du
  compte de test ; une connexion à kicker-app et à squash.
- [ ] **HSTS par paliers** : après un `certbot renew --dry-run` réussi, passer à 1 jour, puis à 1 an.
- [ ] **Décider** pour le filtre avancé des matchs jamais lié (préfixe `filter.`, décision de la tâche 4) : feature
  `fix/` dédiée, avec kicker-app. Même question pour les routes d'écriture `users` et `players` ouvertes à tout
  utilisateur connecté (point 4 de la première revue). Les deux sont déjà en P1 dans `docs/tech-debt.md`.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** : P1 verrou de table et recalcul complet sous ce verrou, qui bloquent les saisies
  (point 3 de la première revue).
- **Corrigé dans `docs/tech-debt.md`** : le filtre `teamId` échoue en `500` (confirmé), et non en `400`.
- **Retiré de `docs/tech-debt.md`** : « Vérification par rôle manuelle faute de jeton de test en local » (outillage),
  réglé par `scripts/dev-token.sh` (commit `41c683a`), limité à un identity server local (`localhost` ou
  `127.0.0.1`, commit `4073706`).
- **Déjà présent** : routes d'écriture `users` et `players` (point 4 de la première revue), filtre avancé jamais lié.
- **Doc mise à jour** : `docs/conventions/api-design.md` (`"Invalid value"` pour un échec de conversion) ;
  `docs/architecture/security.md` (en production, la vraie IP vient de la variable du `compose.yml` de `vps-infra`) ;
  `docs/getting-started.md` (jeton de test avec `scripts/dev-token.sh` et les comptes de seed) ; profil
  `.claude/workflow.md` (vérification en conditions réelles : jetons des comptes de seed au lieu de la checklist).
  Étape « Documenter » contrôlée contre le diff : `api.md`, `security.md`, `getting-started.md`, ADR 0010 et son
  sommaire, conventions ; glossaire inchangé, comme prévu. Aucun fichier de `docs/` ne dépasse 200 lignes (le plus
  long, `api-design.md`, en fait 165). Aucun `shortcut:` dans le diff.
