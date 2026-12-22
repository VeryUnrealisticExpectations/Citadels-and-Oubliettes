package dev.veryue.citaoub.discovery;

import org.jspecify.annotations.Nullable;

public interface DiscoveryNameHolder {
    @Nullable String discoveryName();

    void assignDiscoveryName(String name);
}
