// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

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
        return input.contains(KEY, Tag.TAG_COMPOUND) ? readValue(input.getCompound(KEY)) : null;
    }

    public static void writeOlder(CompoundTag output, List<PortalPair> pairs) {
        if (pairs.isEmpty()) return;
        ListTag list = new ListTag();
        pairs.forEach(pair -> list.add(pair.writeValue()));
        output.put(OLDER_KEY, list);
    }

    public static List<PortalPair> readOlder(CompoundTag input) {
        ListTag list = input.getList(OLDER_KEY, Tag.TAG_COMPOUND);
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
        return List.copyOf(kept);
    }

    private static PortalPair readValue(CompoundTag value) {
        try {
            if (!value.contains("version", Tag.TAG_INT) || value.getInt("version") != 1
                    || !value.contains("departure", Tag.TAG_COMPOUND)
                    || !value.contains("arrival", Tag.TAG_COMPOUND)) return null;
            return new PortalPair(NativePortal.read(value.getCompound("departure")),
                    NativePortal.read(value.getCompound("arrival")));
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            return null;
        }
    }
}
