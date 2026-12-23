# 0011. Match en direct : journal d'événements en deux tables, envoyé en une fois

- **Statut** : Proposé
- **Date** : 2026-12-23

## Contexte

Un match s'enregistre aujourd'hui une fois terminé, avec ses joueurs et son score. Le match en direct note en plus
chaque but (buteur, poste, moment) et chaque échange de postes. Ces données serviront plus tard à des statistiques qui
ne sont pas encore définies : ce qui n'est pas gardé maintenant sera perdu, et changer de format ensuite demanderait de
migrer les matchs déjà enregistrés.

## Options envisagées

**Format du détail** :

1. **Journal d'événements** : une ligne par match pour le détail général, une ligne par action dans l'ordre. La
   chronologie se lit directement et un type d'action s'ajoute facilement ; le temps joué à chaque poste se calcule
   entre deux échanges.
2. **Une table des buts et une table des périodes de poste** : le temps par poste se lit directement, mais la
   chronologie demande de fusionner deux tables et la base ne garantit pas la continuité des périodes.
3. **Un document JSON par match** : rapide à écrire, mais sans contrôle des joueurs en base et plus lourd à interroger.

**Envoi** :

1. **Une seule fois, à la fin, en REST** : une coupure réseau pendant la partie est sans effet ; pas de suivi à distance.
2. **Un appel REST par action** : suivi et reprise possibles, mais des matchs en cours, des abandons et des droits à
   gérer côté serveur.
3. **WebSocket** : suivi instantané, avec en plus une dépendance, une authentification propre et un réglage de nginx.

## Décision

Nous gardons le détail d'un match en direct dans un **journal d'événements en deux tables** liées au match, reçu **en
une seule fois à la fin de la partie** par l'API REST. Le match lui-même reste un match ordinaire dans `kicker_matches`,
dont le format ne change pas. La raison principale : garder tout ce qui s'est passé, dans l'ordre, sans créer de notion
de match en cours côté serveur.

## Conséquences

- **Positives** : l'ELO, les succès et la vue matérialisée ne changent pas ; un nouveau type d'action s'ajoute sans
  nouvelle table ; un envoi en continu pourra alimenter les mêmes tables plus tard.
- **Négatives / coûts** : personne ne suit le match à distance ; kicker-app garde la partie sur le téléphone jusqu'à la
  confirmation du serveur ; le temps joué à chaque poste demande un calcul.
- **Suivi** : `docs/architecture/` (données et endpoints) à mettre à jour avec la feature.
