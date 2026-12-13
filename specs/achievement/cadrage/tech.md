# Persona Tech : Succès

## Ce que je retiens

### Solution retenue (angle tech)

- Tranché (brief validé, ADR 0008 complété au tour 1) : catalogue de succès dans le code ; niveaux obtenus et
  **valeur actuelle** enregistrés en base par joueur et par succès, mis à jour à chaque évaluation ; un endpoint public
  de lecture par joueur qui renvoie tout le catalogue sans rien recalculer.
- **Un seul point d'entrée** pour toute écriture de match (convention de la façade, tour 1 Q3) : dans cette branche, la
  création d'un match passe par la façade du recalcul de l'ELO, comme la suppression et le recalcul. La façade est le
  seul endroit qui déclenche ELO global, ELO saisonnier, succès et rafraîchissement de la vue. La dette P2
  correspondante est soldée.
- Déclencheurs de l'évaluation :
    - **après chaque match enregistré** (connecté ou par code d'accès, même chemin) : les joueurs du match, une fois le
      match et son ELO validés ;
    - **après chaque correction** (suppression d'un match, recalcul de l'ELO par un admin ou au démarrage en dev) :
      **tous les joueurs**, comme au rattrapage, **dans la même transaction** que la correction (tour 1 Q2, Q4) ;
    - **fin de saison** : une **tâche planifiée toutes les heures** (tour 1 Q6), la première du projet. Chaque passage
      réévalue le podium de la dernière saison terminée : valeur et niveaux de ses joueurs classés (tour 2 Q12). Il
      n'ajoute aucune donnée, et le relancer ne change rien. Le podium est daté de la frontière de saison, pas de
      l'heure du passage ;
    - **au déploiement** : le rattrapage complet tourne à chaque démarrage de l'API (déployer = redémarrer le
      conteneur unique du VPS).

### Données et contrats

- **Endpoint** `GET /api/v1/kicker/players/{playerId}/achievements` : à créer, contrat convenu dans le brief. kicker-app
  n'a encore aucun code pour les succès : pas de rupture. Public sans rien changer à la sécurité (tout `GET` sous
  `/api/v1/kicker/**` l'est déjà).
- Réponse : un tableau complet, non paginé. Ce n'est pas un écart à la règle de pagination : le catalogue grandit par
  déploiement, pas avec les données.
- **Contrats existants inchangés** : création de match (connecté ou par code), suppression et recalcul de l'ELO
  gardent leur corps et leurs statuts. Seule leur durée augmente : une correction réévalue tous les joueurs. Un échec
  des succès après l'enregistrement d'un match ne change pas la réponse de la création (`201`).
- **Seul changement visible sur l'existant** (tour 1 Q11) : un paramètre mal typé (UUID mal formé, sur tout
  endpoint) renvoie un `400` au format commun avec un message générique, sans nom de classe ni valeur saisie. Le
  statut ne change pas, seul le texte change.
- **Lu** : les matchs (joueurs, équipes, scores, date), l'ELO global après chaque match, et l'ELO saisonnier pour le
  classement des saisons terminées.
- **Écrit** : de nouvelles tables **génériques**, sans colonne propre à un succès : les niveaux obtenus avec leur
  date, et la valeur actuelle par joueur et par succès (nulle pour le Sommet d'ELO avant le 10e match). Un nouveau
  succès n'exige aucune migration. Les dates d'obtention sont stockées comme des instants avec fuseau (convention) et
  renvoyées en ISO 8601 UTC. Elles dérivent des dates de match, écrites sans fuseau dans celui de la JVM (UTC en
  Docker).
- **Données existantes** : rien à migrer ; les tables naissent vides et le premier rattrapage les remplit.
- **Effets** : aucun sur l'ELO, les classements, les statistiques ni sur la vue matérialisée (non modifiée). Les
  succès ne lisent pas la vue : le podium a sa propre règle de classement de saison (au moins 10 matchs dans la
  saison, dernier ELO saisonnier, ex æquo au même rang). Un test PostgreSQL la compare au classement affiché (tour 1
  Q4).

### Règles techniques et cas limites

- Évaluer un joueur, c'est recalculer ses succès sur tout son historique et aligner la base : ajouter, retirer ou
  redater des niveaux, et mettre à jour la valeur actuelle. Une évaluation ratée se corrige donc à la prochaine
  évaluation de ce joueur.
- **Correction** : tout ou rien. Si la réévaluation échoue, la suppression ou le recalcul est annulé ; l'admin reçoit
  une erreur et réessaie (tour 1 Q4).
- **Après un match** : le match et son ELO sont validés d'abord, puis l'évaluation tourne dans sa propre transaction.
  Son échec est journalisé et la création répond quand même `201`. L'écart se répare au prochain déclenchement qui
  touche le joueur : son prochain match, une correction ou le prochain démarrage (tour 1 Q8). L'évaluation après un
  match reste limitée à ses joueurs (ADR 0008) : elle ne touche jamais aux podiums.
- **Podium manqué** (échec d'un passage de la tâche horaire) : l'échec est journalisé, et le podium se répare au
  passage horaire suivant, ou à une correction ou au prochain démarrage (tour 2 Q12, qui remplace pour les podiums la
  formulation de Q8).
- **Rattrapage au démarrage** : son échec est journalisé, l'API démarre quand même (tour 1 Q7).
- Les écritures de succès ne se mélangent ni entre elles ni avec une correction : elles attendent la fin d'un
  recalcul en cours, comme les écritures de match aujourd'hui.
- La saison en cours et la frontière de saison suivent le calcul de saison existant, comme le classement affiché :
  fuseau de la JVM, aujourd'hui UTC. La saison en cours se lit sur l'horloge injectée, pour permettre les tests à
  horloge fixée (tour 1 Q9).

### États et erreurs (angle tech)

- Joueur inconnu : `404` levé par une exception nommée, au format commun (convention), pas par l'exception générique
  de JPA.
- Identifiant mal formé : `400` au format commun, message générique (tour 1 Q11).

### Décisions

- Tranchées avant cette reprise : celles du brief validé et de l'ADR 0008.
- Tour 1 :
    - Q3 : création par la façade, dette P2 soldée ;
    - Q2 : tous les joueurs réévalués après une correction ;
    - Q4 : réévaluation dans la transaction de la correction, podium calculé sans la vue ;
    - Q5 : valeur actuelle stockée, ADR 0008 complété ;
    - Q6 : tâche planifiée horaire pour la fin de saison ;
    - Q7 : rattrapage non bloquant ;
    - Q8 : échecs non bloquants, réparés au prochain déclenchement ;
    - Q11 : message générique pour un paramètre mal typé.
- Tour 2 :
    - Q12 : chaque passage horaire réévalue le podium de la dernière saison terminée, sans donnée ajoutée ; un podium
      manqué se répare au passage suivant. La « vérification légère » évoquée au tour 1 ne vaut plus.
- Rangement : la convention range un nouveau concept dans le domaine qui possède ses données. Les succès dérivent
  des matchs de kicker et l'endpoint est sous `/kicker` : ils vont dans le domaine des matchs de kicker. Dans un
  domaine à part, ils devraient lire matchs et ELO par les services de ce domaine, qui les appellerait en retour.
- Documentation à mettre à jour dans la même PR, du fait du tour 1 :
    - retirer la dette P2 « création hors façade » et les « État » qui la citent (conventions de persistance et de
      structure, architecture ELO) ;
    - retirer la mention de `@EnableScheduling` sans tâche de la dette P3 : la tâche existe désormais ;
    - réduire la dette P2 des erreurs de Spring MVC, en partie traitée (paramètre mal typé).

## Faits trouvés

- La création d'un match appelle elle-même l'ELO global, l'ELO saisonnier et le rafraîchissement de la vue, sans
  passer par la façade (`src/main/java/com/leogouchon/hubscore/kicker_match_service/service/impl/KickerMatchServiceDefault.java:121-123`).
  L'écart est listé en dette P2 (`docs/tech-debt.md`, ligne « La création d'un match appelle encore… »). La
  convention veut une façade unique pour toute écriture de match (`docs/conventions/persistence.md`, section
  « Données dérivées » ; `docs/conventions/project-structure.md`, « Plusieurs implémentations »).
- La création par code d'accès appelle la création connectée, dans la même transaction
  (`.../KickerMatchServiceDefault.java:130-144`) : il n'y a qu'un chemin de création.
- La suppression verrouille, supprime, `flush`, puis appelle la façade de recalcul dans la même transaction
  (`.../KickerMatchServiceDefault.java:149-160`). Le recalcul admin passe par la même façade (`:164`).
- La façade verrouille `kicker_matches`, lit tous les matchs, appelle chaque `KickerEloService.recalculateAll`, puis
  rafraîchit la vue après commit (`.../service/impl/KickerEloRecalculationServiceDefault.java:29-33`). Elle ne sait
  traiter qu'un recalcul complet : il lui faudra un point d'entrée pour un match créé. Chaque implémentation efface sa
  table et réinsère tout (`.../GlobalKickerEloService.java:125-144`, `.../SeasonalKickerEloService.java:137-162`) :
  rien ne dit quels joueurs ont vu leur ELO changer.
- Le nom `KickerEloRecalculationService` est cité par les conventions et l'ADR 0004 comme la façade cible : si le plan
  le renomme (la façade ne fera plus seulement l'ELO), ces documents suivent.
- Le verrou du recalcul est `LOCK TABLE kicker_matches IN SHARE ROW EXCLUSIVE MODE`
  (`.../repository/KickerMatchRepository.java:158-161`) : il bloque aussi les `INSERT` de match concurrents.
- Le rafraîchissement de la vue est enregistré en `afterCommit` (`.../PlayerMatchFactsViewServiceDefault.java:17-29`).
  Selon le comportement de Spring, une exception levée dans `afterCommit` remonte à l'appelant alors que le commit est
  fait. Un accès aux données à ce moment participe encore à la transaction d'origine, sauf en `REQUIRES_NEW`. Une
  évaluation après commit doit donc attraper ses erreurs et ouvrir sa propre transaction (`REQUIRES_NEW`, avec la
  raison en commentaire, convention). Sinon, le client reçoit une erreur pour un match bien enregistré. Le
  rafraîchissement actuel de la vue a déjà ce défaut.
- Le classement de saison affiché lit la vue matérialisée. Il découpe la saison par `EXTRACT(YEAR/QUARTER)` sur la date
  du match et classe par `RANK()` sur le dernier ELO saisonnier, à partir de 10 matchs
  (`.../repository/KickerEloSeasonalRepository.java:108-177`). Les ex æquo ont le même rang et la place suivante est
  sautée, comme le dit le brief. La vue n'est à jour qu'après le commit d'une écriture.
- `KickerSeason.of` découpe la saison dans le fuseau de la JVM (`.../service/KickerSeason.java:8-11`). C'est
  cohérent avec l'`EXTRACT` sur une colonne `TIMESTAMP` sans fuseau (`V3`, `kicker_matches.created_at`). La date de
  match est posée par `System.currentTimeMillis()` (`.../entity/KickerMatches.java:85`).
- Aucun fuseau n'est configuré : ni dans le `Dockerfile`, ni dans `docker-compose.yml`, ni dans le `compose.yml` de
  production (`c:\Users\leogo\orca\workspaces\vps-infra\main\compose.yml:2-14`, `.env` non lu). La JVM tourne donc
  en UTC, ce qui place la frontière de saison à 0 h UTC comme le dit le brief. Le `Clock` injecté est `systemUTC`
  (`.../common/config/ClockConfig.java:13`), mais la date courante des saisons utilise `LocalDate.now()`
  (`.../KickerStatServiceDefault.java:178-179`).
- Production : un seul conteneur backend, en `restart: unless-stopped` (`vps-infra/main/compose.yml:2-5`). La tâche
  horaire n'y tourne qu'une fois par passage.
- `@EnableScheduling` est actif sans aucune tâche (`src/main/java/com/leogouchon/hubscore/HubscoreApplication.java:14`).
  La dette P3 propose de le supprimer (`docs/tech-debt.md:71`) : la tâche horaire lui donne un usage.
- Seul le profil `dev` agit au démarrage : recalcul de l'ELO sur `ApplicationReadyEvent`
  (`.../kicker_common/dev_tools/DevBootstrapRunner.java:29-32`). En dev, ce recalcul réévaluera déjà tous les joueurs
  (tour 1 Q2), en plus du rattrapage.
- Un UUID mal formé dans le chemin lève `MethodArgumentTypeMismatchException` (une `RuntimeException`), traduite en
  `400` avec son message brut par `GlobalExceptionHandler.handleRuntimeException`
  (`.../common/config/GlobalExceptionHandler.java:39-45`). Les routes de `KickerMatchController` et
  `KickerStatsController` mettent une regex dans le chemin, ce qui donne un `404` au lieu du `400` du brief.
- Aucune exception `PlayerNotFoundException` n'existe : les deux seules exceptions nommées concernent les codes
  d'accès (`.../kicker_match_service/exception/`). `EntityNotFoundException` est traduite en `404`
  (`GlobalExceptionHandler.java:55-61`).
- Sécurité : `GET /api/v1/kicker/**` est public (`.../common/config/SecurityConfig.java:105-108`).
- Joueur supprimé : `kicker_matches` référence `players` sans `ON DELETE CASCADE`
  (`V3__add_kicker_matches_table.sql:12-15`, `V4`). Un joueur avec des matchs ne peut donc pas être supprimé : le brief
  tient.
- Migrations : la plus haute est `V20__remove_squash_tables.sql`, identique sur `origin/dev` ; la prochaine sera
  `V21`. Le seed de dev est en `V9999` : une base locale qui l'a chargé doit être reconstruite (dette P2).
- Aucun réglage Jackson d'inclusion (`config/application.example.yml`) : les `null` de `currentValue` et
  `unlockedAt` sortent bien dans le JSON, comme dans le contrat.
- kicker-app (`c:\Users\leogo\orca\workspaces\kicker-app\glossary-align` et `claude-workflow-plugin`) : aucun type ni
  hook pour les succès dans `src/types/` et `src/hooks/useApiEndPoint/`.
- Des tests existent déjà sur la création et la suppression de match (`src/test/.../KickerMatchServiceDefaultTests.java`,
  `KickerMatchServiceDefaultPublicCreateTests.java`, `KickerMatchServiceDefaultEloRecalculationTests.java`,
  `KickerEloRecalculationServiceDefaultTests.java`) : le passage de la création par la façade est couvert.
- **Podium et stockage décidé** : un podium ne crée pas toujours un niveau. Un 4e titre fait passer la valeur de 3 à 4
  sans franchir de seuil (seuils 1, 2, 3, 5, 8), et une saison sans joueur classé n'a aucun podium. Rien de ce qui est
  stocké ne dit donc si une saison a « déjà son podium ». La vérification évoquée par le PO au tour 1
  (`specs/achievement/cadrage/tours.md:141`) n'avait pas de donnée sur laquelle s'appuyer : tranché au tour 2 Q12 par
  une réévaluation à chaque passage.
- **Réparation d'un podium manqué** : la réponse au tour 1 Q8 disait « pour un podium, le prochain match enregistré »
  (`specs/achievement/cadrage/tours.md:165`), contre l'ADR 0008, qui limite l'évaluation après un match à ses joueurs
  (`docs/decisions/0008-succes.md:41`). Le tour 2 Q12 corrige ce point : « réparé au passage horaire suivant ».

## Questions ouvertes

- aucune
