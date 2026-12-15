package dev.veryue.citaoub.tomb;

import net.minecraft.util.StringRepresentable;

public enum TombKind implements StringRepresentable {
    CAIRN("open_sky_cairn"), CRYPT("cliff_crypt");

    private final String name;

    TombKind(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
