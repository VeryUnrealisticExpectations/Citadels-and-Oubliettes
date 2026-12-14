package dev.veryue.citaoub.plan;

import java.util.Locale;

public enum Role {
    HOUSE, COMPACT, BUSINESS,
    WALL, CURVE, CORNER, GATE, TOWER, CLOSER, REAR_CORNER, ATTACHMENT,
    KEEP, LANDING, WELL, MARKET, LAMP;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean ordinary() {
        return this == HOUSE || this == COMPACT || this == BUSINESS;
    }

    public boolean chanceBased() {
        return ordinary() || this == MARKET || this == REAR_CORNER || this == ATTACHMENT;
    }

    public boolean sparse() {
        return this == KEEP || this == CORNER || this == CURVE;
    }
}
