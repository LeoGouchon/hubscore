# Persona Sécurité : chance de victoire par l'écart de buts

## Ce que je retiens

### Rôles et accès

Rien ne change dans les droits : la feature remplace le calcul d'un champ de lectures publiques existantes. La chance
est calculée lors d'une écriture de match et stockée ; la lecture ne fait que la lire (Q6, Q7).

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | la chance de victoire de chaque match de l'historique (liste et détail), comme aujourd'hui | lire | toute écriture (`401`) |
| Porteur d'un code d'accès | idem | créer un match par code (existant), ce qui calcule la chance de ce match | le reste des écritures (`401`) |
| `USER`, `MODERATOR` | idem | créer un match (existant), idem | suppression d'un match, recalcul de l'ELO (`403` attendu, `400` aujourd'hui : dette connue) |
| `ADMIN` | idem | supprimer un match, lancer le recalcul de l'ELO (existants), ce qui recalcule toutes les chances | rien |

- Aucune nouvelle route, aucun nouveau paramètre de requête, aucune nouvelle action réservée. Toutes les chances sont
  recalculées à chaque démarrage, sans route ni action d'admin (Q14, Q17) ; un échec est journalisé (côté serveur
  uniquement) sans empêcher le démarrage. Si la planification ajoute malgré tout
  une route (recalcul des seules chances par exemple), elle est réservée à `ADMIN` par `@PreAuthorize`, avec ses
  tests `401` sans jeton et `403` pour un `USER`.
- Les paramètres du modèle sont des constantes du code (Q8) : ni secret, ni configuration, ni entrée utilisateur.

### Données exposées

- Seule la chance de victoire (deux nombres par match, bornés entre 1 % et 99 %) est publiée. La **force** d'un
  joueur reste interne : l'exposer serait une autre feature, hors périmètre.
- Les entrées du modèle (équipes, scores, dates des matchs) sont déjà publiques. Aucune donnée de compte (e-mail,
  rôle) n'est lue.
- La force d'un joueur à moins de 10 matchs compte sans seuil (Q5, écart accepté) : pas de fuite, puisque le masquage
  de l'ELO avant le 10e match est une règle d'affichage, pas une protection (l'ELO masqué se reconstruit déjà depuis
  l'API publique).

### Disponibilité

- Une lecture publique ne déclenche aucun calcul de chance : elle lit la table. Le calcul n'a lieu qu'après une
  écriture de match, qui exige un jeton, un code d'accès ou le rôle `ADMIN`, ou au démarrage.

### Entrées non fiables

- Le score n'est pas validé à la saisie (aucune contrainte, pas même `@NotNull` : dette connue), y compris sur la
  route publique par code d'accès. Le plafond de l'écart à 20 buts (Q13) protège le modèle d'un score absurde ; il
  s'applique à l'écart signé calculé sans débordement d'entier, puisque toute valeur `int` peut arriver.

### Scripts et données d'analyse

- Les scripts versionnés (Q9) lisent l'API publique sans jeton. L'URL de production figure déjà dans le dépôt
  (workflow de déploiement) : la versionner n'expose rien de nouveau.
- Les données téléchargées (identifiants de joueurs, scores, dates, sans noms) restent hors du dépôt : le script les
  écrit hors du dépôt ou dans un dossier ignoré par Git, pour qu'un `git add` ne les embarque pas.
- Aucune donnée de production dans le dépôt, ni en test (Q12 bis a) : le test compare le calcul Java au script sur des
  matchs inventés ; le rejeu des vrais matchs se fait une fois, pendant Vérifier, depuis l'API publique.

### États et erreurs

- Aucune nouvelle erreur côté client. Un échec du calcul n'expose aucun détail interne (message d'exception, valeurs
  intermédiaires) : `500` générique. Point de vigilance : aujourd'hui une `RuntimeException` sort en `400` avec son
  message brut (dette P1) ; le calcul ne doit pas lever d'exception sur des données valides.

### Tests (angle droits)

- Liste et détail de l'historique : `200` sans jeton, avec la chance de victoire.
- Suppression et recalcul de l'ELO, qui recalculent les chances, restent `ADMIN` (test `401` sans jeton).

### Critères d'acceptation (angle sécurité)

- [ ] `GET /api/v1/kicker/matches` et `GET /api/v1/kicker/matches/{id}` répondent `200` sans jeton avec
  `winChanceTeamA` / `winChanceTeamB` : prouvé par test MockMvc et `curl` en `make dev` ; moyens : aucun.
- [ ] Aucune route ajoutée à `permitAll`, aucune action réservée nouvelle ou alors `ADMIN` avec ses tests : prouvé
  par relecture du diff (`SecurityConfig`, controllers) ; moyens : aucun.
- [ ] Une lecture de l'historique ne calcule aucune chance : prouvé par test unitaire du service de lecture (le
  service de calcul n'est pas appelé) ; moyens : aucun.
- [ ] Aucune donnée de production ajoutée au dépôt (scripts d'analyse, fixtures de test) : prouvé par relecture du
  diff ; moyens : aucun.

## Faits trouvés

- Tout `GET /api/v1/kicker/**` est public (`src/main/java/com/leogouchon/hubscore/common/config/SecurityConfig.java:105`).
- Liste des matchs : `page`, `size` (1 à 50), `playerIds`, `filter`, `date`, `dateOrder`, sans authentification
  (`kicker_match_service/controller/KickerMatchController.java:61`).
- Suppression et recalcul de l'ELO : `@PreAuthorize("hasRole('ADMIN')")` (`KickerMatchController.java:138`, `:149`).
- Création par code d'accès : route publique (`SecurityConfig.java:103`, `KickerMatchController.java:128`).
- Scores sans aucune contrainte de validation (`kicker_match_service/dto/KickerMatchRequestDTO.java:24`).
- La chance actuelle est recalculée à chaque lecture, à partir des ELO avant match stockés
  (`kicker_match_service/service/impl/KickerMatchServiceDefault.java:227`, `:294`) ; ELO non visible remplacé par
  1500 (`KickerMatchServiceDefault.java:426`).
- Visibilité : au moins 10 matchs avant ce match (`kicker_match_service/repository/KickerEloRepository.java:87`).
- Le gain d'ELO de chaque équipe (`eloWinTeamA` / `eloWinTeamB`) est publié pour tous les matchs, sans filtre de
  visibilité (`KickerMatchServiceDefault.java:184`, `:237` ; `kicker_match_service/dto/KickerMatchResponseDTO.java:28`) :
  l'ELO « masqué » se déduit des matchs publics.
- Aucune limite de débit ni cache dans le dépôt (recherche `rate limit`, `bucket4j`, `@Cacheable`, `@EnableCaching`).
- Le script de téléchargement de l'analyse appelle l'API publique de production sans jeton et écrit
  `data/matches.json` dans son propre dossier (`fetch.mjs`, dossier temporaire de l'analyse) ; l'URL de production
  est déjà dans `.github/workflows/composeAndDeploy.yml:48`.
- Une `RuntimeException` inattendue sort en `400` avec son message brut (`docs/tech-debt.md`, P1).

## Questions ouvertes

- aucune
