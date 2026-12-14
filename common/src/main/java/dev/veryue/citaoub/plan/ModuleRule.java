package dev.veryue.citaoub.plan;

import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** A placement rule. Shape IDs identify the actual geometry, even when a fallback wins. */
public record ModuleRule(String id, String courtyard, int order, int chance,
                       int maxCount, int clearance, boolean afterMarket, boolean countsTowardMinimum,
                       Footprint primary, List<Alternative> alternatives, PartSettings part) {
    public ModuleRule {
        alternatives = List.copyOf(alternatives);
    }

    public Role role() {
        return primary.role();
    }

    public boolean eligible(boolean inner) {
        return courtyard.equals("both") || courtyard.equals(inner ? "inner" : "outer");
    }

    public int chance(Map<String, Integer> overrides) {
        return overrides.getOrDefault(id, chance);
    }

    public Footprint fallback(SplittableRandom random) {
        if (alternatives.isEmpty()) return null;
        int total = 0;
        for (var alternative : alternatives) total += alternative.weight();
        int pick = random.nextInt(total);
        for (var alternative : alternatives) {
            pick -= alternative.weight();
            if (pick < 0) return alternative.shape();
        }
        throw new IllegalStateException("Invalid pool for " + id);
    }

    public int minimumGap() {
        int width = Math.min(primary.width(), primary.depth());
        for (var alternative : alternatives) {
            width = Math.min(width, Math.min(alternative.shape().width(), alternative.shape().depth()));
        }
        return width + 2 * clearance;
    }
}
