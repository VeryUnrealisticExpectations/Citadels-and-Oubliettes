package dev.veryue.citaoub.plan;

public record PartSettings(int weight, String side, int minWidth, int minDepth, int keepOffset) {
    public boolean fits(int width, int depth) {
        return width >= minWidth && depth >= minDepth;
    }
}
