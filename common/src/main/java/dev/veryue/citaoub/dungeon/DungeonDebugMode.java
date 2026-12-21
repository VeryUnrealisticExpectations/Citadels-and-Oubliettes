package dev.veryue.citaoub.dungeon;

import java.util.Locale;

public enum DungeonDebugMode {
    OFF, BOUNDS, SHELL, BOTH;

    public String command() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean showsShell() {
        return this == SHELL || this == BOTH;
    }
}
