// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.portallinked.mixin;

import com.mojang.brigadier.CommandDispatcher;
import dev.eyecrasher.portallinked.PortalLinkedServer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Register again when vanilla rebuilds its dispatcher during datapack reload. */
@Mixin(value = Commands.class, remap = false)
public abstract class CommandsMixin {
    @Inject(method = "registerVanillaCommands", at = @At("TAIL"))
    private static void portallinked$commands(CommandDispatcher<CommandSourceStack> dispatcher,
            Commands.CommandSelection selection, CommandBuildContext context, CallbackInfo callback) {
        PortalLinkedServer.registerCommands(dispatcher);
    }
}
