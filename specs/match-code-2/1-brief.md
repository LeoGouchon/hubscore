# Brief : création et compteur d'usages des codes d'accès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `fix/match-code-2`
- **Date** : 2026-12-20

## Besoin

Pour que des joueurs enregistrent un match sans compte (QR code posé près du baby-foot), un admin doit créer un code
d'accès. Aujourd'hui, cette création échoue toujours : l'API ne retrouve pas l'admin connecté. Le créateur du code est
alors vide, alors que la base l'exige. Aucun code ne peut donc être créé.

Une fois qu'un code existe, son compteur d'usages et sa date de dernière utilisation ne bougent jamais. L'admin ne
voit donc pas si le code sert.

La même erreur d'identification touche la création d'un match par un utilisateur connecté : le match est enregistré,
mais sans son créateur.

## Solution retenue

Correctif de deux bugs, sans nouvel endpoint :

1. **Utilisateur courant** : l'API identifie l'utilisateur connecté à partir de son jeton, comme le veut la convention
   (« Utilisateur courant », `docs/conventions/api-design.md`). Ça corrige la création d'un code d'accès et
   l'enregistrement du créateur d'un match créé par un utilisateur connecté.
2. **Compteur d'usages** : un match enregistré avec un code d'accès augmente le compteur d'usages du code et met à
   jour sa date de dernière utilisation. La cause est retirée à la racine : pendant le calcul de l'ELO saisonnier d'un
   nouveau match, la transaction ne perd plus le suivi des objets déjà chargés.
3. **Contrat de la création d'un code**, aligné en partie sur la convention : `201` au lieu de `200`, et doublon de code
   en `409` au lieu de `400`.
4. **Refus de rôle** : un utilisateur qui n'a pas le rôle requis reçoit `403` (au lieu de `400`) sur toute l'API.

## Rôles et accès

| Rôle                    | Voit             | Peut faire                                          | Est refusé                              |
| ----------------------- | ---------------- | --------------------------------------------------- | --------------------------------------- |
| `ADMIN`                 | la liste des codes | créer, lister, révoquer un code ; créer un match  | —                                       |
| `USER`, `MODERATOR`     | —                | créer un match (connecté)                           | gestion des codes : `403`               |
| anonyme                 | —                | créer un match avec un code d'accès actif           | gestion des codes et match connecté : `401` |

Les droits eux-mêmes ne changent pas ; seul le statut d'un refus de rôle passe de `400` à `403`.

## Scénarios

1. En tant qu'admin, je crée un code d'accès (fourni ou généré, avec ou sans expiration), afin de le mettre dans un QR
   code. Le code est enregistré avec moi comme créateur.
2. En tant que joueur sans compte, j'enregistre un match avec ce code. Le compteur d'usages du code augmente de 1 et sa
   date de dernière utilisation est celle du match.
3. En tant qu'admin, je consulte la liste des codes et je vois pour chacun combien de matchs il a servi à enregistrer et
   quand il a servi pour la dernière fois.
4. En tant qu'utilisateur connecté, j'enregistre un match ; le match garde trace de moi comme créateur.

## Données et contrats

- **kicker-app** (existant, aucun changement requis) : il lit `usageCount`, `lastUsedAt` et `createdByUserId`. Il
  accepte toute réponse `2xx` à la création d'un code et affiche un message générique sur toute erreur. Les passages
  `200` → `201` et `400` → `409` sont donc compatibles.
- **`POST /api/v1/admin/kicker-match-codes`** : corps inchangé ; réponse `201` avec le code créé (format inchangé, dates
  en millisecondes), **sans en-tête `Location`** (aucun `GET` d'un code par id n'existe).
- **Données écrites** : créateur du code (obligatoire), créateur du match connecté (facultatif), compteur d'usages et
  date de dernière utilisation du code.
- **Aucune migration** : le schéma ne change pas.

## Règles métier et cas limites

- **Un usage = un match enregistré avec le code.** Si la création du match échoue (joueur inconnu, joueurs en double,
  code inactif), le compteur ne bouge pas.
- **Deux matchs enregistrés en même temps avec le même code** comptent deux usages (le code reste verrouillé pendant
  l'enregistrement, comme aujourd'hui).
- **Code déjà existant** (insensible à la casse, comme aujourd'hui) : `409`, aucun code créé.
- **Même code demandé en même temps par deux admins** : l'un est créé, l'autre reçoit le même `409` que pour un code
  déjà existant, sans texte SQL.
- **Utilisateur connecté sans compte hubscore** (jeton valide, aucun utilisateur rattaché) : il peut toujours créer un
  match, enregistré sans créateur. Ce cas ne peut pas se produire pour la création d'un code : le rôle `ADMIN` vient
  du compte hubscore.
- **ELO, succès et statistiques** d'un match créé (connecté ou par code) : inchangés par le correctif.

## États et erreurs

- **Succès** : création de code → `201` et le code ; match par code → `201` (inchangé), compteur et date du code mis à
  jour ; match connecté → `201` (inchangé), créateur enregistré.
- **Erreur** :
  - corps invalide (code non alphanumérique, longueur hors 4–64, expiration passée) : `400` avec `errors` (inchangé) ;
  - code déjà existant, y compris en concurrence : `409` « Access code already exists » ;
  - sans jeton : `401` ; rôle insuffisant : `403` ;
  - code d'accès inconnu, révoqué ou expiré pour créer un match : `401` (inchangé).

## Tests

Selon la règle du profil :

- **Reproduction d'abord** : un test qui échoue avant le correctif pour chacun des deux bugs.
- **MockMvc** sur la création d'un code : `201` avec un jeton `ADMIN` et créateur transmis au service, `400` de
  validation, `409` doublon, `401` sans jeton, `403` avec un jeton `USER`.
- **MockMvc** sur la création d'un match connecté : créateur transmis au service, `401` sans jeton.
- **Unitaire** du service des codes : doublon détecté à l'avance et doublon en concurrence → même exception nommée.
- **PostgreSQL (Testcontainers)** de bout en bout : création d'un match par code, puis relecture du compteur d'usages,
  de la date de dernière utilisation, de l'ELO global et saisonnier des joueurs et de leurs succès. Ce test protège le
  retrait du vidage du contexte de persistance.

## Critères d'acceptation

- [ ] Un admin crée un code d'accès : `201`, créateur enregistré : prouvé par le test MockMvc et la vérification en
  conditions réelles ; moyens : jeton `ADMIN` fourni par l'utilisateur (sinon checklist de l'utilisateur).
- [ ] Un match enregistré par code augmente `usageCount` de 1 et remplit `lastUsedAt` : prouvé par le test PostgreSQL
  et en conditions réelles (`curl` sur `POST /api/v1/kicker/matches/public`, puis lecture en base) ; moyens : Docker,
  un code actif en base de dev.
- [ ] Une création de match qui échoue ne change pas le compteur : prouvé par un test ; moyens : aucun.
- [ ] L'ELO global, l'ELO saisonnier et les succès d'un match créé restent justes : prouvé par le test PostgreSQL et la
  suite existante ; moyens : Docker.
- [ ] Un match créé par un utilisateur connecté enregistre son créateur : prouvé par le test MockMvc et en base en
  conditions réelles ; moyens : un jeton fourni par l'utilisateur (sinon checklist).
- [ ] Doublon de code (à l'avance ou en concurrence) → `409` sans détail interne : prouvé par les tests MockMvc et
  unitaire ; moyens : aucun.
- [ ] Sans jeton → `401`, jeton `USER` → `403` sur la création d'un code : prouvé par le test MockMvc et en conditions
  réelles pour le `401` ; moyens : aucun pour le `401`, checklist de l'utilisateur pour le `403` réel.
- [ ] `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, avec Docker démarré : prouvé par la commande ; moyens : Docker.

## Hors périmètre

- Rattraper les compteurs d'usages passés et les créateurs des anciens matchs : aucune donnée ne relie un ancien match à
  son code ou à son créateur.
- En-tête `Location` sur la création d'un code (pas de `GET` par id).
- DTO des codes en `record`, dates en ISO 8601 : rupture de contrat avec kicker-app, à planifier avec le front.
- Traduction globale de `DataIntegrityViolationException` en `409` et de l'inattendu en `500` générique dans le handler.
- Révocation en `PATCH` (à passer en `POST` avec kicker-app).
- Refonte du calcul de l'ELO à la création (code dupliqué entre global et saisonnier).

## Décisions

- **Q1** : la correction de l'utilisateur courant couvre aussi la création d'un match connecté. Même cause, même ligne
  de dette, et aucun client ne lit le créateur d'un match.
- **Q2** : le compteur est corrigé à la racine, en retirant le vidage du contexte de persistance (et l'écriture forcée
  par joueur) dans le calcul de l'ELO saisonnier d'un nouveau match. Ce vidage date de la création des saisons, sans
  explication, et le calcul global fonctionne sans lui. **Repli** si le test PostgreSQL révèle une vraie raison : marquer
  le code utilisé avant de créer le match, et garder le vidage en dette.
- **Q3** : les exceptions de sécurité (`AccessDeniedException`, `AuthenticationException`) ne sont plus traduites par
  le handler, comme le veut l'[ADR 0006](../../docs/decisions/0006-format-des-erreurs.md) : un refus de rôle sort en
  `403` sur toute l'API. Sans ça, le test de droits demandé par le profil ne peut pas passer.
- **Q4** : création d'un code en `201` et doublon en `409` (convention). Absence de `Location` : **écart accepté**
  (aucun `GET` par id). DTO Lombok et dates en millisecondes : restent en dette (rupture de contrat avec kicker-app).
- **Q5** : un doublon créé en concurrence est traduit dans le service vers la même exception nommée que le doublon
  détecté à l'avance (`409`), sans changer le handler global des erreurs de contrainte.

## Glossaire

- **Code d'accès** : précision ajoutée sur l'usage (un match enregistré avec le code), que l'admin suit avec un compteur.
