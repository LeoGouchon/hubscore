# Tours de questions : Succès

## Demande

Reprise du cadrage de la feature « Succès » avec la version 0.4.0 de la skill `gouchon:cadrer` (personas) :

> refais le cadrage avec la nouvelle version du skill

La demande d'origine n'a pas été conservée telle quelle. Elle est résumée par la section **Besoin** du brief validé le
2026-11-30 (commit `e9e5e58`) :

> Les joueurs n'ont aujourd'hui que l'ELO et le classement pour mesurer leur parcours. On veut des **succès** : des
> objectifs à seuils fixes (jamais des pourcentages), découpés en **niveaux de succès**, obtenus automatiquement à
> partir des matchs (gagner des matchs, finir sur le podium d'une saison…). Un succès obtenu ne se perd pas en jouant.
>
> Cette branche pose la **mécanique générique** des succès et sept premiers succès, qui servent d'exemple et de
> structure : les succès suivants arriveront chacun sur leur propre branche et n'ajouteront qu'une règle et ses tests.

## Point de départ

Le brief validé `specs/achievement/1-brief.md` (commit `e9e5e58`) et l'[ADR 0008](../../../docs/decisions/0008-succes.md)
comptent comme **tranchés** : leurs règles, leur contrat d'API et leurs **Décisions** sont des réponses de
l'utilisateur. Une persona ne repose une question déjà tranchée que si le code la contredit (la branche a été rebasée
sur #60 depuis : recalcul de l'ELO en mémoire, façade `KickerEloRecalculationService`) ou s'il manque une branche de
l'arbre. Le plan `2-plan.md` (brouillon) n'est pas une source de décision.

## Personas

- **Métier** : besoin, scénarios, rôles, règles métier, hors périmètre, vocabulaire.
- **Tech** : existant réutilisable, données et contrats, conventions, décision structurante ; branches du profil
  **Contrat d'API** et **Données**.
- **QA** : états et erreurs, cas limites, tests, critères d'acceptation et leurs preuves.
- **Sécurité** : droits refusés, données sensibles, exposition, entrées non fiables ; branche du profil **Sécurité**.

Pas d'UX : aucune interface dans ce dépôt (l'écran des succès vit dans kicker-app, hors périmètre).

## Tour 1

> **[Métier] - Q1 · Glossaire : Succès, Niveau de succès, Podium de saison** [glossaire]
> Le glossaire est en retard sur le brief validé sur trois points : (1) « Succès » dit « seule une correction de
> l'historique (match supprimé) le retire », alors que le brief retire aussi un niveau après un recalcul de l'ELO et
> quand le catalogue change au déploiement (seuil relevé, succès retiré) ; (2) « Niveau de succès » se définit avec
> « palier », que la même entrée classe _À éviter_ ; (3) la 3e place du « Podium de saison » n'a pas de nom, alors que
> le catalogue dit « Troisième de saison ».
>
> - **a. Réaligner les trois entrées sur le brief** : Succès : « … Jouer ne fait jamais perdre un succès obtenu ; il
>   n'est retiré que s'il n'est plus mérité, après une correction de l'historique (match supprimé, recalcul de l'ELO)
>   ou un changement du catalogue au déploiement (seuil relevé, succès retiré). » ; Niveau de succès : « Un niveau de
>   succès correspond à un seuil fixe d'un succès (par exemple 10, puis 25 victoires). Le niveau de succès d'un joueur
>   est le plus haut niveau dont il a atteint le seuil, 0 s'il n'en a atteint aucun. » ; Podium de saison : « … 2e
>   (vice-champion) et 3e (troisième de saison) … ». Aucune règle ne change.
> - **b. Garder « seule une correction de l'historique le retire »** et ne corriger que (2) et (3) : un seuil relevé ou
>   un succès retiré du catalogue ne retire plus rien, ce qui revient sur « le rattrapage réaligne les niveaux » et
>   complique le rattrapage.
>
> 👉 **Reco : a**, le brief et l'ADR ont déjà tranché ; le glossaire n'a simplement pas suivi.

✅ a. Glossaire réaligné.

> **[Métier, Tech, QA] - Q2 · Joueurs réévalués après une correction** [glossaire]
> Scénario : un admin supprime un match entre A et B. C n'a pas joué ce match, mais a affronté A ensuite. Son ELO après
> chaque match est recalculé et son Sommet d'ELO peut baisser. Le classement d'une saison terminée peut aussi changer
> pour des joueurs absents du match. Le brief réévalue « les joueurs dont l'historique change » : C en fait-il partie ?
> Et un recalcul de l'ELO sans aucun changement réévalue-t-il quelqu'un ?
>
> - **a. Tous les joueurs après une correction** (suppression ou recalcul), comme le rattrapage : C est couvert, et un
>   recalcul admin sert aussi de rattrapage à la demande. Coût du même ordre que le recalcul de l'ELO.
> - **b. Les joueurs dont une valeur mesurée change** (joueurs du match supprimé, joueurs dont l'ELO global ou la place
>   au podium change) : moins de travail, mais chaque cas de détection doit être prouvé, et un recalcul sans changement
>   ne répare rien.
> - **c. Seulement les joueurs du match supprimé** : C garde un niveau qui n'est plus mérité jusqu'au prochain
>   déploiement, ce qui contredit « les dates suivent l'historique corrigé ».
>
> 👉 **Reco : a**, la seule option à la fois juste dans tous les cas et simple à prouver.

✅ a. Tous les joueurs après une correction (suppression ou recalcul).

> **[Tech] - Q3 · Point d'entrée unique des écritures de match** [convention]
> La convention veut que toute écriture de match passe par la façade du recalcul de l'ELO, qui enchaîne les données
> dérivées (ELO global, saisonnier, rafraîchissement de la vue). La création d'un match ne le fait pas encore (dette
> P2). Les succès sont une nouvelle donnée dérivée, à déclencher après la création, la suppression et le recalcul. Où
> branche-t-on ce déclenchement ?
>
> - **a. Faire passer la création par la façade dans cette branche (dette P2 soldée)** : la façade devient le seul
>   endroit qui déclenche ELO, succès et vue ; le suivi de l'ADR 0008 est garanti par construction. Coût : on touche au
>   calcul de l'ELO à la création, déjà couvert par les tests, quelques dizaines de lignes en plus.
> - **b. Ajouter l'appel des succès à côté des appels existants** : diff plus petit, mais deux points de déclenchement
>   et un pattern listé en dette recopié : écart à accepter explicitement.
>
> 👉 **Reco : a**, la dette interdit de recopier ce pattern, et un seul point évite qu'un futur chemin oublie les succès.

✅ a. Création par la façade (dette P2 soldée dans cette branche).

> **[Tech, QA] - Q4 · Transaction de la réévaluation après une correction**
> La suppression d'un match et le recalcul tiennent dans une seule transaction : si le recalcul échoue, le match n'est
> pas supprimé. Le brief ne dit pas ce qui se passe quand la réévaluation des succès échoue après une correction. Autre
> contrainte : le classement de saison affiché lit la vue matérialisée, rafraîchie seulement après le commit.
>
> - **a. Dans la même transaction que la correction** : tout ou rien. Un échec annule la suppression, l'admin réessaie,
>   les succès ne sont jamais en décalage. Le podium ne peut pas lire la vue (encore périmée) : la règle du classement
>   de saison est réécrite pour les succès, avec un test PostgreSQL qui la compare au classement affiché.
> - **b. Après le commit, une fois la vue rafraîchie** : on réutilise le classement affiché. La suppression reste acquise
>   même si les succès échouent (erreur journalisée) ; ils restent faux jusqu'au prochain démarrage ou à la prochaine
>   correction.
>
> 👉 **Reco : a**, cohérent avec le tout-ou-rien de #60 et l'ADR 0008 ; l'écart entre les deux classements est surveillé
> par un test.

✅ a. Même transaction que la correction : tout ou rien.

> **[Tech] - Q5 · Valeur actuelle : stockée ou calculée à la lecture** [ADR]
> `currentValue` est renvoyé pour chaque succès. Pour les podiums, le calculer à la lecture demande le classement de
> toutes les saisons terminées à chaque fiche (coût écarté par l'ADR 0008, option 2). Le nombre de niveaux ne suffit
> pas : 4 titres de champion donnent le niveau 3, pas la valeur 4.
>
> - **a. Stockée par joueur et par succès, mise à jour à chaque évaluation avec les niveaux** : lecture en une ou deux
>   requêtes simples, table générique, un nouveau succès n'ajoute rien côté lecture. Limite : à jour depuis la dernière
>   évaluation seulement. Complète l'ADR 0008.
> - **b. Calculée à la lecture par chaque règle** : toujours à jour, mais chaque règle porte sa requête de lecture, et
>   pour les podiums il faut recalculer les classements à chaque fiche ou stocker quand même les places.
>
> 👉 **Reco : a**, prolongement naturel de l'ADR 0008.

✅ a. Valeur actuelle stockée ; ADR 0008 complété.

> **[Tech] - Q6 · Déclenchement de la fin de saison**
> Aucune tâche planifiée n'existe (`@EnableScheduling` actif sans tâche, dette P3). Un seul conteneur en production.
> Comment le podium d'une saison terminée est-il attribué ?
>
> - **a. Une tâche planifiée régulière (par exemple toutes les heures)** : attribue le podium des saisons terminées pas
>   encore traitées, idempotente ; visible au plus une heure après la frontière ; indépendante du fuseau ; un arrêt est
>   couvert par le rattrapage au démarrage. Première tâche planifiée du projet.
> - **b. À la première évaluation après la frontière** (premier match de la saison suivante, ou démarrage) : pas de
>   tâche, mais le scénario 4 « dès le début » devient « au premier match » ; la date reste la frontière.
> - **c. Une tâche à l'heure exacte de la frontière** (minuit le 1er jour du trimestre, fuseau de la JVM) : immédiate,
>   mais calée sur le fuseau de la JVM (à changer avec la dette) et manquée si l'API est arrêtée à ce moment.
>
> 👉 **Reco : a**, respecte le scénario 4 sans dépendre du fuseau ni de la disponibilité de l'API à un instant précis.

✅ a, avec une réserve : « un cron toutes les heures peut être trop ? ». Réponse du PO : un passage horaire sans saison à
attribuer ne fait qu'une vérification légère (la saison précédente a-t-elle déjà son podium ?) ; l'attribution elle-même
n'a lieu qu'une fois par trimestre. Fréquence retenue : toutes les heures, sauf avis contraire de l'utilisateur.

> **[Tech] - Q7 · Échec du rattrapage au démarrage**
> Le rattrapage tourne à chaque démarrage (conteneur unique en `restart: unless-stopped`), avec le même verrou que le
> recalcul : pendant qu'il tourne, une création de match attend. Que se passe-t-il s'il échoue ?
>
> - **a. Erreur journalisée, l'API démarre quand même** : les succès gardent leur état précédent jusqu'au prochain
>   démarrage ou à la prochaine correction.
> - **b. L'API refuse de démarrer** : base toujours alignée, mais un bug de succès bloque l'enregistrement des matchs et
>   le conteneur redémarre en boucle.
>
> 👉 **Reco : a**, un problème de succès ne doit jamais empêcher d'enregistrer un match.

✅ a. Erreur journalisée, l'API démarre.

> **[QA] - Q8 · Échec d'une attribution automatique**
> Le brief dit qu'un échec de l'évaluation « ne doit pas faire perdre un match enregistré ni le laisser à moitié
> écrit ». Il ne dit pas ce que voit le client, ni ce qui se passe si l'attribution de fin de saison ou le rattrapage
> échoue, ni quand l'écart se répare. Le cas arrive sur une panne, mais aussi quand un même joueur est enregistré deux
> fois en même temps (par compte et par code d'accès).
>
> - **a. Ne rien bloquer, réparer au prochain déclenchement** : `201`, l'API démarre, l'échec est journalisé. L'écart
>   se répare à la prochaine évaluation qui touche le joueur ou la saison (son prochain match, qui repart de tout son
>   historique ; pour un podium, le prochain match enregistré), à un recalcul admin ou au prochain démarrage.
> - **b. Ne rien bloquer, réparer seulement par un recalcul admin ou au prochain démarrage** : plus simple, mais un
>   niveau ou un podium peut manquer des semaines.
> - **c. Bloquer le démarrage si le rattrapage échoue**, le reste comme en a : un déploiement cassé se voit tout de
>   suite, mais une panne des succès rend toute l'API indisponible.
>
> 👉 **Reco : a**, une fonctionnalité annexe ne doit bloquer ni l'enregistrement des matchs ni l'API.

✅ a. Ne rien bloquer, réparer au prochain déclenchement.

> **[QA] - Q9 · Preuve en conditions réelles du podium**
> Une fin de saison ne se provoque pas en local : horloge réelle, date du match fixée par le serveur. Comment prouver
> « à la fin d'une saison, son podium obtient son succès » ?
>
> - **a. Tests automatisés et podiums du seed** : passage de saison prouvé par des tests à horloge fixée ; en conditions
>   réelles, après `make rebuild`, comparer les podiums du seed au classement
>   `GET /api/v1/kicker/stats/season/{year}/{quarter}` (T1 2026 un seul classé, T2 et T3 podium complet, rien pour T4
>   en cours, dates au 1er jour du trimestre suivant à `00:00:00Z`). Plus une ligne de checklist : vérifier en
>   production le podium du T4 2026 après le 1er janvier 2027.
> - **b. Horloge décalable en dev** : une propriété avance l'horloge pour provoquer une fin de saison en local ; preuve
>   complète, mais du code qui ne sert qu'à la vérification.
> - **c. Attendre la vraie fin de saison** (1er janvier 2027) avant de livrer : la PR attend trois semaines.
>
> 👉 **Reco : a**, la règle est prouvée sur de vraies données, et son déclenchement par des tests, sans code dédié.

✅ a. Tests à horloge fixée, podiums du seed, ligne de checklist pour le T4 2026 en production.

> **[QA] - Q10 · Preuve de « ajouter un succès = une règle et ses tests »**
> Ce critère d'acceptation n'a pas de preuve. Comment le prouver ?
>
> - **a. Un test avec une règle fictive** : ajoutée au catalogue dans le test seul ; vérifie qu'elle est évaluée,
>   enregistrée (sur PostgreSQL, sans migration) et renvoyée par l'endpoint. Preuve automatique, vraie pour les
>   branches suivantes.
> - **b. Une revue de code à la vérification** : checklist ; pas de code de test en plus, mais preuve par jugement.
>
> 👉 **Reco : a**, c'est la promesse structurante de la branche.

✅ a. Test avec une règle fictive.

> **[Sécurité, Tech] - Q11 · Message d'erreur d'un identifiant mal formé** [convention]
> Le brief fixe un `400` pour un `playerId` mal formé. Aujourd'hui, le gestionnaire d'erreurs renvoie le message brut
> de Spring, qui cite des classes Java et répète la valeur saisie. Sur cette route publique, un anonyme le verrait,
> alors que la convention interdit tout détail interne dans une réponse.
>
> - **a. Message générique pour un paramètre mal typé, ajouté dans cette branche** : `400` au format commun, message
>   sans détail interne (« Invalid parameter » et le nom du paramètre). Vaut pour tout endpoint à paramètre typé : le
>   statut ne change pas, seul le texte change. L'inattendu en `400` brut reste une dette P1.
> - **b. Laisser le gestionnaire tel quel** : aucun code partagé touché, mais la route publique expose le message brut :
>   écart accepté.
> - **c. Corriger aussi le filet général (inattendu → `500` générique)** : conformité complète, mais le statut de toutes
>   les erreurs non nommées change (« joueur introuvable » de la fiche de stats passerait de `400` à `500`) : hors
>   périmètre, kicker-app risque de casser.
>
> 👉 **Reco : a**, la convention l'emporte pour le nouveau code, et seul le texte d'un `400` existant change.

✅ a. Message générique pour un paramètre mal typé.

## Tour 2

Métier, QA et Sécurité : `Aucune question.`

> **[Tech] - Q12 · Ce que fait un passage de la tâche horaire de fin de saison**
> La réponse au tour 1 Q6 présente chaque passage comme une vérification légère : « la saison précédente a-t-elle déjà
> son podium ? ». Mais avec le stockage retenu (niveaux obtenus et valeur actuelle), rien ne permet de répondre. Un
> podium ne crée pas toujours un niveau : un 4e titre fait passer la valeur de 3 à 4 sans franchir de seuil (1, 2, 3, 5,
> 8). Et une saison sans joueur classé n'a jamais de podium. Par ailleurs, la réponse retenue au tour 1 Q8 répare un
> podium manqué « au prochain match enregistré ». Or l'ADR 0008 limite l'évaluation après un match aux joueurs du match.
>
> - **a. Réévaluer à chaque passage le podium de la dernière saison terminée** : chaque passage reclasse les saisons
>   terminées et met à jour la valeur et les niveaux des joueurs classés de la dernière. Relancer ne change rien, et
>   aucune donnée n'est ajoutée. Un podium manqué se répare au passage suivant, dans l'heure : l'évaluation après un
>   match reste limitée à ses joueurs, comme le dit l'ADR 0008, et la phrase de Q8 devient « pour un podium, le passage
>   horaire suivant ». Coût : quelques classements de saison par heure, quelques millisecondes à ce volume.
> - **b. Stocker une marque « dernière saison attribuée »** : un passage sans nouvelle saison se limite à une lecture.
>   Mais c'est une donnée de plus à tenir juste : une correction et le rattrapage doivent la mettre à jour, et une
>   saison sans joueur classé doit aussi être marquée. Un podium manqué ne se répare alors qu'au démarrage ou à une
>   correction, sauf à ajouter un contrôle de plus.
>
> 👉 **Reco : a**, aucune donnée en plus, la réparation tient dans l'heure, et l'ADR 0008 reste vrai tel qu'il est écrit.

✅ a. Chaque passage réévalue le podium de la dernière saison terminée ; un podium manqué se répare au passage horaire
suivant (la réponse du PO au tour 1 Q6 sur la « vérification légère » est caduque).

## Tour 3

Métier, Tech, QA et Sécurité : `Aucune question.` Fin du cadrage.
