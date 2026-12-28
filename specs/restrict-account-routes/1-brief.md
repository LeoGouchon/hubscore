# Brief : réserver les routes de comptes et de joueurs à un rôle

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `fix/restrict-account-routes`
- **Date** : 2026-12-28

## Besoin

**Symptôme** : un simple utilisateur connecté (`USER`) peut lire tous les e-mails, créer, modifier ou supprimer un
compte, relier n'importe quel joueur à un compte, et créer ou supprimer un joueur.

**Cause** : ces routes n'exigent qu'un jeton valide ; aucune restriction de rôle n'est posée dessus.

**Pourquoi maintenant** : une future demande de compte depuis kicker-app augmenterait le nombre de comptes `USER`.

## Solution retenue

Chaque route concernée exige un rôle. Chemins, paramètres, corps et réponses en cas de succès ne changent pas.

## Rôles et accès

| Route                                        | Anonyme | `USER` | `MODERATOR` | `ADMIN` |
| -------------------------------------------- | ------- | ------ | ----------- | ------- |
| `GET /api/v1/users`                          | `401`   | `403`  | `403`       | oui     |
| `GET /api/v1/users/{id}`                     | `401`   | `403`  | `403`       | oui     |
| `POST /api/v1/users`                         | `401`   | `403`  | `403`       | oui     |
| `PUT /api/v1/users/{id}`                     | `401`   | `403`  | `403`       | oui     |
| `DELETE /api/v1/users/{id}`                  | `401`   | `403`  | `403`       | oui     |
| `POST /api/v1/players`                       | `401`   | `403`  | oui         | oui     |
| `DELETE /api/v1/players/{id}`                | `401`   | `403`  | `403`       | oui     |

Inchangé :

- ouverts à tout utilisateur connecté : `GET /api/v1/me`, `GET /api/v1/teams`, `POST /api/v1/kicker/matches` (matchs
  classiques et en direct) ;
- publics : `GET /api/v1/players` et `GET /api/v1/players/{id}` ;
- déjà réservé à `ADMIN` : `PUT /api/v1/users/{id}/role`.

## Scénarios

1. En tant qu'admin, je gère les comptes et supprime un joueur par l'API, comme avant.
2. En tant que modérateur, je crée un joueur depuis kicker-app, comme avant.
3. En tant qu'utilisateur `USER`, je suis refusé sur toutes ces routes, mais j'enregistre toujours un match.

## Données et contrats

- **kicker-app** (existant, lu dans son code) : n'appelle ni `/users` ni `DELETE /players` ; `POST /players` ne sert
  qu'à la page de création de joueur, déjà réservée à `MODERATOR` et `ADMIN`. Aucune rupture.
- **squash-app** : utilise le backend squash-hub, pas hubscore. Non concernée.
- Aucune migration, aucun effet sur l'ELO ou les statistiques.

## Règles métier et cas limites

- Un refus n'exécute jamais l'action.
- Une requête mal formée (corps ou identifiant invalide) d'un utilisateur connecté mais non autorisé peut recevoir
  `400` au lieu de `403` : la requête est lue avant la vérification du rôle. Accepté.

## États et erreurs

- **Succès** : statuts et corps actuels.
- **Erreur** : `401` sans jeton valide, `403` pour un rôle insuffisant, réponses standard de Spring Security.

## Tests

Tests MockMvc avec la sécurité active, pour chacune des 7 routes : `401` sans jeton, `403` pour chaque rôle refusé
(service jamais appelé), succès pour chaque rôle autorisé. Le bug est d'abord reproduit par les tests `403`, qui
échouent avant la correction.

## Critères d'acceptation

- [ ] Les 5 routes `/api/v1/users` suivent le tableau des accès : prouvé par les tests MockMvc ; moyens : aucun.
- [ ] `POST` et `DELETE /api/v1/players` suivent le tableau des accès : prouvé par les tests MockMvc ; moyens : aucun.
- [ ] `GET /me`, `GET /teams` et `POST /kicker/matches` restent ouverts à un `USER` : prouvé par l'absence de changement
      dans le diff et par des appels à l'API locale ; moyens : un jeton d'un compte de seed `USER`.
- [ ] Les refus et les accès se vérifient sur l'API locale : prouvé par des appels HTTP ; moyens : jetons des comptes de
      seed (`MODERATOR` : rôle changé en base locale le temps du test, puis remis).
- [ ] Toute la suite passe : prouvé par `./mvnw -B test` ; moyens : aucun.
- [ ] `docs/architecture/api.md` et `security.md` décrivent les nouveaux droits, et `docs/tech-debt.md` ne liste plus les
      points corrigés : prouvé par relecture du diff ; moyens : aucun.

## Hors périmètre

- Bouton « Demander un compte » de kicker-app.
- Remplacement de l'entité `Users` par des DTO dans les corps et réponses : reste dans `docs/tech-debt.md`, dont la
  ligne est réduite à ce point.
- Suppression des routes `/api/v1/users` inutilisées.
- squash-hub, qui a les mêmes failles : à corriger dans son propre dépôt.

## Décisions

- Q1 : `/api/v1/users` réservé à `ADMIN` plutôt que supprimé : la faille est fermée sans perdre l'outil
  d'administration.
- Q2 : création de joueur pour `ADMIN` et `MODERATOR` : alignée sur kicker-app.
- Q3 : suppression de joueur pour `ADMIN` seul : irréversible, même règle que la suppression d'un match.
- Pas d'ADR : le rôle requis se change facilement.

## Glossaire

- Aucun terme ajouté ou modifié.
