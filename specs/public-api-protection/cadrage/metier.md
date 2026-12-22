# Persona Métier : protection des API publiques

## Ce que je retiens

### Besoin

Avant la fermeture de toutes les routes, prévue plus tard, l'utilisateur veut mieux protéger ce qui est accessible
sans connexion, sans rien changer pour les collègues qui consultent l'app sans se connecter. Les priorités (Q1) sont,
dans l'ordre :

1. limiter l'exposition des données personnelles des joueurs ;
2. empêcher la saisie abusive de matchs (code d'accès deviné ou divulgué), qui fausserait l'ELO.

### Solution retenue (vue métier)

L'étape est intermédiaire (Q3 a, Q15 a) : on protège sans changer ce qu'un anonyme peut voir ou faire.

- La limitation de débit globale se fait au proxy nginx du VPS (Q6).
- La saisie par code d'accès a sa propre limite au proxy, plus stricte que la limite globale (par exemple 10 saisies
  par minute et par IP, Q23 a) ; aucun compteur dans l'application. Le message est le même pour un code invalide et un
  code inactif, les échecs sont tracés sans le code saisi, et les nouveaux codes ont au moins 6 caractères (Q16 b, hors
  limitation des échecs remplacée par Q23).
- Toute limite dépassée donne un `429` JSON avec `Retry-After` (1 s pour la limite globale, 6 s pour la saisie par
  code, Q39 a), un corps trop gros (> 16 Ko) un `413` JSON (Q28, Q32).
- La route interne de provisioning n'est plus joignable depuis Internet (Q24 a), HSTS est activé (Q25 a).
- La liste des joueurs sans compte est réservée à `ADMIN` / `MODERATOR` (Q9 a).
- Le provisioning est durci (Q17 a) et les listes de joueurs et le code en entrée sont bornés (Q8 a).
- Les erreurs inattendues ne renvoient plus leur message brut.

### Rôles et accès (cible de la feature)

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | Accueil, classements, historique, fiche et stats d'un joueur, duos, matrice de scores, succès (noms en clair, inchangé, Q18 a) | Enregistrer un match avec un code d'accès | Liste des joueurs sans compte (`401`) ; au-delà du débit autorisé ou de la limite de saisie par code (`429`) ; corps > 16 Ko (`413`) |
| `USER` | Idem + `me`, teams | Enregistrer un match sans code, créer un joueur | Liste des joueurs sans compte (`403`), actions `ADMIN` / `MODERATOR` |
| `MODERATOR` | Idem + joueurs sans compte | Idem + invitations | Actions `ADMIN` |
| `ADMIN` | Tout | Codes d'accès (6 caractères minimum pour un nouveau code), suppression de match, recalcul de l'ELO, rôles | — |

### Scénarios

1. En tant qu'anonyme, je veux consulter le classement, l'historique et la fiche d'un joueur sans me connecter, afin de
   suivre les résultats rapidement depuis mon téléphone (Q2 a). Ça ne doit pas casser.
2. En tant que joueur sans compte, je veux enregistrer un match avec un code d'accès, afin que mes matchs comptent.
   C'est une exception durable, qui restera ouverte après la fermeture générale (Q4 a).
3. En tant qu'admin, je veux créer un code d'accès d'au moins 6 caractères, afin qu'il ne puisse pas être deviné.
4. En tant qu'admin ou modérateur, je veux lister les joueurs sans compte pour les inviter. Personne d'autre ne les
   voit.

### Règles métier et cas limites

- Un code inconnu et un code inactif (expiré ou révoqué) donnent la même réponse à l'anonyme.
- Les codes existants de moins de 6 caractères restent valides.
- Les limites se comptent par IP, sur toutes les requêtes (connectées ou non), avec un seuil global large (Q31 a) :
  les utilisateurs se connectent surtout en données mobiles ou depuis des réseaux variés (Q19 b).
- Seuil global proposé : 10 requêtes par seconde, avec une rafale de 30, par IP. La page la plus lourde (l'accueil)
  fait 3 requêtes sans connexion et 4 avec (Q35 a). Les pré-requêtes CORS ne comptent pas, et le navigateur les garde
  une heure (Q37 b) : un utilisateur connecté n'est pas pénalisé.
- Une vraie partie dure plusieurs minutes : la limite de la saisie par code ne gêne pas un enchaînement de matchs.
- Protection des données personnelles dans cette feature (Q20 a) : freiner l'extraction en masse, réserver la liste
  des joueurs sans compte, ne plus renvoyer d'erreur brute. Les noms et l'historique restent lisibles un par un ; à
  écrire explicitement dans le brief.

### Hors périmètre

- La fermeture de toutes les routes (cible future).
- La réduction des données publiques, dont les noms des joueurs (Q18 a).
- Les comptes de service pour des tiers ou des scripts (Q2 : plus tard).
- Le cache des statistiques (Q11).
- Le QR code de saisie lié à un code d'accès (Q22, feature à part).
- La limite de 50 joueurs du formulaire de match de kicker-app (Q21, en dette).
- Les routes internes des autres applications du VPS (identity, squash) : Q33, en dette vps-infra.
- Un compteur d'échecs de code dans l'application (Q23 : tout au proxy pour l'instant).

## Faits trouvés

- Routes publiques : `GET /api/v1/kicker/**`, `GET /api/v1/players/**`, `POST /api/v1/kicker/matches/public`,
  `GET /api/v1/ping`, provisioning par secret (`common/config/SecurityConfig.java:99-108`).
- kicker-app : accueil, classement, historique, joueur, duo, mathématiques et saisie par code sont accessibles sans
  connexion (`kicker-app/src/routes/index.tsx`) ; le menu envoie l'anonyme vers la saisie par code
  (`kicker-app/src/hooks/useMenuItems.tsx`).
- **Q8 (sélection d'un joueur dans le formulaire de match)** : le formulaire, commun à la saisie connectée et à la
  saisie par code (`PublicNewMatch.tsx` utilise `MatchForm`), charge une seule page de joueurs :
  `useGetPlayers({ page: 0, size: 50 })` (`kicker-app/src/modules/newMatch/components/matchForm/MatchForm.tsx:51`).
  Le plafond `size` ≤ 50 existe déjà côté API, et les bornes de Q8 portent sur `playerIds`, `filter.groups` et
  `code`, pas sur `size` : elles ne changent rien à ce formulaire. Limite qui existe déjà : au-delà de 50 joueurs
  kicker, les suivants ne sont pas proposés dans le formulaire.
- Aucun QR code n'existe aujourd'hui, ni dans kicker-app ni dans l'API (recherche « qr » sans résultat utile). Un QR
  code imprimé près du baby-foot rendrait le code d'accès quasi public : seuls la limitation des essais et le débit le
  protègeraient alors.
- Le glossaire décrit l'outil comme interne à une entreprise (les teams représentent des services) : les collègues
  qui consultent depuis le bureau partagent probablement une même adresse IP publique, ce qui concerne toute limite
  par IP.
- L'usage d'un code n'est pas compté aujourd'hui (`usage_count` reste à 0, `docs/tech-debt.md:25`).
- Q12 et Q13 (tester nginx en local, moment de la vérification réelle) relèvent de QA et de Tech : rien à trancher
  côté métier.

## Questions ouvertes

- aucune
