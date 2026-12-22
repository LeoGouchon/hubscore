package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Every achievement rule, in catalogue order ({@code @Order} of each rule). Refuses to start with a duplicate code or
 * thresholds that are not strictly increasing, so that a rule added later is checked without a test of its own.
 */
@Component
public class AchievementCatalog {
    private final List<AchievementRule> rules;

    public AchievementCatalog(List<AchievementRule> rules) {
        List<AchievementRule> sortedRules = new ArrayList<>(rules);
        AnnotationAwareOrderComparator.sort(sortedRules);
        Set<String> codes = new HashSet<>();
        for (AchievementRule rule : sortedRules) {
            if (!codes.add(rule.code())) {
                throw new IllegalStateException("Duplicate achievement code " + rule.code());
            }
            checkThresholds(rule);
        }
        this.rules = List.copyOf(sortedRules);
    }

    public List<AchievementRule> rules() {
        return rules;
    }

    public boolean contains(String code) {
        return rules.stream().anyMatch(rule -> rule.code().equals(code));
    }

    private static void checkThresholds(AchievementRule rule) {
        List<Integer> thresholds = rule.thresholds();
        if (thresholds.isEmpty()) {
            throw new IllegalStateException("Achievement " + rule.code() + " has no threshold");
        }
        for (int index = 1; index < thresholds.size(); index++) {
            if (thresholds.get(index) <= thresholds.get(index - 1)) {
                throw new IllegalStateException(
                        "Thresholds of achievement " + rule.code() + " must be strictly increasing");
            }
        }
    }
}
