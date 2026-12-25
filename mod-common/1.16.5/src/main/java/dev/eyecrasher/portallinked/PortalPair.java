// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

public final class PortalPair {
    private final NativePortal departure;
    private final NativePortal arrival;

    public PortalPair(NativePortal departure, NativePortal arrival) {
        if (departure == null || arrival == null || departure.world().equals(arrival.world()))
            throw new IllegalArgumentException("Portal pair");

        this.departure = departure;
        this.arrival = arrival;
    }

    public NativePortal departure() { return departure; }
    public NativePortal arrival() { return arrival; }
    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof PortalPair)) return false;
        PortalPair value = (PortalPair) other;
        return java.util.Objects.equals(departure, value.departure) && java.util.Objects.equals(arrival, value.arrival);
    }
    @Override public int hashCode() { return java.util.Objects.hash(departure, arrival); }
    @Override public String toString() { return "PortalPair[" + "departure=" + departure + ", " + "arrival=" + arrival + "]"; }

    public static final String KEY = "portallinked:last_crossing";
    public static final String OLDER_KEY = "portallinked:older_crossings";
    /** Enough for a busy Nether hub while keeping player data small. */
    public static final int LIMIT = 16;



    public Optional<NativePortal> returnPortal(NativePortal entered, String targetWorld) {
        return arrival.equals(entered) && departure.world().equals(targetWorld) ? Optional.of(departure) : Optional.empty();
    }

    public void write(CompoundTag output) { output.put(KEY, writeValue()); }

    private CompoundTag writeValue() {
        CompoundTag value = new CompoundTag();
        value.putInt("version", 1);
        CompoundTag departureTag = new CompoundTag(), arrivalTag = new CompoundTag();
        departure.write(departureTag);
        arrival.write(arrivalTag);
        value.put("departure", departureTag);
        value.put("arrival", arrivalTag);
        return value;
    }

    public static PortalPair read(CompoundTag input) {
        return input.contains(KEY, 10) ? readValue(input.getCompound(KEY)) : null;
    }

    public static void writeOlder(CompoundTag output, List<PortalPair> pairs) {
        if (pairs.isEmpty()) return;
        ListTag list = new ListTag();
        pairs.forEach(pair -> list.add(pair.writeValue()));
        output.put(OLDER_KEY, list);
    }

    public static List<PortalPair> readOlder(CompoundTag input) {
        ListTag list = input.getList(OLDER_KEY, 10);
        List<PortalPair> pairs = new ArrayList<>();
        for (int i = 0; i < list.size() && pairs.size() < LIMIT - 1; i++) {
            PortalPair pair = readValue(list.getCompound(i));
            if (pair != null) pairs.add(pair);
        }
        return pairs;
    }

    /** Keep earlier crossings except the one this newest pair replaces at the same arrival portal. */
    public static List<PortalPair> older(PortalPair latest, PortalPair previous, List<PortalPair> older) {
        List<PortalPair> kept = new ArrayList<>();
        if (previous != null && !previous.arrival.equals(latest.arrival)) kept.add(previous);
        for (PortalPair pair : older)
            if (kept.size() < LIMIT - 1 && !pair.arrival.equals(latest.arrival)
                    && kept.stream().noneMatch(other -> other.arrival.equals(pair.arrival))) kept.add(pair);
        return Collections.unmodifiableList(kept);
    }

    private static PortalPair readValue(CompoundTag value) {
        try {
            if (!value.contains("version", 3) || value.getInt("version") != 1
                    || !value.contains("departure", 10)
                    || !value.contains("arrival", 10)) return null;
            return new PortalPair(NativePortal.read(value.getCompound("departure")),
                    NativePortal.read(value.getCompound("arrival")));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return null;
        }
    }
}
