package dev.veryue.citaoub.terrain;

import java.util.Arrays;
import java.util.OptionalInt;
import java.util.function.IntBinaryOperator;

public class SiteSurvey {
    // Shared eligibility keeps a large castle from losing its draw to a smaller footprint.
    public static OptionalInt sample(IntBinaryOperator floor, int cx, int cz, int minimum, int maximum) {
        int center = floor.applyAsInt(cx, cz);
        if (center < minimum || center > maximum) return OptionalInt.empty();
        int[] levels = {center, floor.applyAsInt(cx - 80, cz), floor.applyAsInt(cx + 80, cz),
                floor.applyAsInt(cx, cz - 80), floor.applyAsInt(cx, cz + 80)};
        Arrays.sort(levels);
        if (levels[0] < minimum - 6 || levels[1] < minimum || levels[4] > maximum || levels[4] - levels[0] > 28)
            return OptionalInt.empty();
        return OptionalInt.of(Math.clamp(levels[2], levels[4] - 14, levels[0] + 14));
    }
}
