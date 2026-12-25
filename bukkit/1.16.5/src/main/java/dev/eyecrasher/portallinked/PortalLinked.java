// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One successful crossing. Each player keeps a short, newest-first list of them. */
final class PortalLinked {
    /** Enough for a busy Nether hub while keeping player data small. */
    static final int LIMIT = 16;

    private final PortalRef departure;
    private final PortalRef arrival;

    public PortalLinked(PortalRef departure, PortalRef arrival) {
        Objects.requireNonNull(departure);
        Objects.requireNonNull(arrival);
        if (departure.world().equals(arrival.world())) throw new IllegalArgumentException("Same world");

        this.departure = departure;
        this.arrival = arrival;
    }

    public PortalRef departure() { return departure; }
    public PortalRef arrival() { return arrival; }
    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof PortalLinked)) return false;
        PortalLinked value = (PortalLinked) other;
        return java.util.Objects.equals(departure, value.departure) && java.util.Objects.equals(arrival, value.arrival);
    }
    @Override public int hashCode() { return java.util.Objects.hash(departure, arrival); }
    @Override public String toString() { return "PortalLinked[" + "departure=" + departure + ", " + "arrival=" + arrival + "]"; }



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
        return Collections.unmodifiableList(links);
    }
}
