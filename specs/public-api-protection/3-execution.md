# Journal d'exécution : protection des API publiques

- **Statut** : à valider (cycle des statuts : `specs/README.md`)
- **Plan** : [2-plan.md](2-plan.md)

## Tâches

Une ligne par tâche, ajoutée quand la tâche est faite. Une tâche absente n'est pas faite.

- **Tâche 1** : faite. Commit `fix(errors): raise named exceptions for missing players and users`. Vérification :
  `./mvnw -B test` ok (254 tests, 0 échec). `UserServiceDefaultTests` existait : complété au lieu d'être créé.
- **Tâche 2** : faite. Commit `fix(errors): return a generic 500 for unexpected errors`. Vérification :
  `./mvnw -B test` ok (260 tests, 0 échec). Aucun test existant n'a changé de statut ni de message.
- **Tâche 3** : faite. Commit `feat(kicker): harden access code checks`. Vérification : `./mvnw -B test` ok
  (266 tests, 0 échec). Aucun autre log n'écrit le code saisi.
- **Tâche 4** : faite. Commit `feat(kicker): bound match filter lists`. Vérification : `./mvnw -B test` ok
  (271 tests, 0 échec). Requête sans filtre toujours `200` (point de vigilance 1) ; `@Size` sur `playerIds` évalué
  sans `@Validated` (`400`, pas `500`).
- **Tâche 5** : faite. Commit `feat(players): restrict unlinked players to moderators and admins`. Vérification :
  `./mvnw -B test` ok (276 tests, 0 échec). `401` sans jeton et `403` pour `USER` obtenus sans toucher à `SecurityConfig`.
- **Tâche 6** : faite. Commit `feat(users): harden identity provisioning`. Vérification : `./mvnw -B test` ok
  (293 tests, 0 échec) ; ni `hubscore-secret` ni le secret de test dans la sortie de la suite.
- **Tâche 7** : faite. Commit `feat(security): single CORS config, preflight cache and forwarded client ip`.
  Vérification : `./mvnw -B test` ok (296 tests, 0 échec). Point de vigilance 3 : le CORS de Spring Security couvre ce
  qu'envoie kicker-app (`Authorization`, `Content-Type`, sans credentials).
- **Tâche 8** : faite. Commit `feat(nginx): rate limit and harden the hubscore api` (dépôt `vps-infra`, branche
  `feat/hubscore-api-protection`). Vérification : relecture du diff (seul le bloc `api.hubscore` change dans
  `api.conf`) ; `nginx -t` ok sur les snippets et sur la conf complète avec un certificat jetable.
- **Tâche 9** : faite. Commit `test(nginx): add a local bench for the hubscore api rules` (`vps-infra`). Vérification :
  `./check.sh` → 12 `PASS`, code de sortie 0, devant l'API de `make dev`. IP du client : l'API trace
  `Rejected access code (reason=unknown) from 172.23.0.1`, l'hôte vu par nginx (nginx `172.23.0.2`), et non la
  passerelle de son propre réseau ; un `X-Forwarded-For: 6.6.6.6` forgé est ignoré ; le code n'est pas dans le log.
- **Tâche 10** : faite. Commit `docs: add tech debt for internal routes exposed by nginx` (`vps-infra`). Vérification :
  relecture (noms des blocs `api.squash` et `api.auth` conformes à `api.conf`).
- **Tâche 11** : faite. Commit `fix(kicker): require both scores to create a match`. Vérification : le test
  public échouait avant le correctif (`500`) ; `./mvnw -B test` ok (256 tests, 0 échec, 10 ignorés : Docker arrêté,
  classes Testcontainers non lancées).
- **Tâche 12** : faite. Commit `fix(errors): return 400 for out of bounds request parameters`. Vérification : le
  test échouait avant le correctif (`InvalidPropertyException` → `500`) ; `./mvnw -B test` ok (256 tests, 0 échec).
- **Tâche 13** : faite. Commit `fix(users): check the provisioning secret before the request body`. Vérification :
  `./mvnw -B test` ok (257 tests, 0 échec, 10 ignorés, Docker arrêté).

## Décisions

Chaque écart au plan ou ambiguïté tranchée, au moment où elle est prise :

- **Avant la tâche 1** : branche rebasée sur `origin/dev` (accord de l'utilisateur) pour intégrer `fe08bd8` (#63),
  mergé après la rédaction du plan. Il ajoute `KickerMatchAccessCodeAlreadyExistsException` (`409`, gardée dans le
  handler) et crée déjà `KickerMatchAccessCodeControllerTests` : la tâche 3 complète ce fichier au lieu de le créer.
- **Tâche 2** : le handler `409` trace un `WARN` avec le seul nom de la classe de l'exception ; le message de la base
  peut contenir du SQL et une valeur saisie (un code d'accès en doublon), interdits dans les logs ; coût si faux :
  moins de détail pour diagnostiquer un conflit.
- **Tâche 2** : `handleHandlerMethodValidationException` remonte les champs d'un objet `@Valid` (`ParameterErrors`)
  plutôt que le nom du paramètre, pour garder le même format `errors` qu'un corps validé (tâches 3 et 4) ; coût si
  faux : clés d'`errors` différentes de celles attendues par le plan.
- **Tâche 2** : à surveiller en vérification : `IllegalArgumentException` renvoie son message tel quel (prévu par le
  plan) ; une exception de bibliothèque ou `EloCalculatorDefault` (« Missing elo for player <id> ») ferait sortir son
  texte en `400`.
- **Tâche 3** : pas de `should_return_403_when_user_creates_code` ; `should_forbid_code_creation_when_user_is_not_admin`
  (#63) couvre déjà `ROLE_USER` → `403` sans appel au service ; coût si faux : seulement le nom de test du plan.
- **Tâche 3** : les bornes posées par #63 (`code` ≥ 4, `length` ≥ 4) passent à 6, comme le veut le brief ; le motif
  alphanumérique et la longueur par défaut (8) ne changent pas. Le cas « code inconnu » est couvert par le test
  existant `should_return_unauthorized_when_public_access_code_is_invalid`.
- **Tâche 4** : bug existant découvert, **à remonter à l'utilisateur** : `@ModelAttribute("filter")` ne retire pas le
  préfixe `filter.` envoyé par kicker-app (`constructComplexPlayerFilter`) ; le filtre avancé n'a donc jamais filtré.
  La liaison n'est pas corrigée (elle changerait les réponses de kicker-app sous les seuils, contraire au brief) ; les
  bornes s'appliquent aux noms effectivement liés et vaudront le jour où la liaison sera corrigée ; ligne P1 ajoutée
  à `docs/tech-debt.md`. Coût si faux : l'utilisateur peut vouloir corriger la liaison dans une feature dédiée.
- **Tâche 4** : test ajouté hors plan, `should_pass_filter_groups_to_service_when_filter_is_within_bounds` (un filtre
  conforme arrive lié au service malgré le `@Valid`).
- **Tâche 5** : `docs/architecture/security.md` mis à jour en plus d'`api.md` (liste des restrictions par rôle) ; son
  paragraphe obsolète « un refus `@PreAuthorize` sort en `400` » est laissé à la tâche 7, qui réécrit ce fichier.
- **Tâche 6** : `@ConfigurationProperties("identity")` gardé tel que prévu : aucune autre classe de propriétés
  `identity` n'existait ; `SecurityConfig` et `InvitationService` lisent toujours `identity.*` par `@Value` (dette
  existante, hors périmètre). Coût si faux : un futur record `identity` devra fusionner avec celui-ci.
- **Tâche 6** : `KickerMatchSpecificationsTest` passé au profil `test` (`spring.config.location=classpath:/`, comme
  `KickerMatchRepositoryTests`) : il ne démarrait plus sans secret valide ; les deux mentions de dette qui le visaient
  sont retirées (`testing.md`, `tech-debt.md`).
- **Tâche 6** : `toString()` du record des propriétés masque le secret (hors plan), pour qu'il ne sorte jamais dans
  un log.
- **Tâche 6** : à noter pour la tâche 7 : `docs/conventions/code-style.md` et `docs/tech-debt.md` citent encore
  `IdentityProvisioningController` parmi les lecteurs de `identity.*` par `@Value`. Le `make dev` local demandera un
  `BACKEND_PROVISIONING_SECRET` d'au moins 32 caractères dans `.env` (ce worktree n'a pas encore de `.env`).
- **Tâche 7** : `forward-headers-strategy: native` seulement dans `config/application.example.yml`, pas dans
  `application-test.yml` (le valve Tomcat ne joue pas sous MockMvc).
- **Tâche 7** : doc rendue fausse par les tâches 1 à 6 corrigée hors de la liste du plan : `overview.md` (gestion des
  erreurs, CORS), `project-structure.md`, `testing.md`, `code-style.md`, sommaire `architecture/README.md`, et deux
  lignes de dette (`try/catch` réduit à `MeController`, tests de controller manquants). Coût si faux : lignes à
  rétablir en relecture.
- **Tâche 8** : la ligne de journal ne part pas dans le commit du code : celui-ci est dans `vps-infra`, le journal dans
  hubscore (commit `docs(specs): log task 8 for public-api-protection`).
- **Tâche 8** : `error_page 413 @hubscore_413` répété dans les deux `location` qui proxifient : comme `add_header`,
  `error_page` n'est hérité que si le niveau n'en définit aucun, et l'`error_page 429` masquerait le `413` JSON.
- **Tâche 8** : les `proxy_set_header` sont posés une fois au niveau `server` du snippet (hérités par les deux
  `location`), au lieu d'être dupliqués. Le `404` de `/api/internal/` n'a pas d'en-tête CORS (non demandé).
- **Tâche 8** : `vps-infra` n'a pas de `.gitattributes` ; les snippets sont stockés en LF (`core.autocrlf=true`).
- **Tâche 9** : rafales envoyées par un seul `curl -Z --parallel-max N` (curl ≥ 7.66) au lieu de processus en
  arrière-plan : sous Git Bash, le lancement des processus laissait la zone se recharger (aucun `429`).
- **Tâche 9** : `.gitattributes` ajouté à `vps-infra` (`*.sh text eol=lf`) pour que `check.sh` reste exécutable par
  bash après un checkout Windows ; bit exécutable enregistré (`100755`).
- **Tâche 9** : la vérification du corps (16 385 / 16 384 octets) vise `/api/v1/kicker/matches` et non la saisie par
  code, pour que la zone stricte ne réponde pas `429` à la place.
- **Tâche 9** : environnement local, hors dépôt : `make install` a copié `.env` et `config/application.yml` du checkout
  principal. Avec le secret de 21 caractères du `.env`, l'API a bien **refusé de démarrer** (message clair, secret
  absent des logs). Pour le banc, un secret aléatoire de 64 caractères est posé dans le `.env` de ce worktree et
  `server.forward-headers-strategy: native` dans son `config/application.yml` (fichiers ignorés par git). Le
  provisioning local depuis ce worktree ne marche plus tant que l'identity server local garde l'ancien secret.
- **Tâche 10** : écrite dans la conversation, sans sous-agent (un fichier de deux lignes) ; écart au mode d'exécution
  du plan sans effet sur le résultat.

- **Tâches 11 à 13** : ajoutées au plan après un `/code-review` lancé par l'utilisateur avant la validation du
  journal (points 1, 2 et 5 de la revue). Les points 3 (verrou de table et recalcul complet sous ce verrou, code déjà
  sur `dev`) et 4 (`PUT`/`DELETE /users/{id}` et `POST`/`DELETE /players` ouverts à tout utilisateur connecté, bug
  existant) sont hors périmètre : à reporter dans `docs/tech-debt.md` en vérification.
- **Tâche 11** : `@NotNull` seul sur les scores, sans borne de valeur : la règle « un score vaut 10 » n'est pas
  vérifiée aujourd'hui et l'ajouter changerait le contrat avec kicker-app ; coût si faux : un score absurde reste
  accepté.
- **Tâche 12** : le handler `InvalidPropertyException` est global (pas un `@InitBinder` sur un controller) : toute
  liste liée par `@ModelAttribute` est couverte ; coût si faux : une `InvalidPropertyException` d'origine interne
  donnerait `400` au lieu de `500`.
- **Tâche 13** : l'en-tête du secret devient facultatif pour Spring : son absence donne `401` (service) au lieu de
  `400` ; l'identity server envoie toujours l'en-tête, rien ne change pour lui. Le `Validator` injecté est celui de
  Spring Boot (`ValidationAutoConfiguration`) ; non prouvé sur un contexte complet ici (Docker arrêté), à voir en
  vérification.

## Raccourcis

Chaque commentaire `shortcut:` laissé dans le code :

- Aucun.

## Bilan

**Construit** : côté hubscore (7 commits), un handler d'erreurs conforme à l'ADR 0006 (`500` générique, `409`, `404`
nommés), un code d'accès durci (message unique, trace avec l'IP sans le code, 6 caractères minimum), des bornes
d'entrée, `/players/unlinked` réservé, un provisioning durci (service, temps constant, secret ≥ 32 au démarrage), un
CORS unique avec cache des pré-requêtes, HSTS laissé à nginx et la vraie IP du client. Côté `vps-infra` (3 commits),
les limites nginx du bloc `api.hubscore`, les refus JSON, le `404` interne, HSTS, un banc local avec `check.sh`
(12 `PASS`) et la dette. Suite : 296 tests, 0 échec (250 au départ). Après la revue de code (tâches 11 à 13) : scores
obligatoires, index de filtre hors limite en `400`, secret du provisioning vérifié avant le corps ; 3 commits de plus,
suite verte sans Docker (257 lancés, 10 ignorés) : à relancer Docker démarré en vérification.

**À regarder en priorité en vérification** :

1. Le **filtre avancé des matchs jamais lié** (préfixe `filter.`, décision de la tâche 4) : bug existant à présenter à
   l'utilisateur (feature dédiée ou non).
2. Le `GlobalExceptionHandler` réécrit : `IllegalArgumentException` renvoie son message tel quel, `EntityNotFoundException`
   aussi ; toute autre `RuntimeException` non nommée passe en `500` (dont `getDuoStats`).
3. La doc corrigée au-delà du plan par la tâche 7 (`overview.md`, `security.md`, `tech-debt.md`, conventions).
4. Les étapes de déploiement à porter dans la description de la PR (secret ≥ 32 sur le VPS avant l'API, URL de
   provisioning de l'identity server, puis nginx) et les points de la checklist utilisateur (jetons des rôles,
   kicker-app à travers le banc, production).
5. Les points 3 et 4 de la revue de code (verrou de table, routes d'écriture `users` et `players` sans contrôle de
   rôle) à porter dans `docs/tech-debt.md`, et une feature `fix/` dédiée à proposer pour le point 4.
6. Les deux PR : hubscore (`feat/public-api-protection` → `dev`) et `vps-infra` (`feat/hubscore-api-protection` →
   `main`).
