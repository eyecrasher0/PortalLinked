// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

public final class PortalPair {
    public static final String KEY = "portallinked:last_crossing";
    public static final String OLDER_KEY = "portallinked:older_crossings";
    /** Enough for a busy Nether hub while keeping player data small. */
    public static final int LIMIT = 16;
    public final NativePortal departure, arrival;

    public PortalPair(NativePortal departure, NativePortal arrival) {
        if (departure == null || arrival == null || departure.world.equals(arrival.world))
            throw new IllegalArgumentException("Portal pair");
        this.departure = departure; this.arrival = arrival;
    }

    public NBTTagCompound write() {
        NBTTagCompound value = new NBTTagCompound();
        value.setInteger("version", 1); value.setTag("departure", departure.write()); value.setTag("arrival", arrival.write());
        return value;
    }

    public static PortalPair read(EntityPlayer player) {
        return read(stored(player));
    }

    private static PortalPair read(NBTTagCompound value) {
        if (!value.hasKey("version", 3) || value.getInteger("version") != 1
                || !value.hasKey("departure", 10) || !value.hasKey("arrival", 10)) return null;
        try { return new PortalPair(NativePortal.read(value.getCompoundTag("departure")),
                NativePortal.read(value.getCompoundTag("arrival"))); }
        catch (IllegalArgumentException ex) { return null; }
    }

    /** Earlier crossings, newest first, without the latest pair. */
    public static List<PortalPair> older(EntityPlayer player) {
        NBTTagList list = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG).getTagList(OLDER_KEY, 10);
        List<PortalPair> pairs = new ArrayList<>();
        for (int i = 0; i < list.tagCount() && pairs.size() < LIMIT - 1; i++) {
            PortalPair pair = read(list.getCompoundTagAt(i));
            if (pair != null) pairs.add(pair);
        }
        return pairs;
    }

    /** The newest remembered pair whose arrival is the portal this player is leaving through. */
    static PortalPair returning(EntityPlayer player, NativePortal entered) {
        PortalPair latest = read(player);
        if (latest != null && latest.arrival.equals(entered)) return latest;
        for (PortalPair pair : older(player)) if (pair.arrival.equals(entered)) return pair;
        return null;
    }

    public static NBTTagCompound stored(EntityPlayer player) {
        return player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG).getCompoundTag(KEY);
    }

    public static void save(EntityPlayer player, PortalPair pair) {
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        NBTTagList kept = new NBTTagList();
        if (pair != null) {
            // Keep earlier crossings except the one this newest pair replaces at the same arrival portal.
            List<NativePortal> arrivals = new ArrayList<>();
            arrivals.add(pair.arrival);
            List<PortalPair> known = older(player);
            PortalPair previous = read(player);
            if (previous != null) known.add(0, previous);
            for (PortalPair old : known)
                if (arrivals.size() < LIMIT && !arrivals.contains(old.arrival)) { arrivals.add(old.arrival); kept.appendTag(old.write()); }
        }
        if (pair == null) persisted.removeTag(KEY); else persisted.setTag(KEY, pair.write());
        if (kept.tagCount() == 0) persisted.removeTag(OLDER_KEY); else persisted.setTag(OLDER_KEY, kept);
        data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
    }

    public static void copy(EntityPlayer original, EntityPlayer replacement) {
        NBTTagCompound source = original.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!source.hasKey(KEY, 10) && !source.hasKey(OLDER_KEY, 9)) return;
        NBTTagCompound data = replacement.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (source.hasKey(KEY, 10)) persisted.setTag(KEY, source.getTag(KEY).copy());
        if (source.hasKey(OLDER_KEY, 9)) persisted.setTag(OLDER_KEY, source.getTag(OLDER_KEY).copy());
        data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
    }
}
