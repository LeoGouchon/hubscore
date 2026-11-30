# Brief : Succès

- **Statut** : validé (cycle des statuts : `specs/README.md`)
- **Branche** : `feat/achievement`
- **Date** : 2026-11-30

## Besoin

Les joueurs n'ont aujourd'hui que l'ELO et le classement pour mesurer leur parcours. On veut des **succès** : des
objectifs à seuils fixes (jamais des pourcentages), découpés en **niveaux de succès**, obtenus automatiquement à
partir des matchs (gagner des matchs, finir sur le podium d'une saison…). Un succès obtenu ne se perd pas en jouant.

Cette branche pose la **mécanique générique** des succès et sept premiers succès, qui servent d'exemple et de
structure : les succès suivants arriveront chacun sur leur propre branche et n'ajouteront qu'une règle et ses tests.

## Solution retenue

- Un catalogue de succès défini dans le code ([ADR 0008](../../docs/decisions/0008-succes.md)) ; les niveaux obtenus
  sont enregistrés avec leur date d'obtention.
- Attribution automatique : après chaque match enregistré (pour ses joueurs), à la fin de chaque saison (pour son
  podium), après chaque correction de l'historique (pour les joueurs concernés), et au déploiement (rattrapage de tout
  l'historique).
- Un endpoint public de lecture : `GET /api/v1/kicker/players/{playerId}/achievements`, qui renvoie tout le catalogue
  pour ce joueur, avec ses niveaux obtenus et sa progression.

## Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | les succès de tout joueur | — | — |
| `USER`, `MODERATOR` | les succès de tout joueur | — | — |
| `ADMIN` | les succès de tout joueur | rien de direct ; supprimer un match ou recalculer l'ELO déclenche la réévaluation | — |

Aucun endpoint d'écriture : personne ne peut attribuer ou retirer un succès à la main.

## Scénarios

1. En tant que joueur, je veux voir sur ma fiche les succès que j'ai obtenus, à quel niveau et depuis quand, afin de
   mesurer mon parcours.
2. En tant que joueur, je veux voir ma valeur actuelle face au prochain seuil (37 victoires sur 50), afin de savoir
   ce qu'il me reste à faire.
3. En tant que joueur, je veux qu'un niveau franchi par le match que je viens d'enregistrer apparaisse aussitôt.
4. En tant que champion d'une saison, je veux recevoir mon succès dès le début de la saison suivante.
5. En tant que joueur ancien, je veux retrouver dès la mise en production les succès mérités par mon historique,
   datés du moment où je les ai obtenus.

## Données et contrats

**Catalogue de cette branche** (ordre du catalogue = ordre de la réponse) :

| Code | Succès | Valeur mesurée | Niveaux (seuils) |
| ---- | ------ | -------------- | ---------------- |
| `MATCHES_PLAYED` | Matchs joués | matchs joués | 10, 50, 100, 250, 500, 1000, 1500, 2000, 5000 |
| `WINS` | Victoires | matchs gagnés | 10, 25, 50, 100, 250, 500, 1000 |
| `DISTINCT_PARTNERS` | Partenaires différents | partenaires distincts | 3, 5, 10, 15, 20, 30 |
| `ELO_PEAK` | Sommet d'ELO | sommet d'ELO | 1550, 1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500 |
| `SEASON_CHAMPION` | Champion de saison | saisons terminées à la 1re place | 1, 2, 3, 5, 8 |
| `SEASON_RUNNER_UP` | Vice-champion | saisons terminées à la 2e place | 1, 2, 3, 5, 8 |
| `SEASON_THIRD` | Troisième de saison | saisons terminées à la 3e place | 1, 2, 3, 5, 8 |

Les seuils sont provisoires, non calés sur la production : ils se réajustent par un déploiement (le rattrapage
réaligne alors les niveaux).

**Endpoint** (à créer, contrat convenu pour kicker-app) : `GET /api/v1/kicker/players/{playerId}/achievements`,
public.

```json
[
  {
    "code": "WINS",
    "level": 2,
    "currentValue": 37,
    "levels": [
      { "level": 1, "threshold": 10, "unlockedAt": "2025-03-04T12:31:00Z" },
      { "level": 2, "threshold": 25, "unlockedAt": "2025-06-18T17:02:00Z" },
      { "level": 3, "threshold": 50, "unlockedAt": null }
    ]
  }
]
```

- `code` : nom de constante stable. Les branches suivantes **ajouteront des codes** : kicker-app ignore un code
  qu'il ne connaît pas. Libellés et icônes sont gérés par kicker-app.
- `level` : niveau de succès atteint, `0` si aucun.
- `currentValue` : valeur actuelle du joueur pour ce succès ; pour le Sommet d'ELO, `null` avant son 10e match.
- `levels` : tous les niveaux du succès, dans l'ordre, avec leur seuil et leur date d'obtention (`null` si non
  obtenu).
- `unlockedAt` : instant ISO 8601 en UTC (`docs/conventions/api-design.md`).

**Données** : lit l'historique des matchs, l'ELO global de chaque match et le classement des saisons ; écrit les
niveaux obtenus (nouvelle table, migration Flyway). Aucun effet sur l'ELO, les classements, les statistiques ni sur
le contrat des endpoints existants.

## Règles métier et cas limites

- **Matchs pris en compte** : tous, en 1 contre 1 comme en 2 contre 2, y compris ceux enregistrés avec un code
  d'accès.
- **Matchs joués / Victoires** : niveau daté du match qui a franchi le seuil (le 10e match, la 10e victoire…).
- **Partenaires différents** : un partenaire compte dès un match joué ensemble en 2 contre 2, gagné ou perdu ; un
  1 contre 1 n'en ajoute aucun. Niveau daté du match qui apporte le Ne partenaire distinct.
- **Sommet d'ELO** : ELO **global** uniquement (le saisonnier viendra peut-être plus tard), compté à partir de l'ELO
  après le 10e match du joueur. Niveau daté du premier match, à partir du 10e, où l'ELO après match atteint le seuil.
- **Podium de saison** :
    - même calcul que le classement de saison affiché : joueurs avec au moins 10 matchs dans la saison, triés par
      ELO saisonnier, ex æquo à la même place ;
    - deux champions ex æquo reçoivent tous deux le succès ; la place suivante est alors la 3e (pas de vice-champion),
      comme dans le classement affiché ;
    - moins de 3 joueurs classés : seules les places existantes sont attribuées ; saison sans joueur classé : rien ;
    - la saison en cours ne compte jamais ; une saison terminée compte dès que le calcul de saison la ferme : c'est
      la frontière qui découpe le classement affiché, et cet instant est aussi la date d'obtention ;
    - à cause du décalage de fuseau connu du calcul de saison (`docs/tech-debt.md`), cette frontière tombe
      aujourd'hui à 0 h UTC le 1er jour du trimestre suivant, soit 1 h (hiver) ou 2 h (été) à Paris, et non 0 h
      `Europe/Paris`. On ne corrige pas ce décalage ici : un match enregistré juste après minuit à Paris compte
      encore pour la saison qui se termine, comme dans le classement affiché, et le podium n'est attribué qu'après.
      Quand la dette sera corrigée, la frontière passera d'elle-même à 0 h `Europe/Paris`.
- **Plusieurs niveaux à la fois** (rattrapage, gros écart d'ELO) : chaque niveau garde sa propre date.
- **Jouer ne retire jamais un succès** : une série finie, un ELO qui redescend, une saison passée gardent leur succès.
- **Correction de l'historique** (suppression d'un match, recalcul complet de l'ELO) : les succès des joueurs
  concernés sont réévalués sur l'historique corrigé ; un niveau qui n'est plus mérité est retiré (un joueur revenu à
  99 matchs perd le niveau 100), les dates sont recalculées. Cela vaut aussi pour le podium d'une saison terminée.
- **Performance** : seuls les joueurs concernés sont évalués (ceux du match enregistré ; ceux dont l'historique
  change après une correction ; les joueurs classés de la saison qui se termine).
- **Rattrapage** au déploiement : tout l'historique est évalué ; il est idempotent (le relancer ne change rien) et
  aligne la base sur le catalogue (nouveau succès, seuil modifié, succès retiré).
- **Joueur supprimé** : un joueur qui a des matchs ne peut pas être supprimé ; un joueur sans match n'a aucun succès.

## États et erreurs

- **Succès** : `200` avec tout le catalogue, dans l'ordre du catalogue.
- **Vide** : joueur sans match → `200`, tout le catalogue, `level` à `0`, `currentValue` à `0` (`null` pour le
  Sommet d'ELO), aucun `unlockedAt`.
- **Erreur** : joueur inconnu → `404` (`ApiErrorResponseDTO`) ; identifiant mal formé → `400`. Un échec de
  l'évaluation des succès ne doit pas faire perdre un match enregistré ni le laisser à moitié écrit.

## Tests

Selon la règle du profil :

- un test unitaire par règle de succès : seuils, dates d'obtention et cas limites (ex æquo, moins de 3 classés,
  saison en cours exclue, ELO avant le 10e match ignoré, 1 contre 1 sans partenaire) ;
- un test unitaire du service d'évaluation : ajout de niveaux, retrait après correction, dates recalculées,
  idempotence du rattrapage, évaluation limitée aux joueurs concernés ;
- un test Testcontainers pour chaque requête native PostgreSQL ;
- un test MockMvc de l'endpoint : `200` sans jeton, forme de la réponse, `404`, `400`.

## Critères d'acceptation

- [ ] `GET /api/v1/kicker/players/{playerId}/achievements` répond `200` sans jeton, avec les 7 succès dans l'ordre du
      catalogue et la forme décrite ; `404` pour un joueur inconnu ; `400` pour un identifiant mal formé.
- [ ] Après l'enregistrement d'un match qui franchit un seuil (connecté ou par code d'accès), le niveau apparaît
      aussitôt, daté de ce match.
- [ ] La suppression d'un match qui fait repasser un joueur sous un seuil lui retire ce niveau ; les dates
      d'obtention suivent l'historique corrigé.
- [ ] À la fin d'une saison, son champion, son vice-champion et son 3e (ex æquo compris) obtiennent leur succès,
      datés de la frontière de saison du classement affiché ; la saison en cours n'est jamais comptée.
- [ ] Le Sommet d'ELO ignore l'ELO des 9 premiers matchs.
- [ ] Au déploiement, l'historique existant produit les succès mérités, avec leurs dates historiques ; un second
      rattrapage ne change rien ; un seuil modifié est réaligné.
- [ ] Ajouter un succès revient à ajouter une règle et ses tests, sans migration ni changement de la mécanique.
- [ ] `./mvnw -B test` → `BUILD SUCCESS`, 0 échec, 0 erreur.
- [ ] Documentation à jour : endpoint (`docs/architecture/api.md`), mécanique des succès (`docs/architecture/`),
      ADR 0008, glossaire.

## Hors périmètre

- Les autres succès : fanny infligée ou subie, victoire au finish, adversaires différents, duo fidèle, exploit,
  série de victoires, saisons classées, succès sur l'ELO saisonnier (branches suivantes).
- Une notification « succès obtenu » dans la réponse de création d'un match (le contrat `POST` reste inchangé).
- L'intégration dans kicker-app (libellés, icônes, écran) : autre dépôt.
- Le catalogue administrable, l'attribution ou le retrait manuel par un admin.
- Le niveau de compte.
- La correction du fuseau du calcul de saison (dette technique existante).
- Le calage des seuils sur les données de production.

## Décisions

- Terme « Succès » et « Niveau de succès » : « niveau » seul est réservé à un futur niveau de compte.
- Règles dans le code, niveaux obtenus en base avec leur date, réévalués quand l'historique change :
  [ADR 0008](../../docs/decisions/0008-succes.md).
- Rétroactivité : l'historique existant donne ses succès, datés du moment de l'obtention.
- Un succès exprime « la condition a été remplie à un moment de l'historique » : jouer ne le retire pas, une
  correction peut le retirer, podium d'une saison terminée compris (cohérence avec le classement affiché).
- Podium = classement de saison affiché, ex æquo récompensés ; attribution au début de la saison suivante.
- La fin de saison et la date d'obtention du podium suivent la frontière du calcul de saison (aujourd'hui 0 h UTC),
  pas 0 h `Europe/Paris` : le podium ne peut pas changer après son attribution à cause du décalage de fuseau.
- Un seul endpoint public par joueur, qui renvoie tout le catalogue ; libellés et icônes côté kicker-app.
- Cette branche dépasse ~400 lignes : accepté, elle pose la structure des succès suivants.
- Seuils provisoires, réajustables par déploiement.

## Glossaire

- Ajoutés : **Succès**, **Niveau de succès**, **Podium de saison** (champion de saison, vice-champion), **Sommet
  d'ELO**.
