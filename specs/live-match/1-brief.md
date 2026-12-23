# Brief : Match en direct

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `feat/live-match`
- **Date** : 2026-12-23

## Besoin

Aujourd'hui, un match s'enregistre une fois terminé, avec ses joueurs et son score final : on ne sait ni qui a marqué, ni
à quel poste, ni dans quel ordre. Les joueurs veulent poser le téléphone à côté du baby-foot et noter chaque but pendant
la partie, afin de garder un résultat plus précis qui servira plus tard à des statistiques. Cette feature enregistre
seulement ; elle n'affiche rien de plus.

## Solution retenue

- Dans kicker-app, on choisit 2 ou 4 joueurs (en 2 contre 2, un attaquant et un défenseur par équipe), on note chaque but
  et chaque échange de postes, on peut annuler la dernière action, puis on confirme à 10 buts.
- Le match part alors **en une seule fois** par `POST /api/v1/kicker/matches`, dans un champ facultatif `live`.
- hubscore enregistre un **match ordinaire** (historique, ELO, classements, succès) et garde son **déroulé** à part.
  Aucune route ne renvoie ce déroulé pour l'instant.

L'écran de saisie est dans kicker-app. Ce dépôt ne livre que l'API et les tables.

## Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | Les matchs et leur score, sans le déroulé | Rien de plus | Enregistrer un match en direct (`401`) |
| Anonyme avec un code d'accès | Idem | Enregistrer un score final, comme aujourd'hui | Joindre un `live` à la saisie par code (`400`) |
| `USER`, `MODERATOR` | Idem | Enregistrer un match en direct, même sans y jouer | Supprimer un match (`403`, inchangé) |
| `ADMIN` | Idem | Idem, et supprimer un match avec son déroulé | Lire le déroulé, comme tous les rôles |

Un jeton valide sans compte hubscore peut enregistrer un match en direct, qui reste sans auteur, comme aujourd'hui.
L'auteur vient du jeton, jamais du corps.

## Scénarios

1. En tant qu'utilisateur connecté, je veux indiquer les joueurs et, en 2 contre 2, leur poste, afin de démarrer le match.
2. En tant qu'utilisateur connecté, je veux noter le buteur à chaque but, afin de ne pas retenir le score.
3. En tant qu'utilisateur connecté, je veux noter un but contre son camp au nom du fautif, afin qu'il compte pour
   l'adversaire sans passer pour un but marqué.
4. En tant qu'utilisateur connecté, je veux noter un but sans buteur quand personne n'a vu qui a marqué, afin que le
   score reste juste.
5. En tant qu'utilisateur connecté, je veux échanger les postes d'une équipe, afin que les buts suivants soient notés au
   bon poste.
6. En tant qu'utilisateur connecté, je veux annuler la dernière action, afin de corriger un appui par erreur.
7. En tant qu'utilisateur connecté, je veux confirmer le match à 10 buts, afin qu'il compte sans ressaisir le score.
8. En tant qu'utilisateur connecté, je veux renvoyer le match après une coupure réseau, afin de ne pas perdre la partie
   ni la compter deux fois.

## Données et contrats

### `POST /api/v1/kicker/matches` : existant, champ `live` à créer

Sans `live` (absent ou `null`), rien ne change. Contrat convenu avec `live` :

```json
{
  "player1AId": "…", "player2AId": "…", "player1BId": "…", "player2BId": "…",
  "scoreA": 10, "scoreB": 7,
  "live": {
    "id": "<UUID créé par le téléphone au coup d'envoi>",
    "startingAttackerAId": "…",
    "startingAttackerBId": "…",
    "events": [
      { "type": "GOAL", "team": "A", "playerId": "…", "elapsedMs": 12400 },
      { "type": "GOAL", "team": "B", "playerId": null, "elapsedMs": 30100 },
      { "type": "OWN_GOAL", "team": "B", "playerId": "<joueur de A>", "elapsedMs": 41000 },
      { "type": "POSITION_SWAP", "team": "A", "playerId": null, "elapsedMs": 55000 }
    ]
  }
}
```

(Liste abrégée : une vraie liste va jusqu'au dixième but.)

- `team` : l'équipe **qui gagne le but**, ou celle qui échange ses postes.
- `playerId` : le buteur, joueur de `team`, ou vide si inconnu (`GOAL`) ; le fautif, obligatoire, joueur de l'équipe
  adverse (`OWN_GOAL`) ; toujours vide (`POSITION_SWAP`).
- `elapsedMs` : temps écoulé depuis le début, en millisecondes. Aucune date du téléphone n'est envoyée.
- L'ordre des événements est celui de la liste.
- Le poste n'est jamais envoyé : le serveur le déduit des attaquants de départ et des échanges.

| Cas | Réponse |
| --- | --- |
| Premier envoi | `201`, `Location` et corps actuel, inchangé |
| `live.id` déjà enregistré, contenu identique ou non | `409`, rien ne change |
| Règle non respectée | `400`, rien n'est enregistré |
| Non connecté | `401` |

### `POST /api/v1/kicker/matches/public` : existant, contrat inchangé

Un `live` envoyé sur cette route est **refusé en `400`**, pas ignoré : le déroulé serait perdu sans que personne le sache.
Aucun match n'est créé et le code ne compte pas d'usage.

### Données enregistrées

Deux nouvelles tables liées au match et supprimées avec lui ; `kicker_matches` ne change pas
([ADR 0011](../../docs/decisions/0011-match-en-direct-journal-evenements.md)) :

- **déroulé**, une ligne par match : identifiant d'envoi (unique), attaquant de départ de chaque équipe (vides en 1
  contre 1) ;
- **événements**, une ligne par action : numéro d'ordre, type, équipe, joueur (vide si sans objet), poste de ce joueur à
  ce moment, temps écoulé.

Le poste des autres joueurs à chaque but se retrouve par les postes de départ et les échanges. Aucune donnée existante
n'est à migrer : les anciens matchs restent sans déroulé.

### Côté kicker-app (hors du dépôt)

- Demander la connexion **avant** le coup d'envoi, et créer `live.id` au hasard à ce moment.
- Garder la partie sur le téléphone jusqu'à la confirmation du serveur, même après une déconnexion.
- Sur `409`, dire que ce match est déjà enregistré et ne plus le renvoyer. Après une coupure, c'est la réponse normale si
  le premier envoi avait réussi. L'API ne dit pas si le contenu diffère : une correction faite entre-temps n'est pas prise
  en compte.
- Tenir compte des limites (50 événements, 2 heures) pendant la partie, pas à l'envoi.

## Règles métier et cas limites

- **But** : il ajoute 1 au score d'une équipe. Il est avec buteur, contre son camp (au nom du fautif, compte pour
  l'adversaire) ou sans buteur. Contre son camp sans fautif connu : c'est un but sans buteur pour l'équipe qui en profite.
- **But sans buteur** : accepté à tout moment et sans limite de nombre.
- **Bonus de départ** : l'API ne connaît pas cette notion. S'il y en a un, il se note par des buts sans buteur, que rien
  ne distingue des autres ; il compte donc dans l'ELO. Plusieurs buts sans buteur au temps 0 sont acceptés.
- **Score** : il doit être exactement celui que donnent les événements. Il va de 0 à 10, aucun but n'est retiré : une
  partie jouée avec la règle de bar passe par la saisie classique.
- **Fin** : le dixième but d'une équipe est le dernier événement ; l'autre a de 0 à 9. Une liste vide, qui s'arrête avant
  ou qui continue après est refusée.
- **Abandon et annulation** : une partie arrêtée avant 10 n'est pas envoyée, une action annulée non plus. hubscore n'en
  sait rien.
- **Joueurs** : tout joueur inconnu est refusé, y compris quand les deux seconds joueurs le sont (le match ne devient pas
  un 1 contre 1).
- **2 contre 2** : l'attaquant de départ de chaque équipe est obligatoire et fait partie de cette équipe. Un échange
  concerne une seule équipe, à tout moment, même avant le premier but ou plusieurs fois de suite.
- **1 contre 1** : ni poste ni échange ; en envoyer un est refusé.
- **Temps écoulé** : jamais négatif ni décroissant ; deux événements peuvent avoir le même. 2 heures au plus, pile compris.
- **Taille** : 50 événements au plus, buts et échanges confondus.
- **Hors limites** : la partie s'enregistre par son score final, sans déroulé.
- **Date du match** : celle de la réception par le serveur, même pour un envoi tardif.
- **Match déjà enregistré** : un `live.id` déjà connu est refusé (`409`), quels que soient le contenu et le compte. Le
  match, son auteur et l'ELO ne changent pas. Seul un admin peut supprimer le match pour qu'il soit ressaisi.
- **Deux envois simultanés** du même `live.id` : un seul match, un `201` et un `409`.
- **Envoi refusé** : il ne consomme pas l'identifiant. Un contenu invalide donne `400`, même si l'identifiant est connu.
- **Match supprimé par un admin** : son déroulé et son identifiant disparaissent ; un renvoi le recréerait.
- **Recalcul de l'ELO** : il ne touche pas au déroulé.

## États et erreurs

- **Succès** : match, déroulé et ELO sont enregistrés ensemble ; la réponse est la même que pour la saisie classique.
- **Vide** : un match sans déroulé n'a aucune ligne dans les nouvelles tables. L'API ne montre pas la différence.
- **Erreur** : au format commun, message en anglais qui dit quelle règle est violée, sans valeur reçue ni détail interne.
  Rien n'est enregistré, même en partie. Un échec pendant l'écriture annule tout, et le même envoi peut être refait.
- Les logs ne contiennent ni nom de joueur ni corps de requête.

## Tests

- **Unitaires** : chaque règle, avec un cas accepté et un cas refusé. Frontières : 9-9 puis 10-9, 10-0, score décalé d'un
  but, événement après le dixième but, dixième but contre son camp ou sans buteur, poste avant et après un échange, 50 et
  51 événements, 2 heures pile et au-delà, temps égaux et décroissants, 1 contre 1 avec et sans poste.
- **MockMvc** : `201`, `409` au renvoi, `400` (dont un événement invalide dans la liste), `401`, `409`, `live` refusé sur
  la route par code, saisie classique inchangée.
- **PostgreSQL (Testcontainers)** : migration sur une base qui contient des matchs, relecture en SQL, contraintes,
  suppression en cascade, envois simultanés du même `live.id`, annulation complète si l'ELO échoue.
- **Non-régression** : les tests existants de création gardent leurs attentes.

## Critères d'acceptation

« Base locale » suppose `make dev` sur une base recréée par `make rebuild`, qui **efface les données locales** (seed
`V9999`) : l'accord de l'utilisateur est demandé au moment de la vérification. Le déroulé n'étant renvoyé par aucune
route, il se prouve par lecture SQL.

- [ ] Un 2 contre 2 avec un échange par équipe, un but contre son camp et un but sans buteur donne `201`, et la base
      contient chaque événement dans l'ordre, avec joueur, poste et temps justes : prouvé par test PostgreSQL, appel réel
      et lecture SQL ; moyens : Docker, base locale, jeton `USER` de seed.
- [ ] Un `USER` qui ne joue pas dans le match peut l'enregistrer : prouvé par test MockMvc et appel réel ; moyens : base
      locale, jeton `USER` de seed.
- [ ] Un 1 contre 1 est enregistré sans poste ; avec un poste ou un échange, il est refusé : prouvé par tests unitaires et
      appel réel ; moyens : base locale, jeton `USER` de seed.
- [ ] Chaque entrée invalide donne `400` et n'ajoute aucune ligne : prouvé par tests, puis comptage SQL avant et après un
      appel réel (score incohérent, joueur hors du match, événement après le dixième but) ; moyens : base locale, jeton
      `USER` de seed.
- [ ] 50 événements et 2 heures pile sont acceptés ; 51 événements ou un dépassement de 2 heures donnent `400` : prouvé par
      tests et appels réels ; moyens : base locale, jeton `USER` de seed.
- [ ] Un match qui commence par trois buts sans buteur au temps 0 est enregistré avec le bon score : prouvé par test ;
      moyens : aucun.
- [ ] Sans jeton, l'envoi donne `401` et rien n'est enregistré : prouvé par test MockMvc et appel réel ; moyens : base
      locale.
- [ ] `live` sur la route par code donne `400`, sans match ni usage compté ; sans `live`, `201` : prouvé par tests et appel
      réel ; moyens : base locale, code d'accès créé avec le jeton `ADMIN` de seed.
- [ ] Le même match envoyé deux fois, à la suite puis en même temps, donne un seul match et un seul effet sur l'ELO, avec
      `409` au second : prouvé par test PostgreSQL et appels réels ; moyens : Docker, base locale, jeton `USER` de seed.
- [ ] Le même `live.id` avec un buteur différent, ou envoyé par un autre compte, donne `409` ; match, auteur, déroulé et
      ELO ne changent pas : prouvé par test PostgreSQL, appel réel et lecture SQL ; moyens : Docker, base locale, jetons
      `USER` et `ADMIN` de seed.
- [ ] À joueurs, score et historique égaux, un match en direct donne le même ELO qu'une saisie classique : prouvé par
      test ; moyens : aucun.
- [ ] Un admin supprime un match en direct : `204`, plus aucune ligne de déroulé, ELO recalculé. Un recalcul seul laisse
      le déroulé intact : prouvé par test PostgreSQL et appel réel ; moyens : Docker, base locale, jeton `ADMIN` de seed.
- [ ] Aucune réponse de l'API (création, renvoi, liste, match par identifiant) ne contient le déroulé : prouvé par tests
      MockMvc et appels réels ; moyens : base locale, jeton `USER` de seed.
- [ ] Le plus gros match accepté pèse moins de 16 Ko (plafond du proxy) : prouvé par la taille du corps envoyé ; moyens :
      aucun.
- [ ] La création classique, la création par code et la lecture des anciens matchs gardent le même contrat : prouvé par les
      tests existants et un appel réel de chaque ; moyens : base locale, jeton et code d'accès locaux.
- [ ] La suite complète passe, tests PostgreSQL non ignorés : prouvé par `./mvnw -B test` ; moyens : Docker.

La saisie au téléphone n'est pas prouvable dans ce dépôt : un match type est rejoué par appels HTTP.

## Hors périmètre

- Toute statistique et toute consultation du déroulé.
- L'écran de saisie (kicker-app).
- Le suivi à distance, la reprise sur un autre appareil, le WebSocket.
- Le match en direct avec un code d'accès.
- La règle de bar en direct, et toute notion de bonus de départ.
- La correction d'un match enregistré, la conservation des parties abandonnées, le changement de joueur en cours de partie.
- Les écarts de la saisie classique, qui restent en dette. L'un d'eux n'est pas encore dans `docs/tech-debt.md` et sera
  à y reporter : deux seconds joueurs inconnus donnent un 1 contre 1 enregistré sans erreur.

## Décisions

Détail des options dans [cadrage/tours.md](cadrage/tours.md).

- **Match ordinaire** (Q1) : c'est la même partie, mieux renseignée ; pas de double saisie.
- **Envoi unique en REST, journal d'événements en deux tables** (Q2, Q10) :
  [ADR 0011](../../docs/decisions/0011-match-en-direct-journal-evenements.md).
- **1 contre 1 inclus** (Q3), sans poste.
- **Connecté seulement** (Q4), donc `live` sur la seule route connectée (Q11).
- **Aucun but retiré** (Q5) ; **but contre son camp** au nom du fautif (Q6).
- **Détail complet** (Q7) : ce qui n'est pas gardé maintenant serait perdu.
- **Annulation de la dernière action, sans trace** (Q8) ; **confirmation à 10 buts**, abandon non enregistré (Q9).
- **But sans buteur permis** (Q12) ; **bonus de départ officieux**, inconnu de l'API et du glossaire (Q16).
- **Match déjà enregistré refusé** (`409`), que le contenu soit identique ou non : décision prise à la relecture du brief,
  qui remplace Q13 a et Q17 a. Elle suit la convention sur les doublons et évite de comparer les contenus.
- **Déroulé non exposé** (Q14) : la visibilité se décidera avec les statistiques.
- **Date du serveur, temps écoulés indicatifs** (Q15) : l'ordre de l'ELO reste infalsifiable.
- **50 événements et 2 heures au plus** (Q18).

## Glossaire

- Ajoutés : _match en direct_, _buteur_, _but contre son camp_, _poste_, _échange de postes_.
