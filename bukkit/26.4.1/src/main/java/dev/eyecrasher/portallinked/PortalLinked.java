// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One successful crossing. Each player keeps a short, newest-first list of them. */
record PortalLinked(PortalRef departure, PortalRef arrival) {
    /** Enough for a busy Nether hub while keeping player data small. */
    static final int LIMIT = 16;

    PortalLinked {
        Objects.requireNonNull(departure);
        Objects.requireNonNull(arrival);
        if (departure.world().equals(arrival.world())) throw new IllegalArgumentException("Same world");
    }

    Optional<PortalRef> returnPortal(PortalRef entered, UUID targetWorld) {
        return arrival.equals(entered) && departure.world().equals(targetWorld)
                ? Optional.of(departure) : Optional.empty();
    }

    /** The newest crossing wins; an older one through the same arrival portal is replaced. */
    static List<PortalLinked> remember(PortalLinked latest, List<PortalLinked> known) {
        List<PortalLinked> links = new ArrayList<>();
        links.add(latest);
        for (PortalLinked link : known)
            if (links.size() < LIMIT && links.stream().noneMatch(kept -> kept.arrival.equals(link.arrival))) links.add(link);
        return List.copyOf(links);
    }
}
