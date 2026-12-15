package dev.veryue.citaoub.plan;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

public record Roster(Map<Role, List<ModuleRule>> groups, int gapSize) {
    public static Roster forCourt(List<ModuleRule> rules, boolean inner) {
        var grouped = rules.stream().filter(b -> b.eligible(inner))
                .sorted(Comparator.comparingInt(ModuleRule::order).thenComparing(ModuleRule::id))
                .collect(Collectors.groupingBy(ModuleRule::role, () -> new EnumMap<>(Role.class), Collectors.toUnmodifiableList()));
        int gap = grouped.getOrDefault(Role.COMPACT, List.of()).stream().mapToInt(ModuleRule::minimumGap).min().orElse(0);
        return new Roster(Map.copyOf(grouped), gap);
    }

    public List<ModuleRule> choices(Role role) {
        return groups.getOrDefault(role, List.of());
    }

    public List<ModuleRule> businesses() { return choices(Role.BUSINESS); }
    public List<ModuleRule> homes() { return choices(Role.HOUSE); }
    public List<ModuleRule> compact() { return choices(Role.COMPACT); }

    public boolean empty() {
        return businesses().isEmpty() && homes().isEmpty() && compact().isEmpty();
    }

    public ModuleRule pick(Role role, SplittableRandom random) {
        return pick(choices(role), random);
    }

    public static ModuleRule pick(List<ModuleRule> choices, SplittableRandom random) {
        if (choices.isEmpty()) return null;
        if (choices.size() == 1) return choices.getFirst();
        int total = 0;
        for (var rule : choices) total = Math.addExact(total, rule.part().weight());
        int draw = random.nextInt(total);
        for (var rule : choices) {
            draw -= rule.part().weight();
            if (draw < 0) return rule;
        }
        throw new IllegalStateException("Invalid module weights");
    }

    public ModuleRule attachment(Role role, String side, int width, int depth,
                                 Map<String, Integer> overrides, SplittableRandom random) {
        var eligible = choices(role).stream().filter(rule -> rule.part().fits(width, depth)
                && (rule.part().side().equals("either") || rule.part().side().equals(side))).toList();
        var choice = pick(eligible, random);
        return choice != null && random.nextInt(100) < choice.chance(overrides) ? choice : null;
    }
}
