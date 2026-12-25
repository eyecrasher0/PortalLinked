// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.bukkit.entity.Player;

/** 1.12 has no PDC. Up to two owned scoreboard tags live in the player's native NBT. */
final class LegacyPlayerData {
    static final String LATEST = "portallinked:last_crossing:";
    static final String OLDER = "portallinked:older_crossings:";
    private LegacyPlayerData() {}

    static byte[] read(Player player, String prefix) {
        List<String> owned = owned(player, prefix);
        if (owned.size() != 1) return null;
        try {
            return Base64.getUrlDecoder().decode(owned.get(0).substring(prefix.length()));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean write(Player player, String prefix, byte[] value) {
        String replacement = prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(value);
        List<String> previous = owned(player, prefix);
        if (previous.contains(replacement)) {
            for (String tag : previous) if (!tag.equals(replacement)) player.removeScoreboardTag(tag);
            return true;
        }
        // At the native 1024-tag limit, reuse a slot already owned by PortalLinked.
        String removed = null;
        if (player.getScoreboardTags().size() >= 1024 && !previous.isEmpty()) {
            removed = previous.get(0);
            player.removeScoreboardTag(removed);
        }
        if (!player.addScoreboardTag(replacement)) {
            if (removed != null) player.addScoreboardTag(removed);
            return false;
        }
        for (String tag : previous) player.removeScoreboardTag(tag);
        return true;
    }

    static void clear(Player player, String prefix) {
        for (String tag : owned(player, prefix)) player.removeScoreboardTag(tag);
    }

    private static List<String> owned(Player player, String prefix) {
        List<String> result = new ArrayList<>();
        for (String tag : player.getScoreboardTags()) if (tag.startsWith(prefix)) result.add(tag);
        return result;
    }
}
