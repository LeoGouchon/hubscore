# Persona Tech : Match en direct

## Ce que je retiens

À jour du tour 2. Sont marqués _(défaut)_ les points déduits des réponses ou des conventions, à relire dans le brief.

### Solution

- Le match en direct crée un **match ordinaire** (même ELO, même historique) et y attache un **détail** : postes de
  départ, buts et échanges de postes (Q1 a, Q10 a). Un match saisi sans direct n'a pas de détail.
- Il est envoyé **une seule fois, à la fin**, par l'API REST (Q2 a). hubscore ne connaît aucun match en cours : une
  partie abandonnée n'y laisse pas de trace (Q9 a), et les annulations restent sur le téléphone (Q8 a).
- Décision structurante : [ADR 0011](../../../docs/decisions/0011-match-en-direct-journal-evenements.md).

### Contrat d'API

**`POST /api/v1/kicker/matches`** (existant, connecté, tout rôle) accepte un champ **facultatif** `live` (Q4 b, Q11).
Sans lui, rien ne change pour kicker-app. Contrat à créer :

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

- `team` : l'équipe **qui gagne le but**, ou celle qui échange ses postes. Le score d'une équipe est donc le nombre de
  buts (`GOAL` et `OWN_GOAL`) portant son nom. _(défaut)_
- `playerId` :
    - `GOAL` : le buteur, un joueur de `team`, ou vide si personne ne sait qui a marqué (Q12 b) ;
    - `OWN_GOAL` : le joueur fautif, obligatoire, de l'équipe **adverse** de `team` (Q6 a) ;
    - `POSITION_SWAP` : toujours vide.
- **Ordre** : celui de la liste. Le temps écoulé ne sert jamais à trier.
- `elapsedMs` : temps écoulé depuis le début, en millisecondes (Q15 a) ; positif ou nul, jamais décroissant (deux
  valeurs égales sont admises), 2 heures au plus, soit `7200000` inclus (Q18). Aucune date du téléphone n'est envoyée. Le dernier but
  finit la partie : son temps donne la durée du match.
- `events` : 50 au plus, tous types confondus (Q18).
- **1 contre 1** (Q3 a) : les deux attaquants de départ sont vides et `POSITION_SWAP` est refusé. En 2 contre 2, les
  deux attaquants de départ sont obligatoires ; le défenseur est l'autre joueur.
- Le **poste** n'est jamais envoyé : le serveur le déduit des postes de départ et des échanges.

**Réponses** :

| Cas | Réponse |
| --- | --- |
| Premier envoi | `201`, `Location` et corps actuel, inchangé |
| Même `live.id` et même contenu | `200` et le match déjà enregistré, sans doublon ni second effet sur l'ELO, quel que soit le compte ; l'auteur reste celui du premier envoi (Q13 a, Q17 a) |
| Même `live.id`, contenu différent | `409` au format commun, le match enregistré ne change pas (Q17 a) |
| Règle non respectée | `400` au format commun, rien n'est enregistré |
| Non connecté | `401` |

- **Contenu identique** : mêmes joueurs aux mêmes places, même score, mêmes attaquants de départ et mêmes événements dans
  le même ordre, temps écoulés compris. _(défaut)_
- Un envoi invalide répond `400`, même si son identifiant est déjà connu. _(défaut)_
- **Causes de `400`** : `scoreA` ou `scoreB` différent des événements ; joueur inconnu ou absent du match ; équipe et
  joueur contradictoires ; dernier événement autre que le dixième but d'une équipe ; temps décroissant ou hors bornes ;
  postes incohérents avec 1 contre 1 ou 2 contre 2 ; plus de 50 événements.
- Aucun but n'étant retiré (Q5 b), le perdant d'un match en direct a **de 0 à 9**. Le score négatif du glossaire reste
  propre à la saisie classique.
- La réponse ne dit pas si un match a un détail, et aucune route ne le renvoie (Q14 a).

**`POST /api/v1/kicker/matches/public`** : contrat inchangé, pas de `live`. Les deux routes partagent aujourd'hui le même
corps de match : il faut les distinguer. Un `live` envoyé ici est **refusé en `400`**, comme le prévoit Q11, et non
ignoré en silence : le détail serait perdu sans que personne le sache.

### Données

Deux nouvelles tables, par une migration Flyway. `kicker_matches` ne change pas.

- **Détail du direct**, une ligne par match : match (clé, supprimé avec lui), identifiant d'envoi (unique), attaquant de
  départ de A et de B (vides tous les deux en 1 contre 1).
- **Événements**, une ligne par action : match, numéro d'ordre (unique dans le match), type, équipe, joueur (buteur ou
  fautif, facultatif pour un but), poste de ce joueur à ce moment (vide en 1 contre 1, sans joueur ou pour un échange),
  temps écoulé.

Le poste des 4 joueurs à chaque but, demandé en Q7 a, se retrouve par les postes de départ et les échanges : il n'est pas
recopié sur chaque ligne. Aucune heure de début ni de fin n'est gardée : la date du match est celle du serveur (Q15 a).

La base contrôle ce qui tient sur une ligne (type, poste, équipe, joueur obligatoire ou interdit selon le type, temps
positif). Le service contrôle le reste (joueur du match, score, ordre).

### Bonus de départ

Aucune notion de bonus dans l'API, les tables ou le glossaire (Q16). Un bonus se note, si besoin, par des buts sans
buteur : rien ne le distingue d'un but dont on n'a pas vu le buteur, et il compte dans l'ELO comme de vrais buts.

### Effets sur l'existant

- **ELO, chance de victoire, succès, vue matérialisée** : aucun changement, ils ne lisent que le match. Un recalcul de
  l'ELO ne touche pas au détail, qui est une donnée saisie et non dérivée.
- **Suppression d'un match** : supprime son détail et libère l'identifiant d'envoi. Un téléphone qui renverrait ce match
  ensuite le recréerait.
- **Suppression d'un joueur** : déjà refusée par la base s'il a joué un match, rien de nouveau.
- **Données existantes** : rien à migrer, les anciens matchs restent sans détail.
- **Base locale de dev** : à reconstruire après la migration, à cause du seed `V9999` (dette connue).
- **kicker-app** : garder la partie jusqu'à la réponse, créer l'identifiant au coup d'envoi, accepter `200` comme `201`,
  signaler sur un `409` que le match est déjà enregistré avec un autre contenu, mesurer le temps écoulé sans dépendre de l'heure du téléphone.

### Conventions

- Nouveaux DTO en `record`, entités sans setter de classe, relations `LAZY`, contraintes nommées en base.
- **Écart accepté** (Q13 a) : un renvoi à l'identique répond `200`, alors que la convention donne `409` à un doublon.
  Le `409` pour un contenu différent la suit.
- Le contrôle strict du score ne vaut que pour un match avec `live`. Celui de la saisie classique reste en dette.
- Documentation à mettre à jour dans la même PR : architecture (endpoints, données) et ADR 0011 (statut).

## Faits trouvés

Chemins abrégés : `kms/` = `src/main/java/com/leogouchon/hubscore/kicker_match_service/`.

- `createMatch` prend le verrou, crée le match et appelle la façade ELO (`kms/service/impl/KickerMatchServiceDefault.java:63-113`).
  La recherche de `live.id` doit se faire **après** ce verrou : deux envois simultanés sont alors traités l'un après
  l'autre, et le second trouve le match. La contrainte d'unicité reste le dernier rempart (`409`).
- Si les deux seconds joueurs sont inconnus, `createMatch` enregistre un 1 contre 1 sans erreur (`:70-83`) : un match en
  direct doit refuser tout joueur inconnu. Pour la saisie classique, l'écart est absent de `docs/tech-debt.md`.
- `PublicKickerMatchRequestDTO` contient `KickerMatchRequestDTO` avec `@Valid` (`kms/dto/PublicKickerMatchRequestDTO.java:17-19`) :
  un champ ajouté au second apparaîtrait sur les deux routes.
- Aucun réglage de Jackson dans le dépôt : par défaut, Spring Boot ignore un champ inconnu. Retirer simplement `live` du
  corps public le ferait donc ignorer sans erreur.
- La date du match est l'heure du serveur à la création (`kms/entity/KickerMatches.java:85`).
- L'entité accepte tout score dont un côté vaut 10, y compris 10-10 ou 11-10 (`KickerMatches.java:108-110`) ; dette
  connue (`docs/tech-debt.md`, ligne `KickerMatchRequestDTO`).
- L'ELO dépend de l'écart de buts (`kms/service/impl/EloCalculatorDefault.java:80-89`).
- Un jeton valide sans compte hubscore crée un match sans auteur (`kms/controller/KickerMatchController.java:108-109`).
- Un `IllegalArgumentException` donne `400`, un conflit en base `409` (`common/config/GlobalExceptionHandler.java:162-172`).
- Un doublon répond `409` selon `docs/conventions/api-design.md`, section Statuts HTTP.
- Le corps d'une requête est plafonné à 16 Ko par nginx (`specs/public-api-protection/1-brief.md:31`). Avec 50
  événements, le corps reste sous cette limite (estimation : moins de 7 Ko).
- kicker-app envoie le match par `api.post('/kicker/matches', match)` et ne lit que le corps de la réponse, pas le statut
  (`origin/dev`, `src/hooks/useApiEndPoint/useMatch.ts:120`).
- Le joueur 1 et le joueur 2 d'une équipe n'ont pas de sens de poste : il ne peut pas se déduire de leur ordre
  (kicker-app, `src/modules/newMatch/components/matchForm/MatchForm.tsx`).
- La vue matérialisée ne lit que `kicker_matches` et les tables d'ELO (`V13__create_mv_player_match_facts.sql`).
- Table à une ligne par match, clé `match_id` et `ON DELETE CASCADE` : modèle existant
  (`V22__create_kicker_match_win_chances.sql`).
- Dernière migration sur `origin/dev` : `V23`.
- Les clés étrangères de `kicker_matches` vers `players` sont sans cascade (`V4__migrate_id_to_uuid.sql:208-227`).

## Questions ouvertes

Aucune.
