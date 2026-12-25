// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.PortalInfo;

public interface PlayerLinkData {
    PortalPair portallinked$getPair();
    void portallinked$setPair(PortalPair pair);
    /** Earlier crossings, newest first, without the latest pair. */
    List<PortalPair> portallinked$getOlder();
    void portallinked$setOlder(List<PortalPair> pairs);
    PendingTrip portallinked$getPending();
    void portallinked$setPending(PendingTrip trip);
    PendingTrip portallinked$getActive();
    void portallinked$setActive(PendingTrip trip);

    record PendingTrip(NativePortal departure, ServerLevel sourceLevel, ServerLevel targetLevel,
            PortalInfo transition, long generation) {}
}
