# Persona Métier : Succès

## Ce que je retiens

À jour des réponses des tours 1 et 2.

### Besoin

Les joueurs n'ont que l'ELO et le classement pour mesurer leur parcours. Les **succès** leur donnent des objectifs à
seuils fixes (jamais des pourcentages), découpés en **niveaux de succès**, obtenus automatiquement à partir des matchs.
Un succès obtenu ne se perd pas en jouant.

Cette branche pose la mécanique générique et sept premiers succès. Les succès suivants arriveront chacun sur leur
propre branche et n'ajouteront qu'une règle et ses tests. On saura que c'est résolu quand kicker-app pourra afficher,
pour n'importe quel joueur, tout le catalogue avec ses niveaux obtenus, leurs dates et sa progression vers le seuil
suivant, et quand ajouter un succès ne touchera plus à la mécanique.

### Solution retenue

- Un catalogue de succès défini dans le code ; les niveaux obtenus sont enregistrés avec leur date d'obtention, et la
  valeur actuelle de chaque joueur pour chaque succès est enregistrée avec eux.
- Attribution automatique :
    - après chaque match enregistré, connecté ou avec un code d'accès : ses joueurs ;
    - à la fin de chaque saison : son podium, par un passage toutes les heures, donc au plus une heure après la
      frontière de saison, sans attendre qu'un match soit joué dans la nouvelle saison. Chaque passage réévalue le
      podium de la dernière saison terminée (valeur et niveaux de ses joueurs classés) ; le relancer ne change rien ;
    - après chaque correction de l'historique (suppression d'un match, recalcul de l'ELO) : tous les joueurs, comme au
      rattrapage ;
    - au déploiement : rattrapage de tout l'historique.
- Une lecture publique par joueur, qui renvoie tout le catalogue avec ses niveaux obtenus et sa progression.

### Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | les succès de tout joueur | — | — |
| `USER`, `MODERATOR` | les succès de tout joueur | — | — |
| `ADMIN` | les succès de tout joueur | rien de direct ; supprimer un match ou recalculer l'ELO réévalue les succès de tous les joueurs (le recalcul sert de rattrapage à la demande) | — |

Personne n'attribue ni ne retire un succès à la main. Un joueur sans compte a ses succès comme les autres : ils
dépendent du joueur, pas de l'utilisateur.

### Scénarios

1. En tant que joueur, je veux voir sur ma fiche les succès que j'ai obtenus, à quel niveau et depuis quand, afin de
   mesurer mon parcours.
2. En tant que joueur, je veux voir ma valeur actuelle face au prochain seuil (37 victoires sur 50), afin de savoir ce
   qu'il me reste à faire.
3. En tant que joueur, je veux qu'un niveau franchi par le match que je viens d'enregistrer (connecté ou avec un code
   d'accès) apparaisse aussitôt.
4. En tant que champion d'une saison, je veux recevoir mon succès dès le début de la saison suivante (au plus une heure
   après la frontière), même si personne n'a encore joué ; il est daté de la frontière.
5. En tant que joueur ancien, je veux retrouver dès la mise en production les succès mérités par mon historique, datés
   du moment où je les ai obtenus.
6. En tant que visiteur, connecté ou non, je veux voir les succès de n'importe quel joueur, afin de comparer les
   parcours (découle du tableau des rôles).
7. En tant qu'admin, je veux qu'une suppression de match laisse des succès justes pour tous les joueurs, y compris ceux
   qui n'étaient pas dans ce match, afin de ne pas avoir à attendre un déploiement.

### Règles métier et cas limites

**Catalogue** (ordre du catalogue = ordre de la réponse ; seuils provisoires, réajustables par un déploiement) :

| Code | Succès | Valeur mesurée | Niveaux (seuils) |
| ---- | ------ | -------------- | ---------------- |
| `MATCHES_PLAYED` | Matchs joués | matchs joués | 10, 50, 100, 250, 500, 1000, 1500, 2000, 5000 |
| `WINS` | Victoires | matchs gagnés | 10, 25, 50, 100, 250, 500, 1000 |
| `DISTINCT_PARTNERS` | Partenaires différents | partenaires distincts | 3, 5, 10, 15, 20, 30 |
| `ELO_PEAK` | Sommet d'ELO | sommet d'ELO | 1550, 1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500 |
| `SEASON_CHAMPION` | Champion de saison | saisons terminées à la 1re place | 1, 2, 3, 5, 8 |
| `SEASON_RUNNER_UP` | Vice-champion | saisons terminées à la 2e place | 1, 2, 3, 5, 8 |
| `SEASON_THIRD` | Troisième de saison | saisons terminées à la 3e place | 1, 2, 3, 5, 8 |

- **Seuil atteint** : une valeur égale au seuil suffit (le 10e match donne le niveau 10).
- **Matchs pris en compte** : tous, en 1 contre 1 comme en 2 contre 2, y compris ceux enregistrés avec un code d'accès.
- **Matchs joués / Victoires** : niveau daté du match qui a franchi le seuil. Ces valeurs sont celles de la fiche
  joueur (matchs, victoires depuis le début).
- **Partenaires différents** : un partenaire compte dès un match joué ensemble en 2 contre 2, gagné ou perdu ; un
  1 contre 1 n'en ajoute aucun. Niveau daté du match qui apporte le Ne partenaire distinct. La valeur est le nombre de
  partenaires listés sur la fiche joueur.
- **Sommet d'ELO** : ELO global uniquement, compté à partir de l'ELO après le 10e match du joueur ; valeur absente
  avant ce 10e match. Niveau daté du premier match, à partir du 10e, où l'ELO après match atteint le seuil (le 10e
  match lui-même si le seuil était déjà dépassé). La valeur affichée est le sommet, pas l'ELO actuel : elle ne baisse
  jamais en jouant. Un ELO atteint avant le 10e match ne compte pas, même si la courbe d'ELO de la fiche le montre une
  fois les 10 matchs passés.
- **Podium de saison** :
    - même calcul que le classement de saison affiché : joueurs avec au moins 10 matchs dans la saison, triés par
      ELO saisonnier de fin de saison ; des ex æquo partagent la place et les places suivantes sont sautées (1, 1, 3 :
      deux champions, pas de vice-champion ; 1, 2, 2, 4 : deux vice-champions, pas de troisième). Un test compare les
      deux calculs ;
    - moins de 3 joueurs classés : seules les places existantes sont attribuées ; saison sans joueur classé : rien ;
    - la saison en cours ne compte jamais ; une saison terminée compte dès la frontière du calcul de saison, qui est
      aussi la date d'obtention. Cette frontière tombe aujourd'hui à 0 h UTC (1 h ou 2 h à Paris) à cause de la dette
      de fuseau connue, qu'on ne corrige pas ici. Le passage horaire juge qu'une saison est terminée avec cette même
      frontière : un podium attribué ne peut plus changer à cause d'un match enregistré ensuite ;
    - la valeur est le nombre de saisons terminées à cette place.
- **Plusieurs niveaux à la fois** (rattrapage, gros écart d'ELO) : chaque niveau garde sa propre date.
- **Niveau maximal atteint** : tous les niveaux sont datés, il n'y a plus de prochain seuil ; la valeur continue de
  croître (matchs, victoires…).
- **Jouer ne retire jamais un succès** : une série finie, un ELO qui redescend, une saison passée, un joueur devenu
  inactif (sorti du classement général) gardent leur succès.
- **Correction de l'historique** (suppression d'un match, recalcul complet de l'ELO) :
    - **tous les joueurs** sont réévalués sur l'historique corrigé, comme au rattrapage : l'ELO se propage d'un match à
      l'autre, donc un joueur absent du match supprimé peut gagner ou perdre un niveau (Sommet d'ELO, podium d'une
      saison terminée) ;
    - un niveau qui n'est plus mérité est retiré (un joueur revenu à 99 matchs perd le niveau 100), les dates sont
      recalculées (le niveau passe au match qui franchit désormais le seuil) ;
    - tout ou rien : si la réévaluation échoue, la suppression ou le recalcul est annulé et l'admin réessaie ; les
      succès ne sont jamais en décalage avec l'historique corrigé ;
    - un recalcul de l'ELO sans aucun changement d'historique sert de rattrapage à la demande.
- **Changement du catalogue** (au déploiement) : le rattrapage aligne la base sur le catalogue ; un nouveau succès est
  attribué avec ses dates historiques, un seuil modifié est réaligné (un seuil relevé peut retirer un niveau), un succès
  retiré disparaît.
- **Rattrapage** au déploiement : tout l'historique est évalué ; le relancer ne change rien.
- **Échec d'une attribution automatique** (après un match, en fin de saison, au rattrapage) : rien n'est bloqué. Le
  match reste enregistré (`201`), l'API démarre, l'erreur est journalisée. Les succès gardent leur état précédent
  jusqu'au prochain déclenchement : pour les succès d'un joueur, son prochain match (réévalué sur tout son historique) ;
  pour un podium, le passage horaire suivant, donc dans l'heure (un match ne réévalue que ses joueurs, pas les podiums
  des autres) ; dans tous les cas, un recalcul de l'ELO par un admin ou le prochain démarrage.
- **Joueur sans match** : tout le catalogue au niveau 0, valeur 0 (absente pour le Sommet d'ELO).
- **Joueur supprimé** : un joueur qui a des matchs ne peut pas être supprimé ; un joueur sans match n'a aucun succès.
- **Pas de match antidaté** : un match prend toujours la date de son enregistrement, donc un nouveau match ne peut pas
  changer un niveau déjà daté ni le podium d'une saison terminée ; seule une correction le peut.

### Hors périmètre

- Les autres succès : fanny infligée ou subie, victoire au finish, adversaires différents, duo fidèle, exploit, série
  de victoires, saisons classées, succès sur l'ELO saisonnier (branches suivantes).
- Une notification « succès obtenu » dans la réponse de création d'un match.
- L'intégration dans kicker-app (libellés, icônes, écran) : autre dépôt.
- Le catalogue administrable, l'attribution ou le retrait manuel par un admin.
- Le niveau de compte.
- La correction du fuseau du calcul de saison (dette existante).
- Le calage des seuils sur les données de production.
- Toute autre lecture que celle d'un joueur (conséquence de « un seul endpoint par joueur ») : qui a obtenu un succès,
  rareté d'un succès, total ou classement des succès.

### Décisions

- Termes « Succès » et « Niveau de succès » : « niveau » seul est réservé à un futur niveau de compte.
- Règles dans le code, niveaux obtenus et valeur actuelle en base, réévalués quand l'historique change (ADR 0008,
  complété au tour 1).
- Rétroactivité : l'historique existant donne ses succès, datés du moment de l'obtention.
- Un succès exprime « la condition a été remplie à un moment de l'historique » : jouer ne le retire pas, une
  correction ou un changement du catalogue peut le retirer, podium d'une saison terminée compris.
- Podium = classement de saison affiché, ex æquo récompensés ; attribution au début de la saison suivante, par un
  passage toutes les heures qui réévalue à chaque fois le podium de la dernière saison terminée, sans donnée de suivi
  en plus ; un podium manqué se répare au passage suivant.
- La fin de saison et la date d'obtention du podium suivent la frontière du calcul de saison (aujourd'hui 0 h UTC).
- Après une correction, tous les joueurs sont réévalués, dans la même opération que la correction (tout ou rien).
- Un échec d'attribution automatique ne bloque ni l'enregistrement d'un match ni le démarrage de l'API ; il se répare
  au prochain déclenchement.
- Une seule lecture publique par joueur, qui renvoie tout le catalogue ; libellés et icônes côté kicker-app.
- Seuils provisoires, réajustables par déploiement.

### Glossaire

- Ajoutés au premier cadrage : **Succès**, **Niveau de succès**, **Podium de saison** (champion de saison,
  vice-champion), **Sommet d'ELO**.
- Réalignés au tour 1 : **Succès** (retiré seulement s'il n'est plus mérité, après une correction de l'historique ou
  un changement du catalogue), **Niveau de succès** (sans « palier », 0 si aucun), **troisième de saison** ajouté au
  podium.

## Faits trouvés

- Trois chemins d'écriture de l'historique, pas de modification de match : création connectée, création avec code
  d'accès (même méthode de création), suppression et recalcul réservés à `ADMIN`
  (`src/main/java/com/leogouchon/hubscore/kicker_match_service/controller/KickerMatchController.java:102`, `:128`,
  `:137-138`, `:148-150` ; `.../service/impl/KickerMatchServiceDefault.java:133`).
- Supprimer un match relance le recalcul complet de l'ELO dans la même transaction
  (`.../service/impl/KickerMatchServiceDefault.java:149-161`) ; ce recalcul relit tous les matchs dans l'ordre
  chronologique et recalcule l'ELO global et saisonnier de tous les joueurs
  (`.../service/impl/KickerEloRecalculationServiceDefault.java:29-34`). L'ELO d'un match dépend de celui des quatre
  joueurs : une suppression peut changer l'ELO de joueurs qui n'étaient pas dans le match supprimé (d'où la réponse a
  du tour 1, Q2).
- Un match prend l'heure du serveur à sa création, pas de date fournie par le client
  (`.../kicker_match_service/entity/KickerMatches.java:85`).
- Classement de saison affiché : joueurs avec au moins 10 matchs dans la saison, classés par leur dernier ELO
  saisonnier de la saison avec `RANK()` (ex æquo à la même place, places suivantes sautées), saison découpée sur la date
  du match (`.../repository/KickerEloSeasonalRepository.java:108-177`, en particulier `:113-114`, `:130-154`).
- Seuil de 10 matchs commun au classement et à la visibilité de l'ELO
  (`.../service/KickerEloVisibilityRules.java:4`).
- La saison d'un match est calculée dans le fuseau de la JVM (`.../service/KickerSeason.java:8-12`), dette déjà listée
  (`docs/tech-debt.md:27`). `CLAUDE.md` demande des saisons découpées en `Europe/Paris` pour le nouveau code : le
  passage horaire suit pourtant la frontière du calcul existant, par décision du brief. C'est un écart à marquer
  « écart accepté » dans le brief fusionné.
- La courbe d'ELO global de la fiche s'affiche dès 10 matchs et reprend tout l'historique, y compris les jours avant le
  10e match, avec l'ELO de fin de journée (`.../service/impl/KickerStatServiceDefault.java:209-213` ;
  `.../repository/KickerEloRepository.java:57-66`). Un ELO ≥ 1550 visible sur la courbe avant le 10e match ne donnera
  pas le niveau 1 du Sommet d'ELO ; à l'inverse un pic atteint puis reperdu dans la journée compte sans être visible.
  À expliquer côté kicker-app.
- Les partenaires de la fiche sont les coéquipiers des matchs en 2 contre 2 seulement
  (`.../repository/KickerMatchRepository.java:182-203`) : même définition que « Partenaires différents ».
- Suppression d'un joueur : aucun contrôle dans le service (`.../player_service/service/impl/PlayerServiceDefault.java:96-102`),
  mais les clés étrangères des matchs vers les joueurs sont sans cascade
  (`src/main/resources/db/migration/V4__migrate_id_to_uuid.sql:209-227`) : un joueur qui a des matchs ne peut pas être
  supprimé.
- `@EnableScheduling` est actif sans aucune tâche planifiée (`.../HubscoreApplication.java:14`) : le passage horaire
  de fin de saison (tour 1, Q6 ; contenu précisé au tour 2, Q12) sera la première tâche planifiée du projet.
- Glossaire réaligné par le PO après le tour 1 (`docs/glossary.md:115-118`, `:126-136`) ; ADR 0008 complété (valeur
  actuelle stockée, tous les joueurs réévalués après une correction dans la même transaction, façade unique)
  (`docs/decisions/0008-succes.md:36-45`, `:55-57`).

## Questions ouvertes

- aucune
