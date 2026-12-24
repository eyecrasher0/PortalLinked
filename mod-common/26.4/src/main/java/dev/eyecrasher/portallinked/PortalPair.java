// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public record PortalPair(NativePortal departure, NativePortal arrival) {
    public static final String KEY = "portallinked:last_crossing";
    public static final String OLDER_KEY = "portallinked:older_crossings";
    /** Enough for a busy Nether hub while keeping player data small. */
    public static final int LIMIT = 16;

    public PortalPair {
        if (departure == null || arrival == null || departure.world().equals(arrival.world()))
            throw new IllegalArgumentException("Portal pair");
    }

    public Optional<NativePortal> returnPortal(NativePortal entered, String targetWorld) {
        return arrival.equals(entered) && departure.world().equals(targetWorld) ? Optional.of(departure) : Optional.empty();
    }

    public void write(ValueOutput output) {
        writeValue(output.child(KEY));
    }

    private void writeValue(ValueOutput value) {
        value.putInt("version", 1);
        departure.write(value.child("departure"));
        arrival.write(value.child("arrival"));
    }

    public static PortalPair read(ValueInput input) {
        return input.child(KEY).map(PortalPair::readValue).orElse(null);
    }

    public static void writeOlder(ValueOutput output, List<PortalPair> pairs) {
        if (pairs.isEmpty()) return;
        var list = output.childrenList(OLDER_KEY);
        pairs.forEach(pair -> pair.writeValue(list.addChild()));
    }

    public static List<PortalPair> readOlder(ValueInput input) {
        return input.childrenListOrEmpty(OLDER_KEY).stream().map(PortalPair::readValue)
                .filter(pair -> pair != null).limit(LIMIT - 1).toList();
    }

    /** Keep earlier crossings except the one this newest pair replaces at the same arrival portal. */
    public static List<PortalPair> older(PortalPair latest, PortalPair previous, List<PortalPair> older) {
        List<PortalPair> kept = new ArrayList<>();
        if (previous != null && !previous.arrival.equals(latest.arrival)) kept.add(previous);
        for (PortalPair pair : older)
            if (kept.size() < LIMIT - 1 && !pair.arrival.equals(latest.arrival)
                    && kept.stream().noneMatch(other -> other.arrival.equals(pair.arrival))) kept.add(pair);
        return List.copyOf(kept);
    }

    private static PortalPair readValue(ValueInput value) {
        try {
            if (value.getInt("version").orElseThrow() != 1) return null;
            return new PortalPair(NativePortal.read(value.child("departure").orElseThrow()),
                    NativePortal.read(value.child("arrival").orElseThrow()));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return null;
        }
    }
}
