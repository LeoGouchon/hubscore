# 0010. Limitation de débit au reverse proxy nginx (vps-infra)

- **Statut** : Proposé
- **Date** : 2026-12-20

## Contexte

Tant que toutes les routes ne sont pas authentifiées (cible future), plusieurs routes de l'API restent publiques :
les `GET` sous `/api/v1/kicker/**` et `/api/v1/players/**`, et la saisie d'un match par code d'accès
(`POST /api/v1/kicker/matches/public`). Rien ne limitait le nombre de requêtes d'un client. Un script pouvait donc
aspirer les données, saturer la base avec les statistiques (pool de 5 connexions) ou essayer des codes d'accès sans
limite.

En production, l'API tourne en une seule instance derrière un nginx, qui termine le HTTPS et qui est le seul service
exposé du VPS. Sa configuration est dans le dépôt `vps-infra`, et non dans ce dépôt. Elle est déployée à la main.

## Options envisagées

1. **Dans l'application, avec Bucket4j et Caffeine** : un filtre Spring, versionné et testable en MockMvc. Il ajoute
   deux dépendances et un état en mémoire, et l'abus atteint quand même la JVM.
2. **Dans l'application, avec un filtre maison** : aucune dépendance, mais l'algorithme, le nettoyage des IP et la
   concurrence sont à écrire et à maintenir.
3. **Au reverse proxy nginx** (`limit_req`) : rien à coder ni à maintenir dans l'API, et l'abus est arrêté avant
   Java. En contrepartie, la règle vit hors de ce dépôt, elle ne se teste que sur un nginx, et nginx ne distingue pas
   un essai de code raté d'une saisie réussie.
4. **Les deux** : un plafond large au proxy et des règles fines dans l'application. C'est la meilleure défense, avec
   deux endroits à régler.

## Décision

Nous limitons le débit **uniquement au reverse proxy nginx**, dans le bloc `api.hubscore.leogouchon.com` du dépôt
`vps-infra`. L'application ne garde aucun compteur.

- **Limite globale** : toutes les requêtes par IP, sauf les pré-requêtes `OPTIONS`, avec un seuil large (10 requêtes
  par seconde, rafale de 30).
- **Limite stricte** sur `POST /api/v1/kicker/matches/public` : de l'ordre de 10 saisies par minute et par IP, qui
  s'ajoute à la limite globale.
- **Refus** : nginx répond `429` avec un `Retry-After` fixe par zone et un corps au format `ApiErrorResponseDTO`
  ([ADR 0006](0006-format-des-erreurs.md)), lisible par un navigateur sur une autre origine
  (`Access-Control-Allow-Origin: *` sur ces seules réponses d'erreur).

La raison principale : nginx est déjà en place et c'est le seul point d'entrée. Une première protection y coûte
quelques lignes de configuration, sans code ni dépendance. C'est un net progrès par rapport à l'absence totale de
limite.

## Conséquences

- **Positives** : rien à maintenir dans l'API. L'abus est arrêté avant la JVM et la base. Le seuil se règle sans
  redéployer l'image.
- **Négatives / coûts** :
    - En lisant ce dépôt, on ne voit pas la limitation, alors que le contrat de l'API annonce des `429` : la doc
      d'architecture renvoie vers cet ADR.
    - La limite de la saisie par code compte aussi les saisies réussies, pas seulement les échecs.
    - La preuve passe par un banc nginx local dans `vps-infra`, pas par `./mvnw -B test`.
    - Le `Retry-After` est une valeur fixe, que nginx ne calcule pas.
    - Les utilisateurs derrière une même IP partagent la limite.
- **Suivi** :
    - si un besoin plus fin apparaît, comme compter seulement les échecs de code ou appliquer des limites par
      utilisateur connecté, on ajoutera un compteur dans l'application (option 4) ;
    - la question sera revue lors du passage de toutes les routes en authentifié.
