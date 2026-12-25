// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked.mixin;

import dev.eyecrasher.portallinked.PlayerLinkData;
import dev.eyecrasher.portallinked.PortalLinkedServer;
import dev.eyecrasher.portallinked.PortalPair;
import java.util.Collections;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerPlayer.class)
public abstract class ServerPlayerMixin implements PlayerLinkData {
    @Unique private PortalPair portallinked$pair;
    @Unique private List<PortalPair> portallinked$older = Collections.emptyList();
    @Unique private PendingTrip portallinked$pending;
    @Unique private PendingTrip portallinked$active;
    @Override public PortalPair portallinked$getPair() { return portallinked$pair; }
    @Override public void portallinked$setPair(PortalPair pair) { portallinked$pair = pair; }
    @Override public List<PortalPair> portallinked$getOlder() { return portallinked$older; }
    @Override public void portallinked$setOlder(List<PortalPair> pairs) { portallinked$older = pairs; }
    @Override public PendingTrip portallinked$getPending() { return portallinked$pending; }
    @Override public void portallinked$setPending(PendingTrip trip) { portallinked$pending = trip; }
    @Override public PendingTrip portallinked$getActive() { return portallinked$active; }
    @Override public void portallinked$setActive(PendingTrip trip) { portallinked$active = trip; }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void portallinked$load(CompoundTag input, CallbackInfo callback) {
        portallinked$pair = PortalPair.read(input);
        portallinked$older = PortalPair.readOlder(input);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void portallinked$save(CompoundTag output, CallbackInfo callback) {
        if (portallinked$pair != null) portallinked$pair.write(output);
        PortalPair.writeOlder(output, portallinked$older);
    }

    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void portallinked$respawn(ServerPlayer old, boolean keepEverything, CallbackInfo callback) {
        portallinked$pair = ((PlayerLinkData) old).portallinked$getPair();
        portallinked$older = ((PlayerLinkData) old).portallinked$getOlder();
        portallinked$pending = null; portallinked$active = null;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void portallinked$expire(CallbackInfo callback) { portallinked$pending = null; portallinked$active = null; }

}
