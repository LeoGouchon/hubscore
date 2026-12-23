# Persona QA : Match en direct

## Ce que je retiens

À jour du tour 2. **Q…** renvoie à la réponse qui tranche. Les points marqués _(défaut)_ découlent du glossaire, d'une
convention ou de l'existant.

### Règles métier et cas limites

**Fin et score**

- Le score se déduit des événements : but avec buteur, but sans buteur, but contre son camp (compté pour l'équipe
  adverse). S'il diffère du score envoyé, dans un sens ou dans l'autre : `400` (Q11, Q12).
- Un match en direct finit à 10 contre 0 à 9 : ni score négatif, ni 10-10, ni 11 (Q5, Q9). Il compte donc 10 à 19 buts.
- Le but qui donne 10 à une équipe est le dernier événement : tout but ou échange après lui est refusé (Q9).
- Une liste vide, ou qui s'arrête avant 10, est refusée : une partie abandonnée n'est pas enregistrée (Q9).
- Une action annulée n'est jamais envoyée : le serveur n'en sait rien (Q8).

**Buteur**

- Un but avec buteur désigne un joueur de l'équipe qui marque ; un but contre son camp désigne un joueur de l'équipe
  adverse à celle qui gagne le but. Un joueur hors du match est refusé (Q6).
- Un but sans buteur désigne seulement l'équipe qui marque. Il est accepté à tout moment, y compris en premier ou en
  dixième but, sans limite de nombre : un match entier sans buteur reste valide _(défaut)_ (Q12).
- « Sans buteur » et « contre son camp » s'excluent : un but contre son camp a toujours un fautif _(défaut)_ (Q6).

**Bonus de départ** (Q16)

- L'API ne connaît pas de bonus. S'il y en a un, il se note par des buts sans buteur, que rien ne distingue des autres.
- Conséquence : plusieurs buts sans buteur de suite, au même moment et dès le temps 0, sont acceptés.

**Postes et 1 contre 1** (Q3, Q7)

- En 2 contre 2, l'attaquant de départ de chaque équipe est obligatoire et fait partie de cette équipe.
- En 1 contre 1, il n'y a ni poste ni échange : un attaquant de départ ou un échange envoyé est refusé, pas ignoré.
- Un échange avant le premier but, deux échanges de suite et des échanges des deux équipes au même moment sont acceptés
  _(défaut)_.
- Un joueur inconnu est toujours refusé. Un 2 contre 2 dont les deux seconds joueurs sont inconnus ne devient pas un
  1 contre 1.

**Moments** (Q15)

- La date du match est celle de la réception, même pour un envoi tardif qui tombe dans la saison suivante.
- Les moments sont des temps écoulés depuis le début, jamais négatifs ni décroissants ; deux événements peuvent avoir le
  même. L'ordre de la liste fait foi.
- Le dernier événement a lieu 2 heures au plus après le début : 2 h 00 min 00 s pile est accepté, tout dépassement est
  refusé (Q18).

**Taille** (Q18)

- 50 événements au plus, buts et échanges confondus : 50 est accepté, 51 est refusé. Un match à 10-9 laisse donc 31
  échanges. Une partie qui dépasse une des deux limites ne garde que son score, par la saisie classique.

**Double envoi** (Q13)

- Même identifiant et même contenu : `200` avec le match existant ; un seul match, un seul effet sur l'ELO et les
  succès. Vrai aussi pour deux envois simultanés : un `201` et un `200`.
- Un envoi refusé ne consomme pas l'identifiant : corrigé et renvoyé avec le même, il crée le match _(défaut)_.
- Identifiant absent : `400`.
- Match supprimé par un admin puis renvoyé : l'identifiant a disparu avec le match, un nouveau match est créé
  _(défaut)_.
- « Même contenu » : mêmes joueurs aux mêmes places, même score, mêmes attaquants de départ, mêmes événements dans le même
  ordre, aux mêmes moments. La mise en forme du JSON ne compte pas _(défaut)_.
- Le compte ne compte pas : un renvoi identique par un autre compte donne `200`, et l'auteur reste celui du premier
  envoi (Q17).
- Même identifiant, contenu différent, même d'un seul buteur ou d'un seul moment : `409`, rien ne change (Q17).
- Un contenu invalide donne `400`, même si l'identifiant est déjà utilisé _(défaut)_.

**Existant**

- Sans `live` (absent ou `null`), la saisie classique ne change pas : pas d'identifiant, pas de protection contre le
  double envoi, mêmes contrôles de score qu'aujourd'hui. Ses écarts vont dans la dette, pas dans cette feature.
- La saisie par code refuse tout `live`, même vide, par un `400` : rien n'est enregistré et le code ne compte pas
  d'usage de plus. L'ignorer en silence ferait perdre le détail (Q4, Q11).
- Supprimer un match supprime son détail et recalcule l'ELO. Un recalcul de l'ELO ne touche pas au détail (Q10).

### États et erreurs

- **Succès** : `201`, en-tête `Location` et même corps que la saisie classique ; match, détail et ELO enregistrés
  ensemble.
- **Déjà enregistré** : `200`, même corps, sans rien écrire.
- **Vide** : un match sans détail n'a aucune ligne dans les nouvelles tables. L'API ne montre pas la différence (Q14).
- **Erreur** : au format commun, et rien n'est enregistré, même en partie :
    - `400` : chaque entrée invalide ci-dessus, avec un message en anglais qui dit quelle règle est violée ;
    - `401` : sans jeton valide ;
    - `409` : identifiant déjà utilisé avec un contenu différent ;
    - échec pendant l'écriture (détail ou ELO) : tout est annulé, et le même envoi peut être refait.
- Aucun `403` : tout rôle connecté peut enregistrer (Q4). Un compte connecté inconnu de hubscore aussi, sans auteur,
  comme aujourd'hui.

### Tests

- **Unitaires** : chaque règle, avec un cas accepté et un cas refusé. Frontières : 9-9 puis 10-9 ; 10-0 ; score envoyé
  différent d'un but ; événement après le dixième but ; dixième but contre son camp ; dixième but sans buteur ; poste du
  buteur et du fautif avant et après un échange ; moments égaux et décroissants ; 50 et 51 événements ;
  2 heures pile et juste au-delà ; 1 contre 1 avec et sans poste ; renvoi différent par le score, un joueur, un buteur ou
  un moment.
- **MockMvc** : `201`, `200` au renvoi, `409`, `400` de validation (dont un événement invalide dans la liste), `401` sans jeton,
  `400` pour `live` sur la route par code, saisie classique sans `live`.
- **PostgreSQL (Testcontainers)** : migration sur une base qui contient déjà des matchs ; écriture relue en SQL ;
  suppression en cascade ; contraintes des nouvelles tables ; deux envois simultanés, identiques puis
  différents ; annulation complète si l'ELO
  échoue.
- **Non-régression** : les tests existants de la création classique et par code gardent leurs attentes.

### Critères d'acceptation

Aucune route ne renvoie le détail (Q14) : il se prouve par une lecture SQL, dans les tests PostgreSQL et dans la base
locale. « Base locale » suppose `make dev` sur une base recréée par `make rebuild`, qui efface les données locales :
accord de l'utilisateur à demander au moment de la vérification.

- [ ] Un 2 contre 2 avec un échange par équipe, un but contre son camp et un but sans buteur est enregistré : `201`, et
      la base contient chaque événement dans l'ordre, avec joueur, poste et moment justes : prouvé par test PostgreSQL,
      puis appel réel et lecture SQL ; moyens : Docker, base locale, jeton `USER` de seed.
- [ ] Un 1 contre 1 est enregistré sans aucun poste ; avec un poste ou un échange, il est refusé : prouvé par tests
      unitaires et appel réel ; moyens : base locale, jeton `USER` de seed.
- [ ] Chaque entrée invalide listée donne un `400` et n'ajoute aucune ligne : prouvé par tests, puis comptage SQL avant
      et après un appel réel pour un score incohérent, un joueur hors du match et un événement après le dixième but ;
      moyens : base locale, jeton `USER` de seed.
- [ ] Sans jeton, l'envoi donne `401` : prouvé par test MockMvc et appel réel ; moyens : aucun.
- [ ] `live` sur la route par code donne `400`, sans match créé ni usage compté ; le même corps sans `live` donne `201` :
      prouvé par tests et appel réel ; moyens : base locale, code d'accès créé avec le jeton `ADMIN` de seed.
- [ ] Le même match envoyé deux fois, à la suite puis en même temps, donne un seul match et un seul effet sur l'ELO ; la
      seconde réponse est `200` avec le même identifiant de match : prouvé par test PostgreSQL et deux appels réels ;
      moyens : Docker, base locale, jeton `USER` de seed.
- [ ] Le même match renvoyé par un autre compte donne `200` et garde son auteur : prouvé par test, puis appel réel et
      lecture SQL de l'auteur ; moyens : base locale, jetons `USER` et `ADMIN` de seed.
- [ ] Le même identifiant avec un buteur différent donne `409` ; le match, son détail et l'ELO ne changent pas : prouvé
      par test PostgreSQL, puis appel réel et lecture SQL avant et après ; moyens : Docker, base locale, jeton `USER` de
      seed.
- [ ] 50 événements et 2 heures pile sont acceptés ; 51 événements, ou un dépassement de 2 heures, donnent `400` sans
      aucune ligne ajoutée : prouvé par tests et appels réels ; moyens : base locale, jeton `USER` de seed.
- [ ] Un match qui commence par trois buts sans buteur au temps 0 est enregistré avec le bon score : prouvé par test ;
      moyens : aucun.
- [ ] À joueurs, score et historique égaux, un match en direct donne le même ELO qu'une saisie classique : prouvé par
      test ; moyens : aucun.
- [ ] Un admin supprime un match en direct : `204`, plus aucune ligne de détail, ELO recalculé ; un recalcul de l'ELO
      seul laisse le détail intact : prouvé par test PostgreSQL et appel réel ; moyens : Docker, base locale, jeton
      `ADMIN` de seed.
- [ ] Le plus gros match accepté (50 événements) pèse moins de 16 Ko : prouvé par la taille du corps envoyé lors de l'appel
      réel ; moyens : aucun de plus.
- [ ] Aucune réponse de l'API (création, liste, match par identifiant) ne contient le détail : prouvé par tests MockMvc
      et appels réels ; moyens : base locale.
- [ ] La création classique, la création par code et la lecture des anciens matchs gardent le même contrat : prouvé par
      les tests existants et un appel réel de chaque ; moyens : base locale, jeton et code d'accès locaux.
- [ ] La suite complète passe, tests PostgreSQL non ignorés : prouvé par la commande de tests du profil ; moyens :
      Docker.

La saisie au téléphone (annulation, confirmation, copie locale, renvoi après coupure) n'est pas prouvable dans ce dépôt :
elle relève de kicker-app. Ici, un match type est rejoué par appels HTTP.

## Faits trouvés

Chemins relatifs à `src/main/java/com/leogouchon/hubscore/`, sauf indication contraire.

- Un match n'est accepté que si un score vaut 10, mais l'autre n'est pas borné : 10-10, 10-11 et 10 à −30 passent
  (`kicker_match_service/entity/KickerMatches.java:108`). En partie noté dans `docs/tech-debt.md` (P3,
  `KickerMatchRequestDTO`).
- Si les **deux** seconds joueurs sont inconnus, le match est enregistré en 1 contre 1 sans erreur : un joueur
  introuvable est traité comme absent (`kicker_match_service/service/impl/KickerMatchServiceDefault.java:70-83`,
  `player_service/service/impl/PlayerServiceDefault.java:68-71`). Le 1 contre 1 étant permis en direct (Q3), le contrôle
  y est nécessaire. Absent de `docs/tech-debt.md` : **à y ajouter** pour la saisie classique.
- Les deux routes de création partagent le même corps de match (`kicker_match_service/dto/PublicKickerMatchRequestDTO.java`),
  et aucune configuration ne refuse un champ inconnu (aucun réglage Jackson dans `config/` ni dans le code ; Spring Boot
  les ignore par défaut). Le refus de `live` sur la route par code ne vient donc pas tout seul.
- Aucune protection contre le double envoi aujourd'hui (`KickerMatchServiceDefault.java:98-110`). Les créations
  passent déjà l'une après l'autre sous un verrou de table (`:98`) : deux envois simultanés peuvent être départagés.
- La date d'un match est celle de sa création par le serveur (`KickerMatches.java:85`).
- Un jeton valide sans compte hubscore crée un match sans auteur
  (`kicker_match_service/controller/KickerMatchController.java:108`), déjà testé.
- La suppression est réservée à `ADMIN` (`KickerMatchController.java`, `deleteMatch`) ; les tables d'ELO suivent en
  cascade (`src/main/resources/db/migration/V12__update_foreign_keys_for_kicker_match_cascade.sql`).
- Une entrée refusée par un invariant donne déjà un `400` (`common/config/GlobalExceptionHandler.java:162`).
- Le seed de dev est en `V9999` : sur une base locale qui l'a chargé, la nouvelle migration est ignorée. Il faut
  repartir d'une base vide avec `make rebuild` (`docs/getting-started.md`, Données de dev).
- Le contexte de test H2 crée le schéma depuis les entités, sans Flyway (`src/test/resources/application-test.yml:9`) :
  seuls les tests PostgreSQL prouvent la migration, ses contraintes et la cascade.
- Le proxy refuse un corps de plus de 16 Ko (`specs/public-api-protection/1-brief.md`) : un envoi de 50
  événements doit rester dessous, ce qui se mesure sur le plus gros match accepté.

## Questions ouvertes

- Aucune.
