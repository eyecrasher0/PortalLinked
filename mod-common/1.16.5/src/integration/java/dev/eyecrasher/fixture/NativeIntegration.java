// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 EyeCrasher
package dev.eyecrasher.fixture;

import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import dev.eyecrasher.portallinked.NativePortal;
import dev.eyecrasher.portallinked.PlayerLinkData;
import dev.eyecrasher.portallinked.PortalPair;
import dev.eyecrasher.fixture.mixin.ConnectionAccess;
import dev.eyecrasher.fixture.mixin.PortalContactAccess;
import dev.eyecrasher.fixture.mixin.PlayerListAccess;
import io.netty.channel.embedded.EmbeddedChannel;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.phys.Vec3;

/** Compiled only into the disposable fixture JAR, never the released mod. */
public final class NativeIntegration {
    public static UUID cancelTeleport;
    public static CrossingProbe beforeDimension;
    @FunctionalInterface public interface CrossingProbe { void run(ServerPlayer player) throws Exception; }
    private static boolean ran;
    private static void writeFile(Path path, String value) throws java.io.IOException {
        Files.write(path, value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private static Map<String, Object> settingsMap(Object... entries) {
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) values.put((String) entries[index], entries[index + 1]);
        return values;
    }
    private static final Gson JSON = new Gson();
    private static final UUID PERSIST = UUID.fromString("731e37df-d67b-4bf2-a9bc-123456789002");
    private final List<String> checks = new ArrayList<>();
    private final List<String> replies = new ArrayList<>();
    private final MinecraftServer server;
    private final ServerLevel overworld, nether;

    private NativeIntegration(MinecraftServer server) {
        this.server = server; overworld = server.getLevel(Level.OVERWORLD); nether = server.getLevel(Level.NETHER);
    }

    public static void run(MinecraftServer server) {
        if (ran) return;
        ran = true;
        NativeIntegration test = new NativeIntegration(server);
        String failure = null;
        try {
            if (System.getProperty("portallinked.scenario", "").equals("blocked-return")) test.blockedReturns();
            else if (System.getProperty("portallinked.scenario", "").equals("dimension-identifiers")) test.dimensionIdentifiers();
            else if (System.getProperty("portallinked.phase", "1").equals("2")) test.restart();
            else { test.dimensionIdentifiers(); test.mechanics(); test.administration(); test.persistence(); }
            server.getPlayerList().saveAll();
            server.saveAllChunks(true, true, true);
        } catch (Throwable ex) { ex.printStackTrace(); failure = ex.toString(); }
        try {
            writeFile(java.nio.file.Paths.get("result-" + System.getProperty("portallinked.phase", "1") + ".json"),
                    JSON.toJson(new Outcome(test.checks, failure, test.replies)));
        } catch (Exception ex) { throw new AssertionError(ex); }
        server.halt(false);
    }

    private void netherHub() throws Exception {
        frame(overworld, 400032, 64, 0, Direction.Axis.X, 4, 5);
        frame(overworld, 400000, 64, 0, Direction.Axis.X, 2, 3);
        frame(overworld, 400800, 64, 0, Direction.Axis.X, 2, 3);
        frame(nether, 50000, 64, 0, Direction.Axis.X, 4, 5);
        frame(nether, 50100, 64, 0, Direction.Axis.X, 2, 3);
        ServerPlayer control = bot("HubControl", UUID.randomUUID(), nether, 50000.5, 64, 0.5);
        travel(control);
        check(control.getX() >= 400000 && control.getX() < 400003, "hub control without a journey reaches the neighbor");
        ServerPlayer player = bot("HubProbe", UUID.randomUUID(), overworld, 400032.5, 64, 0.5);
        travel(player);
        relocate(player, nether, 50100.5, 64, 0.5);
        travel(player);
        check(player.level == overworld && player.getX() >= 400800, "hub trip reaches the farm");
        travel(player);
        check(player.level == nether && player.getX() >= 50100, "farm returns to its own hub portal");
        List<PortalPair> older = ((PlayerLinkData) player).portallinked$getOlder();
        CompoundTag saved = new CompoundTag();
        player.saveWithoutId(saved);
        ((PlayerLinkData) player).portallinked$setOlder(java.util.Collections.emptyList());
        player.load(saved);
        check(!older.isEmpty() && older.equals(((PlayerLinkData) player).portallinked$getOlder()), "older crossings survive player NBT");
        CompoundTag legacy = saved.copy();
        legacy.remove(PortalPair.OLDER_KEY);
        ServerPlayer upgraded = make("HubLegacy", UUID.randomUUID(), nether, 50100.5, 64, 0.5);
        upgraded.load(legacy);
        check(pair(player).equals(pair(upgraded)) && ((PlayerLinkData) upgraded).portallinked$getOlder().isEmpty(),
                "player data written by earlier releases still loads");
        relocate(player, nether, 50000.5, 64, 0.5);
        travel(player);
        check(player.level == overworld && player.getX() >= 400032 && player.getX() < 400037,
                "home is still remembered after another hub trip");
        command("portallinked forget", player, true);
        check(pair(player) == null && ((PlayerLinkData) player).portallinked$getOlder().isEmpty(), "forget clears every remembered crossing");
        for (int x = 0; x < PortalPair.LIMIT + 5; x++) {
            NativePortal home = new NativePortal("minecraft:overworld", 0, 64, 0, Direction.Axis.X, 2, 3);
            PortalPair next = new PortalPair(home, new NativePortal("minecraft:the_nether", x * 10, 64, 0, Direction.Axis.X, 2, 3));
            PlayerLinkData data = (PlayerLinkData) upgraded;
            data.portallinked$setOlder(PortalPair.older(next, data.portallinked$getPair(), data.portallinked$getOlder()));
            data.portallinked$setPair(next);
        }
        check(((PlayerLinkData) upgraded).portallinked$getOlder().size() == PortalPair.LIMIT - 1, "remembered crossings stay bounded");
    }

    private void mechanics() throws Exception {
        netherHub();
        blockedReturns();
        adjacentArrival(Direction.Axis.X);
        adjacentArrival(Direction.Axis.Z);
        frame(overworld, 832, 64, 0, Direction.Axis.X, 4, 5);
        frame(overworld, 800, 64, 0, Direction.Axis.X, 2, 3);
        frame(nether, 100, 64, 0, Direction.Axis.Z, 5, 6);
        NativePortal large = NativePortal.at(overworld, new BlockPos(832, 64, 0)).orElseThrow(java.util.NoSuchElementException::new);
        check(large.equals(NativePortal.at(overworld, new BlockPos(835, 68, 0)).orElseThrow(java.util.NoSuchElementException::new)), "whole frame identity");
        frame(overworld, -64, 80, -32, Direction.Axis.X, 21, 21);
        check(NativePortal.at(overworld, new BlockPos(-44, 100, -32)).orElseThrow(java.util.NoSuchElementException::new).width() == 21, "maximum portal and negative coordinates");
        ServerPlayer vanilla = bot("VanillaProbe", UUID.randomUUID(), nether, 100.5, 64, 0.5);
        travel(vanilla);
        check(vanilla.level == overworld && vanilla.getX() < 820, "vanilla control chooses neighboring base");
        ServerPlayer one = bot("PortalOne", UUID.randomUUID(), overworld, 832.5, 64, 0.5);
        ServerPlayer two = bot("PortalTwo", UUID.randomUUID(), overworld, 800.5, 64, 0.5);
        travel(one); travel(two);
        check(one.getLevel() == nether && two.getLevel() == nether, "both players reach shared Nether portal");
        check(pair(one) != null && pair(two) != null && pair(one).arrival().equals(pair(two).arrival()), "successful journeys save per-player pairs");
        relocate(one, nether, 100.5, 65, 4.4);
        travel(one); travel(two);
        check(one.getLevel() == overworld && one.getX() >= 832 && one.getX() < 837, "remembered return fixes neighboring-portal case");
        check(two.getLevel() == overworld && two.getX() >= 800 && two.getX() < 803, "shared portal keeps second player's own destination");
        PortalPair before = pair(one);
        cancelTeleport = one.getUUID();
        attempt(one);
        check(one.getLevel() == overworld && before.equals(pair(one)), "cancelled actual teleport preserves pair");
        cancelTeleport = null;
        travel(one);
        overworld.setBlock(new BlockPos(832, 64, 0), Blocks.AIR.defaultBlockState(), 2);
        travel(one);
        check(one.getLevel() == overworld && one.getX() < 820, "destroyed saved portal falls back to vanilla neighbor");
        frame(overworld, 832, 64, 0, Direction.Axis.X, 4, 5);
        relocate(one, overworld, 832.5, 64, 0.5); travel(one);
        double originalBorder = overworld.getWorldBorder().getSize();
        overworld.getWorldBorder().setSize(1640);
        travel(one);
        check(one.getLevel() == overworld && one.getX() < 820, "border-excluded return uses vanilla lookup");
        overworld.getWorldBorder().setSize(originalBorder);
        frame(nether, 1000, 64, 0, Direction.Axis.X, 2, 3);
        relocate(one, nether, 1000.5, 64, 0.5); travel(one);
        check(one.getLevel() == overworld && Math.abs(one.getX() - 8000) < 140, "new Nether route retains 1:8 scaling and exit creation");
        check(NativePortal.touching(one).isPresent() && pair(one).departure().x() == 1000, "generated exit establishes new pair");
        PortalPair saved = pair(one);
        CompoundTag output = new CompoundTag();
        one.saveWithoutId(output);
        ServerPlayer clone = make("PortalOne", one.getUUID(), overworld, one.getX(), one.getY(), one.getZ());
        clone.load(output);
        check(saved.equals(pair(clone)), "saved player NBT round-trips through native load");
        clone.restoreFrom(one, false);
        check(saved.equals(pair(clone)), "saved pair survives native respawn copy");
        CompoundTag corrupt = output.copy();
        corrupt.getCompound(PortalPair.KEY).putInt("version", 127);
        clone.load(corrupt);
        check(pair(clone) == null, "unsupported persisted version falls back without a link");
        ServerPlayer endPlayer = bot("EndProbe", UUID.randomUUID(), overworld, 832.5, 64, 0.5);
        travel(endPlayer); relocate(endPlayer, overworld, 832.5, 64, 0.5);
        PortalPair endSaved = pair(endPlayer);
        relocate(endPlayer, overworld, 1200.5, 64, .5);
        BlockPos endPosition = endPlayer.blockPosition();
        overworld.setBlock(endPosition, Blocks.END_PORTAL.defaultBlockState(), 2);
        overworld.getBlockState(endPosition).entityInside(overworld, endPosition, endPlayer);
        check(endPlayer.getLevel() == server.getLevel(Level.END)
                && endSaved.equals(pair(endPlayer)), "actual End entrance leaves Nether pair unchanged");
        Pig pig = new Pig(EntityType.PIG, nether); pig.moveTo(100.5, 64, 0.5); nether.addFreshEntity(pig);
        Entity movedPig = transfer(pig);
        check(movedPig != null && movedPig.level == overworld, "actual mob portal travel remains vanilla");
        ItemEntity item = new ItemEntity(nether, 100.5, 64, 0.5, new ItemStack(Items.DIAMOND, 3)); nether.addFreshEntity(item);
        Entity movedItem = transfer(item);
        check(movedItem instanceof ItemEntity && movedItem.level == overworld && ((ItemEntity) movedItem).getItem().getCount() == 3,
                "actual item portal travel preserves items");
    }

    private void adjacentArrival(Direction.Axis axis) throws Exception {
        boolean x = axis == Direction.Axis.X;
        int base = x ? 120032 : 128032, target = base / 8 - 4;
        frame(overworld, x ? base : 8, 64, x ? 8 : base, axis, 4, 8);
        frame(overworld, x ? base - 32 : 12, 64, x ? 12 : base - 32, axis, 4, 8);
        frame(nether, x ? target : 0, 64, x ? 0 : target, axis, 4, 8);
        frame(nether, x ? target : 1, 64, x ? 1 : target, axis, 4, 8);
        check(nether.getBlockState(new BlockPos(x ? target : 0, 64, x ? 0 : target)).is(Blocks.NETHER_PORTAL)
                && nether.getBlockState(new BlockPos(x ? target : 1, 64, x ? 1 : target)).is(Blocks.NETHER_PORTAL),
                "both native arrival planes coexist on axis " + axis);
        ServerPlayer player = bot("Arrival" + axis.name(), UUID.randomUUID(), overworld, x ? base + 2 : 8.1,
                64, x ? 8.1 : base + 2);
        ((SizedPlayer) player).scale(4);
        player.refreshDimensions();
        player.moveTo(x ? base + 2 : 8.1, 64, x ? 8.1 : base + 2);
        check(player.getBoundingBox().getXsize() > 2 && player.getBoundingBox().getYsize() > 7,
                "native arrival probe has actual scale4 bounds on axis " + axis);
        // This is a first journey: native search chooses the arrival without
        // any remembered link. Older engines may select either adjacent plane.
        check(pair(player) == null, "adjacent-arrival control starts without a remembered pair on axis " + axis);
        travel(player);
        int plane = (int) Math.floor(x ? player.getZ() : player.getX());
        check(player.getLevel() == nether && (plane == 0 || plane == 1),
                "native exit reaches one of the adjacent frames on axis " + axis);
        check((x ? pair(player).arrival().z() : pair(player).arrival().x()) == plane,
                "arrival identity follows native feet instead of the overlapping neighboring frame on axis " + axis);
        check((x ? player.getBoundingBox().minZ : player.getBoundingBox().minX) < 1
                        && (x ? player.getBoundingBox().maxZ : player.getBoundingBox().maxX) > 1,
                "large player body overlaps both adjacent arrival planes on axis " + axis);
        ((SizedPlayer) player).scale(1);
        player.refreshDimensions();
        relocate(player, nether, x ? target + 2 : plane + .5, 64, x ? plane + .5 : target + 2);
        travel(player);
        check(player.getLevel() == overworld && Math.abs((x ? player.getX() : player.getZ()) - base) < 3,
                "centered adjacent arrival returns to original base on axis " + axis);
    }

    private void blockedReturns() throws Exception {
        for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z})
            for (boolean homeNether : new boolean[] {false, true}) {
                boolean x = axis == Direction.Axis.X;
                ServerLevel home = homeNether ? nether : overworld, shared = homeNether ? overworld : nether;
                int base = homeNether ? 20004 : 144032;
                int fallback = base - (homeNether ? 8 : 32), other = homeNether ? fallback * 8 : fallback / 8;
                for (ServerLevel level : new ServerLevel[] {home, shared}) {
                    int start = level == home ? fallback - 3 : other - 3, end = level == home ? base + 5 : other + 5;
                    for (int along = start; along <= end; along++) for (int across = -3; across <= 3; across++)
                        for (int y = 64; y <= 74; y++) level.setBlock(new BlockPos(x ? along : across, y, x ? across : along),
                                Blocks.AIR.defaultBlockState(), 18);
                }
                frame(home, x ? base : 0, 64, x ? 0 : base, axis, 2, 3);
                frame(home, x ? fallback : 0, 64, x ? 0 : fallback, axis, 4, 8);
                frame(shared, x ? other : 0, 64, x ? 0 : other, axis, 4, 8);
                ServerPlayer probe = bot("Blocked" + axis + homeNether, UUID.randomUUID(), home,
                        x ? base + 1 : .5, 64, x ? .5 : base + 1);
                travel(probe); travel(probe);
                check(probe.getLevel() == home && Math.abs((x ? probe.getX() : probe.getZ()) - base) < 3,
                        "small unobstructed saved return succeeds on " + axis + " homeNether=" + homeNether);
                travel(probe);
                ((SizedPlayer) probe).scale(4); probe.refreshDimensions();
                probe.moveTo(x ? other + 2 : .5, 64, x ? .5 : other + 2);
                check(probe.getBoundingBox().getXsize() > 2 && probe.getBoundingBox().getYsize() > 7,
                        "blocked-return probe has actual enlarged bounds on " + axis + " homeNether=" + homeNether);
                travel(probe);
                check(probe.getLevel() == home && Math.abs((x ? probe.getX() : probe.getZ()) - fallback) < 4
                        && !probe.getLevel().getBlockCollisions(probe, probe.getBoundingBox()).iterator().hasNext(),
                        "enlarged return falls back to unobstructed native frame on " + axis + " homeNether=" + homeNether);
            }
    }

    private void administration() throws Exception {
        ServerPlayer user = bot("ConfigPlayer", UUID.randomUUID(), overworld, 832.5, 64, 0.5);
        ServerPlayer neighbor = bot("ConfigNeighbor", UUID.randomUUID(), overworld, 800.5, 64, 0.5);
        travel(user); travel(neighbor);
        try {
            command("portallinked forget ConfigNeighbor", user, false);
            throw new AssertionError("ordinary player was allowed an admin command");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException denied) {
            check(pair(user) != null && pair(neighbor) != null, "ordinary player cannot use admin commands");
        }
        command("portallinked status", user, true);
        check(last().equals("PortalLinked: enabled=true, excluded-worlds=[], debug=false."), "admin status reports defaults");
        for (String excluded : java.util.Arrays.asList("", "minecraft:overworld", "minecraft:the_nether")) {
            writeConfig(false, excluded, false); command("portallinked reload", user, true);
            PortalPair before = pair(user);
            unchangedCrossings(user, "disabled mode preserves stored link with exclusions " + excluded);
            for (String invalid : java.util.Arrays.asList("{", "{\"enabled\":null,\"excluded-worlds\":[],\"debug\":false}",
                    "{\"excluded-worlds\":[],\"debug\":false}", "{\"enabled\":true,\"excluded-worlds\":null,\"debug\":false}",
                    "{\"enabled\":true,\"excluded-worlds\":[],\"debug\":null}",
                    "{\"enabled\":\"true\",\"excluded-worlds\":[],\"debug\":false}",
                    "{enabled:true,\"excluded-worlds\":[],\"debug\":false}",
                    "{\"enabled\":true,\"excluded-worlds\":[],\"debug\":false/* invalid comment */}",
                    "{\"enabled\":true,\"excluded-worlds\":[],\"debug\":false} {}")) {
                command("portallinked status", user, true); String status = last();
                writeFile(java.nio.file.Paths.get("config/portallinked.json"), invalid);
                check(command("portallinked reload", user, true) == 0 && last().contains("Previous settings are unchanged"), "invalid reload is reported");
                command("portallinked status", user, true);
                check(last().equals(status) && before.equals(pair(user)), "invalid reload preserves active settings and data");
            }
            writeConfig(true, excluded, false); command("portallinked reload", user, true);
            if (!excluded.isEmpty()) {
                unchangedCrossings(user, "either excluded endpoint skips recording " + excluded);
            }
        }
        writeConfig(true, "", false); command("portallinked reload", user, true);
        PortalPair own = pair(user);
        command("portallinked forget ConfigNeighbor", user, true);
        check(pair(neighbor) == null && own.equals(pair(user)), "forget changes only selected player");
        command("portallinked forget", user, true);
        check(pair(user) == null, "self forget clears saved pair");
    }

    private void dimensionIdentifiers() throws Exception {
        frame(overworld, 176032, 64, 0, Direction.Axis.X, 4, 5);
        frame(overworld, 176000, 64, 0, Direction.Axis.X, 2, 3);
        frame(nether, 22000, 64, 0, Direction.Axis.Z, 5, 6);
        ServerPlayer player = bot("DimensionIds", UUID.randomUUID(), overworld, 176032.5, 64, 0.5);
        travel(player);
        PlayerLinkData data = (PlayerLinkData) player;
        List<String> invalidWorlds = java.util.Arrays.asList(":the_nether", ":overworld", "the_nether", "overworld",
                "minecraft:", "custom_namespace:", ":", "");
        for (String invalid : invalidWorlds) {
            PortalPair before = pair(player);
            boolean[] hook = {false};
            beforeDimension = nativePlayer -> {
                hook[0] = true;
                PlayerLinkData.PendingTrip pending = data.portallinked$getPending();
                PlayerLinkData.PendingTrip active = data.portallinked$getActive();
                check(pending != null || active != null, "native trip is present before invalid dimension reload " + invalid);
                command("portallinked status", player, true); String status = last();
                writeFile(java.nio.file.Paths.get("config/portallinked.json"), JSON.toJson(settingsMap("enabled", false,
                        "excluded-worlds", java.util.Arrays.asList(invalid), "debug", true)));
                check(command("portallinked reload", player, true) == 0 && last().contains("Previous settings are unchanged"),
                        "incomplete dimension reload is rejected " + invalid);
                command("portallinked status", player, true);
                check(last().equals(status) && before.equals(pair(player))
                                && data.portallinked$getPending() == pending && data.portallinked$getActive() == active,
                        "invalid dimension reload preserves settings, pair and trip identity " + invalid);
            };
            travel(player);
            check(hook[0] && NativePortal.touching(player).filter(before.departure()::equals).isPresent()
                    && new PortalPair(before.arrival(), before.departure()).equals(pair(player))
                    && data.portallinked$getPending() == null && data.portallinked$getActive() == null,
                    "pending native crossing still routes and records after invalid dimension reload " + invalid);
        }
        writeConfig(true, "eyecrasher:custom/world", false);
        check(command("portallinked reload", player, true) == 1, "fully qualified custom exclusion reload succeeds");
        command("portallinked status", player, true);
        check(last().equals("PortalLinked: enabled=true, excluded-worlds=[eyecrasher:custom/world], debug=false."),
                "custom dimension exclusion keeps its exact identifier");
        PortalPair before = pair(player);
        travel(player);
        check(new PortalPair(before.arrival(), before.departure()).equals(pair(player)), "custom exclusion leaves standard dimensions active");
        for (String excluded : java.util.Arrays.asList("minecraft:overworld", "minecraft:the_nether")) {
            writeConfig(true, excluded, false);
            check(command("portallinked reload", player, true) == 1, "canonical exclusion reload succeeds " + excluded);
            unchangedCrossings(player, "canonical exclusion preserves saved pair " + excluded);
        }
        writeConfig(false, "", false);
        check(command("portallinked reload", player, true) == 1, "disabled configuration reload succeeds");
        unchangedCrossings(player, "disabled configuration preserves saved pair");
        writeConfig(true, "", false);
        check(command("portallinked reload", player, true) == 1, "valid defaults reload succeeds after dimension checks");
        CompoundTag output = new CompoundTag();
        player.saveWithoutId(output);
        CompoundTag saved = output;
        ServerPlayer clone = make("DimensionIds", player.getUUID(), player.getLevel(), player.getX(), player.getY(), player.getZ());
        clone.load(saved);
        check(pair(player).equals(pair(clone)), "fully qualified endpoint worlds round-trip through native player load");
        for (String endpoint : java.util.Arrays.asList("departure", "arrival"))
            for (String field : java.util.Arrays.asList("world", "x", "y", "z", "axis", "width", "height")) {
                CompoundTag incomplete = saved.copy();
                incomplete.getCompound(PortalPair.KEY).getCompound(endpoint).remove(field);
                clone.load(incomplete);
                check(pair(clone) == null, "missing persisted " + endpoint + " field rejects the link: " + field);
            }
        for (String endpoint : java.util.Arrays.asList("departure", "arrival")) {
            CompoundTag wrongType = saved.copy();
            wrongType.getCompound(PortalPair.KEY).getCompound(endpoint).putDouble("width", 2.0);
            clone.load(wrongType);
            check(pair(clone) == null, "non-integer persisted geometry rejects the link: " + endpoint);
        }
        for (String endpoint : java.util.Arrays.asList("departure", "arrival"))
            for (String invalid : invalidWorlds) {
                clone.load(saved);
                CompoundTag corrupt = saved.copy();
                corrupt.getCompound(PortalPair.KEY).getCompound(endpoint).putString("world", invalid);
                clone.load(corrupt);
                check(pair(clone) == null, "incomplete persisted " + endpoint + " world is rejected " + invalid);
            }
        CompoundTag custom = saved.copy();
        custom.getCompound(PortalPair.KEY).getCompound("departure").putString("world", "eyecrasher:home");
        custom.getCompound(PortalPair.KEY).getCompound("arrival").putString("world", "other_namespace:portals/deep");
        clone.load(custom);
        PortalPair customPair = pair(clone);
        check(customPair != null && customPair.departure().world().equals("eyecrasher:home")
                && customPair.arrival().world().equals("other_namespace:portals/deep"), "fully qualified custom endpoint worlds load unchanged");
        CompoundTag customOutput = new CompoundTag();
        clone.saveWithoutId(customOutput);
        clone.load(customOutput);
        check(customPair.equals(pair(clone)), "fully qualified custom pair survives native save and load");
    }

    private void persistence() throws Exception {
        frame(overworld, 832, 64, 0, Direction.Axis.X, 4, 5);
        frame(nether, 100, 64, 0, Direction.Axis.Z, 5, 6);
        ServerPlayer player = bot("PersistProbe", PERSIST, overworld, 832.5, 64, 0.5);
        travel(player);
        check(pair(player) != null, "persistence fixture establishes saved pair");
        CompoundTag expected = new CompoundTag();
        pair(player).write(expected);
        net.minecraft.nbt.NbtIo.writeCompressed(expected, new java.io.File("expected-pair.dat"));
    }

    private void restart() throws Exception {
        ServerPlayer player = bot("PersistProbe", PERSIST, nether, 100.5, 64, 0.5);
        player.load(java.util.Objects.requireNonNull(server.getPlayerList().load(player), "Native player save"));
        check(pair(player).equals(PortalPair.read(net.minecraft.nbt.NbtIo.readCompressed(new java.io.File("expected-pair.dat")))), "pair survives actual server shutdown and restart");
        command("portallinked status", player, true);
        check(last().equals("PortalLinked: enabled=false, excluded-worlds=[], debug=false."), "invalid startup keeps linking disabled");
        unchangedCrossings(player, "invalid startup retains stored link");
        writeConfig(true, "", false); command("portallinked reload", player, true);
        travel(player);
        check(player.getLevel() == overworld && player.getX() >= 832 && player.getX() < 837, "valid reload restores remembered return after restart");
    }

    private PortalPair pair(ServerPlayer player) { return ((PlayerLinkData) player).portallinked$getPair(); }
    private void attempt(ServerPlayer player) {
        NativePortal source = NativePortal.touching(player).orElseThrow(java.util.NoSuchElementException::new);
        BlockPos entry = new BlockPos(source.x(), source.y(), source.z());
        ((PortalContactAccess) player).portallinked$cooldown(0);
        player.getLevel().getBlockState(entry).entityInside(player.getLevel(), entry, player);
        PortalContactAccess access = (PortalContactAccess) player;
        access.portallinked$portalTime(access.portallinked$portalWait());
        access.portallinked$travel();
    }

    private void travel(ServerPlayer player) {
        ServerLevel before = player.getLevel();
        attempt(player);
        if (player.getLevel() == before) throw new AssertionError("Native portal travel failed for " + player.getScoreboardName());
    }

    private Entity transfer(Entity entity) {
        ServerLevel from = (ServerLevel) entity.level;
        ServerLevel target = server.getLevel(from.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
        BlockPos entry = entity.blockPosition();
        ((PortalContactAccess) entity).portallinked$cooldown(0);
        from.getBlockState(entry).entityInside(from, entry, entity);
        PortalContactAccess access = (PortalContactAccess) entity;
        access.portallinked$portalTime(access.portallinked$portalWait());
        access.portallinked$travel();
        return target.getEntity(entity.getUUID());
    }

    private void relocate(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        player.teleportTo(level, x, y, z, 0, 0);
        if (player.getLevel() != level) throw new AssertionError("Native fixture relocation failed");
    }

    private void unchangedCrossings(ServerPlayer player, String message) {
        PortalPair before = pair(player);
        for (int crossing = 1; crossing <= 2; crossing++) {
            travel(player);
            check(before.equals(pair(player)), message + " after crossing " + crossing);
        }
    }
    private void frame(ServerLevel level, int x, int y, int z, Direction.Axis axis, int width, int height) {
        int dx = axis == Direction.Axis.X ? 1 : 0, dz = axis == Direction.Axis.Z ? 1 : 0;
        for (int row = -1; row <= height; row++) for (int col = -1; col <= width; col++) {
            boolean edge = row == -1 || row == height || col == -1 || col == width;
            level.setBlock(new BlockPos(x + dx * col, y + row, z + dz * col),
                    edge ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis), 18);
        }
    }
    /** Exercise actual native geometry before Minecraft added the scale attribute. */
    private static final class SizedPlayer extends ServerPlayer {
        private float factor = 1;
        SizedPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
            super(server, level, profile, new net.minecraft.server.level.ServerPlayerGameMode(level));
        }
        void scale(float factor) { this.factor = factor; refreshDimensions(); }
        @Override public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
            return super.getDimensions(pose).scale(factor > 0 ? factor : 1);
        }
    }

    private ServerPlayer make(String name, UUID id, ServerLevel level, double x, double y, double z) throws Exception {
        GameProfile profile = new GameProfile(id, name);
        ServerPlayer player = new SizedPlayer(server, level, profile);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.attr(Connection.ATTRIBUTE_PROTOCOL).set(ConnectionProtocol.PLAY);
        ((ConnectionAccess) connection).portallinked$channel(channel);
        ((ConnectionAccess) connection).portallinked$address(new InetSocketAddress("127.0.0.1", 54321));
        player.connection = new ServerGamePacketListenerImpl(server, connection, player) {
            @Override public void send(Packet<?> packet) {}
        };
        player.moveTo(x, y, z); player.setInvulnerable(true);
        return player;
    }

    private ServerPlayer bot(String name, UUID id, ServerLevel level, double x, double y, double z) throws Exception {
        ServerPlayer player = make(name, id, level, x, y, z);
        PlayerListAccess players = (PlayerListAccess) server.getPlayerList();
        players.portallinked$players().add(player);
        players.portallinked$playersByUUID().put(id, player); level.addNewPlayer(player);
        return player;
    }
    private int command(String text, ServerPlayer player, boolean admin) throws Exception {
        CommandSource capture = new CommandSource() {
            @Override public void sendMessage(Component message, UUID sender) { replies.add(message.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        CommandSourceStack source = new CommandSourceStack(capture, player.position(), player.getRotationVector(), player.getLevel(),
                admin ? 2 : 0,
                player.getScoreboardName(), player.getDisplayName(), server, player);
        return server.getCommands().getDispatcher().execute(text, source);
    }
    private String last() { return replies.get(replies.size() - 1); }
    private void writeConfig(boolean enabled, String excluded, boolean debug) throws Exception {
        writeFile(java.nio.file.Paths.get("config/portallinked.json"), JSON.toJson(settingsMap("enabled", enabled,
                "excluded-worlds", excluded.isEmpty() ? java.util.Arrays.asList() : java.util.Arrays.asList(excluded), "debug", debug)));
    }
    private void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks.add(message); }
    private static final class Outcome {
        private final List<String> checks;
        private final String failure;
        private final List<String> replies;

        public Outcome(List<String> checks, String failure, List<String> replies) {
            this.checks = checks;
            this.failure = failure;
            this.replies = replies;
        }

        public List<String> checks() { return checks; }
        public String failure() { return failure; }
        public List<String> replies() { return replies; }
        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Outcome)) return false;
            Outcome value = (Outcome) other;
            return java.util.Objects.equals(checks, value.checks) && java.util.Objects.equals(failure, value.failure) && java.util.Objects.equals(replies, value.replies);
        }
        @Override public int hashCode() { return java.util.Objects.hash(checks, failure, replies); }
        @Override public String toString() { return "Outcome[" + "checks=" + checks + ", " + "failure=" + failure + ", " + "replies=" + replies + "]"; }
}
}
