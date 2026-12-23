# Persona Métier : Match en direct

## Ce que je retiens

À jour des réponses des tours 1 et 2. Mon angle est entièrement tranché.

### Besoin

Aujourd'hui, un match s'enregistre une fois terminé, avec les joueurs et le score final. On ne sait ni qui a marqué, ni
à quel poste, ni dans quel ordre. Les joueurs veulent poser le téléphone à côté du baby-foot et noter chaque but
pendant la partie, afin de garder un résultat plus précis qui servira plus tard à des statistiques.

C'est résolu quand un match joué avec le téléphone à côté du baby-foot est enregistré une seule fois, avec un score juste
et le déroulé de la partie : chaque but, son buteur quand il est connu, les postes et les échanges de postes.

### Solution retenue

- Avant la partie : on choisit 2 ou 4 joueurs. En 2 contre 2, chaque équipe a un attaquant et un défenseur.
- Pendant la partie : on note chaque but et, en 2 contre 2, chaque échange de postes d'une équipe. On peut annuler la
  dernière action, autant de fois que nécessaire.
- À 10 buts : on confirme, et le match part en une seule fois. C'est un match comme les autres (historique, ELO,
  classements, succès), avec son déroulé en plus.
- Le déroulé est enregistré, mais personne ne peut encore le consulter.

### Rôles et accès

| Rôle | Voit | Peut faire | Est refusé |
| ---- | ---- | ---------- | ---------- |
| Anonyme | Le match et son score, comme aujourd'hui | Enregistrer un score final avec un code d'accès, comme aujourd'hui | Enregistrer un match en direct, même avec un code d'accès ; lire le déroulé |
| Utilisateur connecté, tout rôle | Idem | Enregistrer un match en direct, même s'il n'y joue pas ou n'est lié à aucun joueur | Lire le déroulé ; modifier un match enregistré |
| Admin | Idem | En plus : supprimer un match, ce qui supprime aussi son déroulé | Lire le déroulé ; modifier un match enregistré |

### Scénarios

1. En tant qu'utilisateur connecté, je veux indiquer les joueurs et, en 2 contre 2, leur poste, afin de démarrer le match.
2. En tant qu'utilisateur connecté, je veux noter le buteur à chaque but, afin de ne pas retenir le score.
3. En tant qu'utilisateur connecté, je veux noter un but contre son camp au nom du joueur fautif, afin qu'il compte pour
   l'adversaire sans passer pour un but marqué.
4. En tant qu'utilisateur connecté, je veux noter un but sans buteur quand personne n'a vu qui a marqué, afin que le
   score reste juste.
5. En tant qu'utilisateur connecté, je veux échanger les postes d'une équipe, afin que les buts suivants soient notés au
   bon poste.
6. En tant qu'utilisateur connecté, je veux annuler la dernière action, afin de corriger un appui par erreur.
7. En tant qu'utilisateur connecté, je veux confirmer le match à 10 buts, afin qu'il compte sans ressaisir le score.
8. En tant qu'utilisateur connecté, je veux renvoyer le match après une coupure réseau, afin de ne pas perdre la partie
   ni la compter deux fois.

### Règles métier et cas limites

- **1 contre 1** : pas de poste, donc aucun échange de postes. Buts, buts contre son camp et buts sans buteur existent.
- **2 contre 2** : chaque équipe a toujours exactement un attaquant et un défenseur. Un échange concerne une seule
  équipe et peut avoir lieu à tout moment, même avant le premier but.
- **But** : il ajoute exactement 1 au score d'une équipe et prend l'une de ces trois formes :
    - avec buteur : compte pour l'équipe du buteur ;
    - contre son camp : compte pour l'équipe adverse, au nom du joueur fautif ;
    - sans buteur : compte pour une équipe, sans nom ni poste de buteur. Le poste des 4 joueurs à ce moment reste connu.
- **Contre son camp sans fautif connu** : c'est un but sans buteur pour l'équipe qui en profite.
- **Aucun but retiré** : le score ne descend jamais, sauf par annulation d'une erreur. Il va de 0 à 10. Une partie jouée
  avec la règle de bar (score négatif) ne peut pas être notée en direct.
- **Score et déroulé** : le déroulé explique tout le score. S'ils se contredisent, le match est refusé.
- **Fin** : la première équipe à 10 gagne, quelle que soit la forme du dernier but. Plus aucun but ensuite ; une seule
  équipe est à 10.
- **Annulation** : l'action annulée disparaît sans trace. Pour corriger une action ancienne, il faut annuler toutes les
  suivantes.
- **Abandon** : une partie arrêtée avant 10 n'est pas enregistrée. hubscore ne connaît que des matchs terminés.
- **Double envoi** : le même match envoyé deux fois, avec un contenu identique, donne un seul match et un seul effet sur
  l'ELO. Le match déjà enregistré est renvoyé, quel que soit le compte connecté, et son auteur ne change pas.
- **Renvoi avec un contenu différent** : refusé (`409`), le match enregistré ne change pas. Seul un admin peut le
  supprimer pour qu'il soit ressaisi.
- **Limites** : 50 événements au plus (buts et échanges de postes) et 2 heures de jeu au plus, sinon le match est refusé
  (`400`). Un match compte au plus 19 buts, ce qui laisse au moins 31 échanges. Une partie hors limites s'enregistre par
  son score final, sans déroulé.
- **Bonus de départ** : hubscore ne connaît pas cette notion. S'il y en a un, il se note par des buts sans buteur, que
  rien ne distingue des autres : les futures statistiques ne pourront pas les séparer. Il compte dans le score final,
  donc dans l'ELO.
- **Date et temps** : le match porte la date de son arrivée sur le serveur. Les actions sont situées par le temps écoulé
  depuis le début, à titre indicatif.
- **Match sans déroulé** : un match saisi par son score final, avant ou après cette feature, reste valable. Les futures
  statistiques devront distinguer « pas de déroulé » de « aucun but marqué ».

### Hors périmètre

- Toute statistique et toute consultation du déroulé.
- Le suivi du match à distance et sa reprise sur un autre appareil.
- Le match en direct avec un code d'accès.
- La règle de bar et tout but retiré en direct.
- Toute notion de bonus de départ, dans l'API comme au glossaire : cela reste géré de manière officieuse par les joueurs.
- La correction d'un match déjà enregistré, la conservation des parties abandonnées.
- Le changement de joueur en cours de partie.
- L'écran de saisie lui-même (kicker-app).

### Conséquences pour kicker-app

- Vérifier que la personne est connectée avant le coup d'envoi : sans cela, elle découvrirait le refus à la fin.
- Garder la partie sur le téléphone jusqu'à la confirmation du serveur.
- Sur un refus `409`, dire que ce match est déjà enregistré avec un autre contenu.
- Tenir compte des limites (50 événements, 2 heures) pendant la partie, pour ne pas les découvrir à l'envoi.

### Vocabulaire

- Déjà au glossaire : match en direct, buteur, but contre son camp, poste, échange de postes.
- À ajouter : **But sans buteur**, un but compté pour une équipe sans que l'on sache qui l'a marqué. _À éviter_ : but
  anonyme (« anonyme » désigne un visiteur non connecté).
- À préciser sous **Score** : en direct, il va de 0 à 10.
- **Bonus de départ** : à ne pas ajouter au glossaire (décision du tour 2).

## Faits trouvés

- Un match est gagné par la première équipe à 10 buts ; l'autre score peut descendre à −10 (« règle de bar »), sans que
  le glossaire dise comment (`docs/glossary.md`, sections Match et Score).
- Ni « bonus » ni « handicap » n'existent dans le glossaire, la doc ou le code comme avantage donné à une équipe
  (recherche dans `src/`, `docs/` et la copie locale de kicker-app).
- Seul le score final compte pour l'ELO, avec l'écart de buts (`service/impl/GlobalKickerEloService.java:71-78`), et pour
  la chance de victoire (`service/impl/WinChanceCalculatorServiceDefault.java:46`). Une partie jouée avec un bonus et
  saisie par son score final compte donc aujourd'hui comme une partie sans bonus, et rien ne le signale.
- Le backend exige seulement qu'un des deux scores vaille 10 : il accepte 10-10, 11-10 ou un score sous −10
  (`src/main/java/com/leogouchon/hubscore/kicker_match_service/entity/KickerMatches.java:108`). Les règles du direct
  sont donc plus strictes que la saisie actuelle.
- Le formulaire de kicker-app ne propose que 0 à 10 (copie locale lue au tour 1,
  `src/modules/newMatch/components/matchForm/MatchForm.tsx:181` et `:258`).
- Un match se joue à 2 ou 4 joueurs distincts, jamais 3 (`KickerMatches.java:63-79`). Aucun poste n'est enregistré :
  « joueur 1 » et « joueur 2 » n'ont pas de sens métier.
- Un utilisateur connecté sans compte hubscore peut enregistrer un match, qui reste alors sans auteur
  (`controller/KickerMatchController.java:108-109`).
- Un match enregistré ne se modifie pas : un admin peut seulement le supprimer (`KickerMatchController.java:143-152`).

## Questions ouvertes

Aucune.
