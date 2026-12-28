# Rapport de vérification : réserver les routes de comptes et de joueurs à un rôle

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...85abadd`

## Verdict

Prêt pour la PR.

## Preuves automatiques

| Commande                         | Résultat                                                            |
| -------------------------------- | ------------------------------------------------------------------- |
| `./mvnw -B test` (Docker lancé)  | BUILD SUCCESS, 423 tests, 0 échec, 0 erreur, 0 ignoré, code retour 0 |

## Critères d'acceptation

| Critère du brief                                                   | Preuve                                                                                      | Statut |
| ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------- | ------ |
| Les 5 routes `/api/v1/users` suivent le tableau des accès          | `UserControllerTests` 25/25 ; appels à l'API locale                                         | ok     |
| `POST` et `DELETE /api/v1/players` suivent le tableau              | `PlayerControllerV1Tests` 18/18 ; appels à l'API locale                                     | ok     |
| `GET /me`, `GET /teams`, `POST /kicker/matches` ouverts à `USER`   | controllers et `SecurityConfig` absents du diff ; `200`, `200`, `201` (classique et direct) | ok     |
| Refus et accès vérifiés sur l'API locale                           | tableau ci-dessous                                                                          | ok     |
| Toute la suite passe                                               | `./mvnw -B test`                                                                            | ok     |
| Doc des droits et dette à jour                                     | relecture du diff de `docs/`                                                                | ok     |
| Règle : un refus n'exécute jamais l'action                         | `verifyNoInteractions` dans les tests ; base inchangée après les refus                      | ok     |

Les tests de droits échouent bien sans la correction : reproduction notée dans le journal (11 et 3 échecs), non rejouée
ici.

**Ajout hors brief** (demandé par l'utilisateur, commit `85abadd`) : supprimer un joueur supprime aussi ses liens
d'équipe ; un joueur qui a des matchs ou un compte est refusé en `409`, sans rien supprimer. Prouvé sur PostgreSQL par
`PlayerServiceDefaultDeletionTests` (3/3) et par les appels ci-dessous.

## Revue de code

Relecteur indépendant, verdict « prêt » : aucun bug, faille ni écart aux conventions ; les quatre points de vigilance du
plan sont conformes.

- **Corrigés** : un constat optionnel. Le Bilan de `3-execution.md`, écrit avant `85abadd`, ne mentionnait pas la
  suppression des liens d'équipe ni le `409` : complété.
- **Non traités** : aucun.

## Vérification en conditions réelles

API locale (`make dev`, image qui contient `85abadd`), vrais jetons des comptes de seed ; `MODERATOR` posé en base sur
`user@gmail.com`, puis remis à `USER`.

| Vérification                  | Anonyme | `USER` | `MODERATOR` | `ADMIN` |
| ----------------------------- | ------- | ------ | ----------- | ------- |
| `GET /api/v1/users`           | `401`   | `403`  | `403`       | `200`   |
| `GET /api/v1/users/{id}`      | `401`   | `403`  | `403`       | `200`   |
| `POST /api/v1/users`          | `401`   | `403`  | `403`       | `201`   |
| `PUT /api/v1/users/{id}`      | `401`   | `403`  | `403`       | `201`   |
| `DELETE /api/v1/users/{id}`   | `401`   | `403`  | `403`       | `204`   |
| `POST /api/v1/players`        | `401`   | `403`  | `201`       | `201`   |
| `DELETE /api/v1/players/{id}` | `401`   | `403`  | `403`       | `204`   |

| Vérification                                        | Résultat                                                      |
| --------------------------------------------------- | ------------------------------------------------------------- |
| `DELETE /players/{id}` : joueur avec team           | `204`                                                         |
| `DELETE /players/{id}` : joueur avec compte ou match | `409`, message clair sans SQL ; avec match, liens d'équipe et informations kicker conservés |
| `DELETE /players/{id}` : joueur inconnu             | `404`                                                         |
| `GET /players`, `GET /players/{id}` sans jeton      | `200`                                                         |
| `POST /users` par `USER` avec un e-mail invalide    | `403`                                                         |
| Données de test                                     | supprimées ; nombre de lignes et ELO identiques au départ     |

## À faire par l'utilisateur

Rien d'obligatoire. kicker-app n'a pas été lancé : l'absence de rupture repose sur la lecture de son code faite au
cadrage.

- [ ] Facultatif, **`MODERATOR`** : créer un joueur depuis kicker-app.

## Dette et documentation

- **Raccourcis** : aucun `shortcut:` dans le diff ni dans le journal.
- **Ajouté à `docs/tech-debt.md`** (pendant l'implémentation) : `500` de `PUT /users/{id}` sur un compte inconnu, `500` de
  `POST /users` sans e-mail, `teamIds` inconnu ignoré par `POST /players`.
- **Retiré de `docs/tech-debt.md`** : accès sans rôle à `/api/v1/users`, `POST` et `DELETE /api/v1/players`.
- **Doc mise à jour** : `architecture/api.md`, `overview.md`, `security.md`, `conventions/api-design.md`, `testing.md` ;
  complète, rien à ajouter. Tous ces fichiers font moins de 200 lignes.
