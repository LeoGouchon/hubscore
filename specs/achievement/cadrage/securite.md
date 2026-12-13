# Persona Sécurité : Succès

## Ce que je retiens

### Rôles et accès

| Rôle | Voit | Peut faire (directement ou par effet) | Est refusé |
| ---- | ---- | ------------------------------------- | ---------- |
| Anonyme | les succès de tout joueur | avec un code d'accès actif : enregistrer un match, ce qui évalue les joueurs de ce match, et eux seuls | toute écriture sur les succès ; enregistrer un match sans code valide (`401`, existant) |
| `USER`, `MODERATOR` | les succès de tout joueur | enregistrer un match (même sans y jouer), avec le même effet | supprimer un match, recalculer l'ELO (réservés `ADMIN`, existant) ; toute écriture sur les succès |
| `ADMIN` | les succès de tout joueur | supprimer un match ou recalculer l'ELO, ce qui réévalue **tous** les joueurs dans la même transaction (retrait possible d'un niveau) | attribuer ou retirer un succès à la main (aucun endpoint) |
| Serveur, sans requête | — | tâche planifiée horaire : réévaluation du podium de la dernière saison terminée (ses joueurs classés) ; rattrapage de tout l'historique au démarrage | — |

- **Lecture publique, tranchée** : `GET /api/v1/kicker/players/{playerId}/achievements` est public, sans jeton. Il
  tombe sous la règle existante « tout `GET` sous `/api/v1/kicker/**` est public » : aucune route à ajouter à la
  configuration de sécurité, mais la doc de l'API le marque **public**.
- **Aucune écriture directe** : pas d'endpoint qui attribue ou retire un succès. Les droits sont portés par les
  déclencheurs existants (enregistrer un match, supprimer un match, recalculer l'ELO), tous rassemblés derrière le
  point d'entrée unique des écritures de match (tour 1, Q3) : un match enregistré par compte ou par code d'accès
  déclenche exactement la même évaluation. L'évaluation elle-même est interne et ne vérifie aucun droit.
- **La lecture n'écrit jamais** : aucun déclencheur n'est une lecture. Le `GET` public est en lecture seule et ne lit
  que des valeurs stockées (valeur actuelle et niveaux, tour 1, Q5) : aucun calcul lourd n'est déclenchable par un
  anonyme. Une requête anonyme ne provoque une écriture que par l'enregistrement d'un match avec un code d'accès,
  déjà autorisé aujourd'hui, et son coût reste borné aux joueurs du match.
- **Le travail coûteux est réservé** : la réévaluation de tous les joueurs (tour 1, Q2) n'est déclenchée que par un
  `ADMIN` (suppression, recalcul) ou par le serveur (démarrage). La tâche horaire réévalue à chaque passage le podium
  de la dernière saison terminée (tour 2, Q12) : coût borné aux joueurs classés d'une saison, déclenché par le serveur
  seul, jamais par une requête.

### Données et contrats (exposition)

- **Rien de nouveau n'est exposé** : les succès dérivent de données déjà publiques (matchs et leurs dates,
  statistiques et historique d'ELO du joueur, classements de saison). La réponse ne contient que des codes, des
  compteurs, des seuils et des dates ; `DISTINCT_PARTNERS` donne un nombre, pas la liste des partenaires.
- **Règle de visibilité de l'ELO respectée** : le Sommet d'ELO ignore les 9 premiers matchs et vaut `null` avant le
  10e, comme l'ELO masqué avant 10 matchs ailleurs dans l'API.
- **Aucun secret ni configuration sensible** : la feature n'appelle ni l'identity server ni un service externe.

### États et erreurs (ce qu'une réponse peut révéler)

- `404` pour un joueur inconnu : message générique, sans détail interne.
- `400` pour un identifiant mal formé : message générique au format commun (« Invalid parameter » et le nom du
  paramètre), sans nom de classe ni valeur saisie (tour 1, Q11). Le changement vaut pour tout endpoint à paramètre
  typé ; seul le texte change, pas le statut.
- **Enregistrement d'un match** (par compte ou anonyme par code d'accès) : un échec de l'évaluation n'apparaît jamais
  dans la réponse : `201` et corps inchangés, ni statut d'erreur, ni message, ni détail SQL (tour 1, Q8). L'échec est
  journalisé côté serveur avec les seuls identifiants (joueur, match).
- **Correction par un `ADMIN`** (suppression, recalcul) : un échec de la réévaluation annule toute la correction
  (tour 1, Q4) et l'admin reçoit une erreur. Elle sort aujourd'hui en `400` avec le message brut de l'exception
  (dette P1 existante, déjà vraie pour un échec du recalcul de l'ELO) : l'exposition reste limitée à un `ADMIN`, et
  sa correction est hors périmètre (tour 1, Q11, option c écartée).
- **Tâche horaire et rattrapage au démarrage** : un échec est journalisé, rien n'est renvoyé à personne (tour 1, Q7
  et Q8) ; un podium manqué se répare au passage horaire suivant (tour 2, Q12).

### Risque résiduel accepté

- Tout utilisateur connecté, et tout porteur d'un code d'accès actif (réutilisable, éventuellement sans expiration),
  peut enregistrer des matchs pour n'importe quels joueurs, donc faire obtenir des succès. C'est le modèle de
  confiance existant de l'ELO et des classements ; le brief a tranché que tous les matchs comptent, y compris par
  code d'accès. Le remède est la correction par un `ADMIN` (suppression du match, qui retire les niveaux non mérités)
  et la révocation du code.

### Tests (preuve des droits)

- Le test MockMvc « `200` sans jeton » garde les filtres de sécurité actifs : avec les filtres désactivés, il ne
  prouve rien sur l'accès public.
- Un test MockMvc vérifie que le `400` d'un identifiant mal formé a le message générique, sans nom de classe ni
  valeur saisie.

### Critères d'acceptation (angle sécurité)

- [ ] L'endpoint répond `200` sans jeton : prouvé par un test MockMvc avec la vraie chaîne de sécurité et par `curl`
      en conditions réelles ; moyens : aucun.
- [ ] Un `playerId` mal formé donne `400` avec un message générique, sans nom de classe ni valeur saisie : prouvé par
      un test MockMvc et par `curl` en conditions réelles ; moyens : aucun.
- [ ] Aucun endpoint n'écrit de succès : prouvé par relecture (aucune route d'écriture ajoutée) ; moyens : aucun.
- [ ] Un échec de l'évaluation à l'enregistrement d'un match laisse la réponse `201` inchangée et est journalisé :
      prouvé par un test unitaire du déclencheur ; moyens : aucun.
- [ ] La suppression d'un match par un `ADMIN` réévalue les succès : prouvé par test unitaire, puis en conditions
      réelles par la checklist de l'utilisateur ; moyens : un jeton `ADMIN`.

### Hors périmètre (angle sécurité)

- Limiter qui peut enregistrer un match, ou combien de matchs un code d'accès permet (lutte contre les faux matchs).
- Masquer ses succès (confidentialité par joueur) : les données sources sont déjà publiques.
- Le filet général « inattendu → `500` générique », y compris l'erreur renvoyée à l'admin quand une correction
  échoue, et le `403` d'un refus de `@PreAuthorize` (dette P1 existante, tour 1, Q11).

### Décisions (angle sécurité)

- Lecture publique pour tous, aucune écriture manuelle : déjà tranché (brief, ADR 0008).
- Les droits de correction restent ceux des déclencheurs existants (`ADMIN` pour supprimer un match et recalculer
  l'ELO) : déjà tranché.
- Paramètre mal typé : `400` avec un message générique, ajouté dans cette branche pour tous les endpoints (tour 1,
  Q11) ; l'inattendu en `400` brut reste une dette P1.

## Faits trouvés

Chemins Java relatifs à `src/main/java/com/leogouchon/hubscore/`, sauf mention contraire.

- Tout `GET` sous `/api/v1/kicker/**` et `/api/v1/players/**` est `permitAll` ; le reste est authentifié
  (`common/config/SecurityConfig.java:105-109`). Le nouveau chemin est donc
  public sans modification de la configuration (`docs/conventions/api-design.md:124-127`).
- `POST /api/v1/kicker/matches/public` est `permitAll`, protégé par le code d'accès
  (`SecurityConfig.java:103`, `kicker_match_service/controller/KickerMatchController.java:128-135`).
- Le code d'accès est réutilisable (`usageCount` incrémenté, jamais consommé) et n'expire pas si `expiresAt` est nul
  (`kicker_match_service/entity/KickerMatchAccessCode.java:72-79`).
- La création d'un match ne vérifie pas que le créateur joue le match ; tout utilisateur connecté peut enregistrer un
  match pour n'importe quels joueurs (`KickerMatchController.java:102-117`,
  `kicker_match_service/service/impl/KickerMatchServiceDefault.java:76-126`).
- Suppression d'un match et recalcul de l'ELO : `@PreAuthorize("hasRole('ADMIN')")` (`KickerMatchController.java:137-154`) ;
  la suppression passe par la façade `KickerEloRecalculationService`, dans une seule transaction
  (`KickerMatchServiceDefault.java:147-161`,
  `kicker_match_service/service/impl/KickerEloRecalculationServiceDefault.java:27-34`). Un échec y remonte au
  controller et sort par le handler `RuntimeException` (`400`, message brut), vu seulement par un `ADMIN`.
- `GlobalExceptionHandler` traduit toute `RuntimeException` en `400` avec son message brut, et n'a aucun handler
  dédié aux paramètres mal typés (`common/config/GlobalExceptionHandler.java:39-45`). Un `playerId` mal formé
  (`MethodArgumentTypeMismatchException`, une `RuntimeException`) sort donc en `400` avec le texte de Spring, qui cite
  `java.lang.String`, `java.util.UUID` et renvoie la valeur saisie. Aucun test ne couvre ce cas aujourd'hui.
- La convention interdit tout détail interne (nom de classe, SQL, trace) dans un message d'erreur
  (`docs/conventions/api-design.md:111`) ; l'écart du handler est en dette P1 (`docs/tech-debt.md:23-24`).
- L'ELO avant un match n'est visible qu'à partir de 10 matchs précédents
  (`kicker_match_service/repository/KickerEloRepository.java:37-55`) ; la fiche de statistiques montre tout
  l'historique d'ELO dès 10 matchs (`kicker_match_service/service/impl/KickerStatServiceDefault.java:210-213`).
  Le Sommet d'ELO à partir du 10e match n'expose donc rien de nouveau.
- La fiche de statistiques d'un joueur est publique et renvoie déjà partenaires, adversaires, statistiques par saison
  et historique d'ELO (`KickerStatServiceDefault.java:192-224`, `docs/architecture/api.md:55`).
- Un joueur n'a ni drapeau de visibilité ni notion de profil privé : `id`, `firstname`, `lastname`, teams
  (`player_service/entity/Players.java:21-28`).
- Un joueur qui a des matchs ne peut pas être supprimé : clés étrangères sans cascade de `kicker_matches` vers
  `players` (`src/main/resources/db/migration/V4__migrate_id_to_uuid.sql:209-227`).
- Le seul test de controller désactive les filtres de sécurité
  (`src/test/java/com/leogouchon/hubscore/kicker_match_service/controller/KickerMatchControllerTests.java:36-37`) ;
  la convention exige les filtres actifs pour un test de droit (`docs/conventions/testing.md:83-86`).
  `spring-security-test` est absent du `pom.xml`, ce qui ne gêne pas un test anonyme.
- `@EnableScheduling` est actif sans aucune tâche planifiée (`HubscoreApplication.java:14`) : une tâche de fin de
  saison tournerait sans contexte d'utilisateur, hors de toute requête.

## Questions ouvertes

- aucune
