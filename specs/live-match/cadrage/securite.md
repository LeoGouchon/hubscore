# Persona Sécurité : Match en direct

## Ce que je retiens

À jour du tour 2. Chaque point tranché cite sa question ; _(défaut)_ marque ce qui découle de l'existant ou d'une
convention.

### Rôles et accès (Q4 b, Q11, Q14 a)

| Rôle                         | Voit                                                   | Peut faire                                             | Est refusé                                                                       |
| ---------------------------- | ------------------------------------------------------ | ------------------------------------------------------ | -------------------------------------------------------------------------------- |
| Anonyme                      | Les matchs et leur score, sans le détail du direct     | Rien de plus                                           | Enregistrer un match en direct (`401`)                                           |
| Anonyme avec un code d'accès | Idem                                                   | Enregistrer un match par son score final, comme avant  | Joindre le détail d'un direct à une saisie par code (`400`, rien n'est enregistré) |
| `USER`, `MODERATOR`          | Idem                                                   | Enregistrer un match en direct, même sans y jouer      | Supprimer un match (`403`, inchangé)                                             |
| `ADMIN`                      | Idem                                                   | Idem, et supprimer un match avec son détail            | -                                                                                |

- Aucune nouvelle route, publique ou non, et aucun nouveau secret.
- Sur la route par code, le détail est **refusé**, pas ignoré : sinon le match serait créé sans son détail, sans que
  personne ne le sache (Q11).
- Un jeton valide sans compte hubscore peut enregistrer un match en direct, qui reste alors sans auteur, comme pour la
  saisie classique (Q4 b, _défaut_).
- L'auteur est déduit du jeton, jamais du corps de la requête _(défaut)_.

### Exposition (Q14 a)

- Aucune réponse de l'API ne contient le détail (buteurs, postes, temps, identifiant d'envoi) : ni la lecture publique
  d'un match ou de la liste, ni la réponse à la création, ni celle d'un renvoi. Cela vaut pour tous les rôles.
- Les messages d'erreur ne recopient ni les valeurs reçues ni un détail interne _(défaut)_.
- Les logs ne contiennent ni nom de joueur ni corps de requête _(défaut)_.

### Entrées non fiables

- **Le serveur ne fait pas confiance au téléphone** : les événements doivent redonner le score envoyé, sinon `400`
  (Q11, Q12).
- Un buteur, un fautif (but contre son camp) ou un attaquant de départ est un joueur du match, dans la bonne équipe ;
  sinon `400`.
- Un but **sans buteur** est permis et compte pour une équipe (Q12 b). Il n'ouvre pas de triche nouvelle : la saisie
  classique laisse déjà déclarer n'importe quel score. L'API n'a aucune notion de bonus : rien ne distingue un but sans
  buteur utilisé comme bonus d'un autre (Q16). Un but contre son camp a toujours un fautif (Q6 a).
- En 1 contre 1, un poste ou un échange de postes est refusé (`400`) (Q3 a).
- La date du match est celle du serveur : aucune date envoyée par le téléphone ne la remplace. Les temps écoulés sont
  indicatifs, positifs et croissants (deux événements peuvent partager le même temps), sinon `400` (Q15 a).
- **50 événements au plus** (buts et échanges confondus) et **2 heures au plus** ; au-delà, `400` et rien n'est
  enregistré (Q18). Avec 19 buts au maximum, il reste au moins 31 échanges de postes. Une partie qui dépasse ces limites
  ne peut être enregistrée que par son score final, sans détail : kicker-app doit les connaître pour prévenir pendant la
  partie, et non à l'envoi.

### Double envoi (Q13 a)

- L'identifiant d'envoi est obligatoire avec le détail et a le format d'un UUID ; il doit être tiré au hasard par le
  téléphone.
- Il ne donne **aucun droit** : le jeton est exigé au renvoi comme au premier envoi.
- **Contenu identique** : le match existant est renvoyé, quel que soit le compte connecté, et rien ne change : ni score,
  ni auteur (celui du premier envoi), ni date, ni ELO (Q17 a).
- **Contenu différent** (joueurs, score, postes de départ ou événements) : `409`, le match enregistré ne change pas
  (Q17 a). Le message dit que ce match est déjà enregistré avec un autre contenu, sans donner ce contenu. Seul un admin
  peut supprimer le match pour le corriger.
- Deux envois simultanés du même identifiant ne créent qu'un match.

### Session qui expire pendant la partie (conséquence de Q2 a et Q4 b)

- Un envoi refusé en `401` n'enregistre rien et peut être rejoué avec le même identifiant après reconnexion.
- Besoin côté kicker-app : garder la partie sur le téléphone jusqu'à la confirmation du serveur, y compris pendant une
  déconnexion, et demander la connexion **avant** le coup d'envoi.

### Critères d'acceptation proposés

- [ ] Sans jeton, un match en direct est refusé en `401` et rien n'est enregistré : prouvé par test MockMvc et appel
      réel ; moyens : aucun.
- [ ] Une saisie par code valide avec le détail d'un direct est refusée en `400`, sans match ni usage du code compté ;
      sans détail, elle fonctionne comme avant : prouvé par test MockMvc et appel réel ; moyens : un code d'accès local.
- [ ] Un `USER` qui ne joue pas dans le match peut l'enregistrer : prouvé par test MockMvc et appel réel ; moyens :
      jeton d'un compte de seed `USER`.
- [ ] Ni la création, ni le renvoi, ni la lecture d'un match en direct ne renvoient le détail : prouvé par test MockMvc
      et appel réel ; moyens : jeton d'un compte de seed.
- [ ] Un buteur hors du match, un temps décroissant ou négatif, un 51e événement ou une durée de plus de 2 heures donnent
      `400` sans rien enregistrer ; 50 événements et 2 heures tout juste passent : prouvé par tests ; moyens : aucun.
- [ ] Un renvoi identique depuis un autre compte redonne le même match, auteur inchangé en base ; un renvoi au contenu
      différent donne `409` ; dans les deux cas, ni match ni ELO en plus : prouvé par test et appels réels ; moyens :
      jetons de deux comptes de seed.

### Hors périmètre

- Lire le détail d'un match en direct : la visibilité se décidera avec les statistiques (Q14 a). Attention alors : un
  `GET` ajouté sous les routes des matchs ou des joueurs est public par défaut.
- Match en direct par code d'accès (Q4 b), suivi à distance et WebSocket (Q2 a).
- Contrôle du score de la saisie classique : déjà en dette.

## Faits trouvés

Chemins Java relatifs à `src/main/java/com/leogouchon/hubscore/`.

- Tout `GET` sous `/api/v1/kicker/**` est public ; seul `POST /api/v1/kicker/matches/public` est ouvert en écriture de
  match sans jeton, `POST /api/v1/kicker/matches` est authentifié (`common/config/SecurityConfig.java:101-113`).
- Tout utilisateur connecté peut créer un match, sans être l'un des joueurs ; un jeton valide sans compte hubscore crée
  un match sans auteur (`kicker_match_service/controller/KickerMatchController.java`, `createMatch`).
- **La saisie par code réutilise le corps de la saisie connectée** : `PublicKickerMatchRequestDTO.match` est un
  `KickerMatchRequestDTO`. Un champ `live` ajouté à ce dernier serait donc aussi accepté sur la route publique, sauf
  refus explicite ; et s'il n'y est pas déclaré, il serait ignoré en silence : aucun réglage Jackson du dépôt ne refuse
  les champs inconnus (`kicker_match_service/dto/PublicKickerMatchRequestDTO.java`).
- La réponse d'un match ne contient ni l'auteur ni de détail
  (`kicker_match_service/dto/KickerMatchResponseDTO.java`).
- Aucune protection contre un double envoi aujourd'hui (`kicker_match_service/service/impl/KickerMatchServiceDefault.java`,
  `createMatch`).
- La date d'un match est celle du serveur (`kicker_match_service/entity/KickerMatches.java`, constructeur), prise sous
  un verrou pour que l'ELO suive l'ordre chronologique (`KickerMatchServiceDefault.createMatch`).
- Un message d'`IllegalArgumentException` est renvoyé tel quel au client : il doit être écrit pour lui, sans valeur
  reçue. Un conflit en base donne un `409` générique (`common/config/GlobalExceptionHandler.java`).
- Le contrôle du score de la saisie classique se limite à « l'un des deux vaut 10 » (`KickerMatches.isFinished`) ; en
  partie noté dans `docs/tech-debt.md` (P3, `KickerMatchRequestDTO`).
- Seul un `ADMIN` supprime un match ; aucune modification n'existe (`KickerMatchController.deleteMatch`).
- La route connectée n'a que la limite globale de nginx, 10 requêtes par seconde et par IP
  (`docs/decisions/0010-limitation-debit-proxy-nginx.md`), et le corps est plafonné à 16 Ko, `413` au-delà
  (`specs/public-api-protection/2-plan.md:359`). À environ 100 octets par événement (estimation), 50 événements font
  environ 5 Ko. Configuration réelle de production non vérifiée (hors du dépôt).
- kicker-app renouvelle le jeton seul (`src/auth/client.ts`, `automaticSilentRenew`) et rejoue une requête refusée en
  `401` ; si le renouvellement échoue, il déconnecte et redirige (`src/auth/http.ts`) : une partie gardée seulement en
  mémoire serait perdue. Lu sur la copie locale, peut-être en retard sur `origin/dev`.

## Questions ouvertes

Aucune.
