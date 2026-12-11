# Ajouter un succès

Ajouter un succès au catalogue : une règle et ses tests, sans migration ni changement de la mécanique. Fonctionnement
des succès : [../architecture/achievements.md](../architecture/achievements.md) ; pourquoi ce modèle :
[l'ADR 0008](../decisions/0008-succes.md).

## Fichiers clés

- `src/main/java/com/leogouchon/hubscore/kicker_match_service/service/achievement/` : `AchievementRule` et une
  classe `<Succès>AchievementRule` par succès (`WinsAchievementRule` est le modèle le plus simple).
- `src/test/java/com/leogouchon/hubscore/testutil/TestPlayedMatches.java` : historique en mémoire pour les tests.
- `src/test/java/com/leogouchon/hubscore/kicker_match_service/service/achievement/AchievementCatalogTests.java` :
  l'ordre du catalogue.

## Avant de commencer

La règle ne lit que `PlayerHistory` : les matchs du joueur (date, scores, partenaire, adversaires, ELO global après le
match) et ses podiums de saisons terminées. **Si le succès demande une autre donnée** (ELO saisonnier de chaque
match, série en cours, donnée d'un autre domaine), ce n'est plus un simple ajout : les deux requêtes d'historique
(`findMatchHistoryByPlayerIdIn` et `findAllMatchHistory` de `KickerEloRepository`, à modifier ensemble, sinon une
règle verrait la donnée après un match et pas au rattrapage), le service d'évaluation et peut-être ses déclencheurs
changent. Cadre-le et planifie-le comme une évolution de la
mécanique (`/gouchon:feature`).

## Checklist

1. [ ] **Code et seuils** décidés dans le brief : un code stable en `SCREAMING_SNAKE_CASE` (envoyé au front, il ne
       change plus) et des seuils strictement croissants.
2. [ ] **La règle** : une classe `<Succès>AchievementRule` dans `service/achievement/`, `@Component` et
       `@Order(n)` (sa place dans le catalogue et dans la réponse de l'API ; les succès existants vont de 10 en 10).
       `measure` renvoie la valeur actuelle et ses pas datés, non décroissants ; la mécanique en déduit les niveaux.

    ```java
    @Component
    @Order(20)
    public class WinsAchievementRule implements AchievementRule {
        @Override
        public AchievementProgress measure(PlayerHistory history) {
            List<AchievementStep> steps = new ArrayList<>();
            for (PlayedMatch match : history.matches()) {
                if (match.won()) {
                    steps.add(new AchievementStep(match.playedAt(), steps.size() + 1));
                }
            }
            return new AchievementProgress(steps.size(), steps);
        }
    }
    ```

3. [ ] **Son test** `<Succès>AchievementRuleTests`, sans Spring, sur un historique construit avec `TestPlayedMatches`
       (`playedMatch`, `at`) : date du niveau franchi au bon match, valeur d'un historique vide, cas limites du
       succès.
4. [ ] **Catalogue** : ajouter la règle et son code à `AchievementCatalogTests.should_list_catalogue_in_order`. Un code
       en double ou des seuils mal ordonnés empêchent l'application de démarrer.
5. [ ] **Pas de migration** : le code est un texte libre en base. Au déploiement, le rattrapage du démarrage attribue
       le succès sur tout l'historique, avec ses dates.
6. [ ] **Doc** : la ligne du succès dans le tableau du catalogue de
       [../architecture/achievements.md](../architecture/achievements.md#catalogue-et-règles), et le terme dans le
       [glossaire](../glossary.md#succès) s'il est nouveau.
7. [ ] **Prévenir kicker-app** : libellé et icône du nouveau code. D'ici là, kicker-app ignore le code inconnu.
8. [ ] `./mvnw -B test` avec Docker démarré : `BUILD SUCCESS`, aucun test ignoré.

## Modifier ou retirer un succès

- **Changer des seuils** : modifier la règle ; le rattrapage réaligne les niveaux (redatés, ajoutés ou retirés).
- **Retirer un succès** : supprimer la règle ; le rattrapage supprime ses lignes en base. Prévenir kicker-app.
- **Ne pas renommer un code** : pour la base, c'est un retrait suivi d'un ajout (les dates sont recalculées sur
  l'historique), mais kicker-app ne reconnaît plus le code. Si c'est inévitable, se coordonner avec kicker-app.
