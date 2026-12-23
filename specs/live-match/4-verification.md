# Rapport de vérification : Match en direct

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Brief** : [1-brief.md](1-brief.md) · **Plan** : [2-plan.md](2-plan.md) · **Journal** : [3-execution.md](3-execution.md)
- **Commits vérifiés** : `origin/dev...d76a9bb`

## Verdict

Prêt pour la PR. Un défaut trouvé par la revue a été corrigé pendant cette phase. Aucun point du brief n'est resté sans
preuve dans ce dépôt ; l'écran de saisie se vérifiera dans kicker-app.

## Preuves automatiques

| Commande | Résultat |
| -------- | -------- |
| `./mvnw -B test` (avant correction, Docker démarré) | `BUILD SUCCESS`, 381 tests, 0 échec, 0 erreur, 0 ignoré |
| `./mvnw -B test -DforkCount=1` (après correction, Docker démarré) | `BUILD SUCCESS`, 382 tests, 0 échec, 0 erreur, 0 ignoré |

## Critères d'acceptation

« Réel » : appel HTTP sur l'API locale, avec lecture SQL. « Service PG » : `KickerMatchServiceDefaultLiveMatchPersistenceTests`
(PostgreSQL). « HTTP » : `KickerMatchControllerTests` (MockMvc).

| Critère du brief | Preuve | Statut |
| ---------------- | ------ | ------ |
| 2 contre 2 avec échanges, but contre son camp et but sans buteur | Service PG `should_store_doubles_live_match` ; réel : `201`, 16 événements relus dans l'ordre avec joueur, poste et temps | ok |
| `USER` qui ne joue pas dans le match | HTTP `should_create_live_match_when_user_is_signed_in` ; réel : `201`, auteur `user@gmail.com` en base | ok |
| 1 contre 1 sans poste ; refusé avec poste ou échange | `LiveMatchTimelineTests` ; réel : `201` sans poste, deux `400` | ok |
| Entrée invalide : `400`, aucune ligne ajoutée | Tests ; réel : 11 envois refusés, contenu des tables identique avant et après | ok |
| 50 événements et 2 heures acceptés, au-delà `400` | HTTP ; réel : `201` à 50 et 7 200 000 ms, `400` à 51 et à 7 200 001 ms | ok |
| Trois buts sans buteur au temps 0 | Service PG `should_store_match_starting_with_three_goals_without_scorer` ; réel : `201` | ok |
| Sans jeton : `401`, rien d'enregistré | HTTP ; réel | ok |
| `live` sur la route par code : `400`, sans match ni usage ; sans `live` : `201` | HTTP ; réel : `400` pour un `live` valide et pour `{}`, usage resté à 0, puis `201` et usage à 1 | ok |
| Même match envoyé deux fois, à la suite puis en même temps | Service PG ; réel : `409` au renvoi ; 4 envois simultanés donnent un `201` et trois `409`, un seul match et 4 lignes d'ELO | ok |
| Même `live.id`, autre buteur ou autre compte : `409`, rien ne change | Service PG `should_reject_resend_and_keep_first_match` ; réel : tables de match, déroulé et ELO identiques | ok |
| Même ELO qu'une saisie classique | Service PG `should_give_same_elo_as_a_classic_match` | ok |
| Suppression par un admin, recalcul sans effet sur le déroulé | Service PG ; réel : `204`, 0 ligne de déroulé et d'ELO du match ; déroulés identiques après recalcul | ok |
| Aucune réponse ne contient le déroulé | HTTP ; réel : création, renvoi, liste, match par identifiant | ok |
| Plus gros match sous 16 Ko | HTTP `should_accept_50_events_and_two_hours_in_less_than_16_kb` ; réel : 4 849 octets | ok |
| Contrats existants inchangés | Tests existants ; réel : saisie classique, `live: null`, saisie par code, lecture d'un ancien match | ok |
| Suite complète, tests PostgreSQL non ignorés | Voir Preuves automatiques | ok |

**Autres règles du brief** :

- Contenu invalide avec un `live.id` connu → `400` : réel, score faux et joueur en double (ce second cas après correction).
- Seconds joueurs inconnus → `400` : test `should_reject_unknown_second_players` et réel.
- Échec de l'ELO → tout est annulé, puis le même envoi passe : Service PG `should_roll_back_everything_when_elo_fails`.
  Non rejoué par HTTP, l'échec ne pouvant pas être provoqué sans modifier l'API.
- Logs sans nom de joueur ni corps de requête : recherche dans les logs de l'API après les appels, 0 résultat.

Chaque tâche de logique du plan a ses tests, avec des assertions sur les valeurs, l'ordre des appels et les lignes SQL.

## Revue de code

- **Corrigés** :
    - Un joueur en double dans un 2 contre 2 (A = x, x et B = y, y) n'était refusé qu'après le verrou et la recherche de
      `live.id` : avec un identifiant connu, la réponse était `409` au lieu de `400`. Commit `d76a9bb`
      (`KickerMatchServiceDefault.resolvePlayers`). Test
      `should_reject_duplicate_player_in_doubles_before_checking_live_id`, en échec avant la correction, au vert après ;
      confirmé en réel. En saisie classique, ce cas reste un `400` ; seul son message change (« Players must be
      unique… » au lieu de « Players must be distinct »).
- **Non traités** : aucun.

Les cinq points de vigilance du plan sont respectés (le n° 2 grâce à la correction ci-dessus).

## Vérification en conditions réelles

| Vérification | Résultat |
| ------------ | -------- |
| Démarrage sur une base neuve | `V24` appliquée, validation du schéma par Hibernate réussie, `ping` → `pong` |
| Endpoints publics et protégés, cas d'erreur | 45 contrôles sur 45 réussis |
| Données écrites | Relues en SQL (voir les critères) |
| `USER` | `201` à la création, `403` à la suppression |
| `MODERATOR` (rôle changé en base le temps du test, puis remis) | `201` à la création, `403` à la suppression |
| `ADMIN` | Code d'accès, recalcul et suppression réussis |

**Environnement local modifié** :

- Le secret de provisioning (21 caractères, 32 exigés) empêchait l'API de démarrer. Avec l'accord de l'utilisateur, un
  nouveau secret commun a été mis dans le `.env` de ce worktree, dans celui du checkout principal de hubscore et dans
  `config/config.yml` de l'identity server. Aucun de ces fichiers n'est versionné.
- La base locale de ce worktree, créée pour l'occasion, contient 8 matchs de test et un code d'accès.

## À faire par l'utilisateur

- [ ] **kicker-app** (hors de ce dépôt) : sur `409`, afficher « déjà enregistré » et ne plus renvoyer ; appliquer les
      limites pendant la partie ; demander la connexion avant le coup d'envoi.
- [ ] Au merge : passer l'[ADR 0011](../../docs/decisions/0011-match-en-direct-journal-evenements.md) à `Accepté`, dans
      le fichier et dans le sommaire des ADR.

## Dette et documentation

- **Ajouté à `docs/tech-debt.md`** : rien dans cette phase. La ligne sur les seconds joueurs inconnus en saisie classique
  a été ajoutée en tâche 4. Aucun `shortcut:` dans la branche.
- **Retiré de `docs/tech-debt.md`** : les écarts de `KickerMatchRequestDTO` réglés en tâche 1.
- **Doc mise à jour** : rien à compléter. `api.md`, `persistence.md`, glossaire, ADR et sommaire sont à jour, tous sous
  200 lignes ; ni route publique, ni rôle, ni propriété de configuration n'ont changé.
- **Repéré, sans lien avec la feature** : `make dev` démarre aussi le service `tests` de `docker-compose.yml`, qui lance
  toute la suite Maven dans le worktree. À ajouter à la dette si l'utilisateur le souhaite.
