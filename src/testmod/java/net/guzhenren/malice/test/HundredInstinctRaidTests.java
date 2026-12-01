package net.guzhenren.malice.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.guzhenren.malice.hundred.BeastInstinctRules.Memory;
import net.guzhenren.malice.hundred.BeastInstinctRules.State;
import net.guzhenren.malice.hundred.HundredChaseGoal;
import net.guzhenren.malice.hundred.HundredConfig;
import net.guzhenren.malice.hundred.HundredController;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredInstinctGoal;
import net.guzhenren.malice.hundred.HundredSafety;
import net.guzhenren.malice.hundred.HundredSpawner;
import net.guzhenren.malice.hundred.HundredState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** A real controller-spawned siege; forced test deaths are not a human combat benchmark. */
public final class HundredInstinctRaidTests {
    private static final double TARGET_LIMIT_SQ = 40 * 40, ANCHOR_LIMIT_SQ = 96 * 96;
    private static final Field DELEGATE = field(HundredChaseGoal.class, "tactics");
    private static final Field MEMORY = field(HundredInstinctGoal.class, "memory");

    private HundredInstinctRaidTests() {}

    public static void run(MinecraftServer server, Runnable next) {
        new Fixture(server, next).start();
    }

    private static final class Fixture {
        final MinecraftServer server;
        final ServerLevel level;
        final HundredState state, oldState;
        final Runnable next;
        final int weightPhase;
        final boolean previousPhase, previousGate, previousTactics;
        final int previousBase, previousExtra, previousCap, previousGlobal, previousBatch, previousSummons;
        final String previousWeights;
        final double y;
        final Vec3 origin, normalOrigin, kingOrigin;
        final Set<UUID> firstIds = new HashSet<>(), secondIds = new HashSet<>();
        final List<ChunkPos> forcedByFixture = new ArrayList<>();
        FakePlayer player;
        EmbeddedChannel channel;
        PathfinderMob normal, king;
        List<PathfinderMob> firstWave;
        boolean closed, ownsState, playerRegisteredInLevel;

        Fixture(MinecraftServer server, Runnable next) {
            this.server = server;
            this.next = next;
            level = server.overworld();
            state = HundredState.get(server);
            require(state.phase == HundredState.Phase.IDLE && server.getPlayerList().getPlayers().isEmpty(),
                    "raid fixture needs an idle world and no connected players");
            oldState = HundredState.load(state.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
            weightPhase = HundredConfig.phase(76) - 1;
            previousPhase = HundredConfig.PHASE_WEIGHTS_ENABLED.get();
            previousGate = HundredConfig.UNVALIDATED_TEST_POOL.get();
            previousTactics = HundredConfig.INSTINCT_RAID.get();
            previousBase = HundredConfig.BASE_COUNT.get();
            previousExtra = HundredConfig.EXTRA_COUNT.get();
            previousCap = HundredConfig.WAVE_CAP.get();
            previousGlobal = HundredConfig.GLOBAL_CAP.get();
            previousBatch = HundredConfig.BATCH_SIZE.get();
            previousSummons = HundredConfig.SUMMON_COUNT.get();
            previousWeights = HundredConfig.PHASE_WEIGHTS[weightPhase].get();
            y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            origin = new Vec3(.5, y, .5);
            normalOrigin = origin.add(10, 0, 0);
            kingOrigin = normalOrigin.add(0, 0, 12);
        }

        void start() {
            HundredRuntimeTests.instinctCleanup(this::close);
            // Configure quotas via normal warning/formation calculation, not by setting kills or spawn slots.
            HundredConfig.UNVALIDATED_TEST_POOL.set(true);
            HundredConfig.INSTINCT_RAID.set(true);
            HundredConfig.BASE_COUNT.set(5);
            HundredConfig.EXTRA_COUNT.set(0);
            HundredConfig.WAVE_CAP.set(5);
            HundredConfig.GLOBAL_CAP.set(64);
            HundredConfig.BATCH_SIZE.set(5);
            HundredConfig.SUMMON_COUNT.set(0);
            HundredConfig.PHASE_WEIGHTS_ENABLED.set(true);
            HundredConfig.PHASE_WEIGHTS[weightPhase].set("20,30,0,30,20");
            ownsState = true;
            HundredController.command(server, "stop", 0);
            require(HundredController.command(server, "start", 0) == null, "test raid started through controller");
            require(HundredController.command(server, "setday", 76) == null, "set test raid day");
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "InstinctRaider"));
            channel = new EmbeddedChannel();
            set(field(Connection.class, "channel"), player.connection.getConnection(), channel);
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            place(player, origin);
            players(server).add(player);
            level.addNewPlayer(player);
            playerRegisteredInLevel = true;

            // The isolated instinct entry does not use the legacy prepare command. Only restore
            // tickets newly installed here; production navigation still never requests a chunk.
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                if (!level.getForcedChunks().contains(chunk.toLong()) && level.setChunkForced(x, z, true)) {
                    forcedByFixture.add(chunk);
                }
            }
            awaitPrepared(0);
        }

        void awaitPrepared(int elapsed) {
            // Verify sample columns in the true 32..64 block spawn annulus, not just at spawn.
            int[][] ring = {{48,0},{-48,0},{0,48},{0,-48},{32,32},{32,-32},{-32,32},{-32,-32}};
            boolean ready = true;
            for (int[] pos : ring) {
                BlockPos at = BlockPos.containing(pos[0], y, pos[1]);
                if (!level.hasChunkAt(at) || !level.isPositionEntityTicking(at)) { ready = false; break; }
            }
            if (ready) {
                // Trigger the real controller warning on its next cycle. Only shorten the test wait.
                state.nextRaid = state.clock.ticks() + 1;
                awaitWarning(0);
                return;
            }
            require(elapsed < 400, "raid spawn ring failed to become entity-ticking");
            HundredRuntimeTests.after(1, () -> awaitPrepared(elapsed + 1));
        }

        void awaitWarning(int elapsed) {
            if (state.phase == HundredState.Phase.WARNING) {
                require(state.perWave == 5 && state.totalPlanned == 10
                                && java.util.Arrays.equals(state.realmPlan, new int[]{0,0,1,1,1,3,3,3,4,4}),
                        "frozen real formation has normal/hundred kings first, high realms second");
                require(state.killed == 0 && state.bossPlanned == 0, "normal siege ledger starts empty");
                state.warningTicks = 0;
                awaitFirstWave(0);
                return;
            }
            require(elapsed < 80, "controller did not start a warning");
            HundredRuntimeTests.after(1, () -> awaitWarning(elapsed + 1));
        }

        void awaitFirstWave(int elapsed) {
            if (state.phase == HundredState.Phase.ACTIVE && state.wave == 0 && state.spawned == state.perWave) {
                firstWave = liveBeasts();
                require(firstWave.size() == 5, "all first-wave reservations correspond to real loaded entities");
                firstWave.forEach(mob -> firstIds.add(mob.getUUID()));
                normal = firstWave.stream().filter(mob -> HundredSafety.realmOf(mob) == 0).findFirst().orElseThrow();
                king = firstWave.stream().filter(mob -> HundredSafety.realmOf(mob) == 1).findFirst().orElseThrow();
                for (int i = 0; i < firstWave.size(); i++) {
                    var other = firstWave.get(i);
                    if (other == normal) continue;
                    var movement = other.getAttribute(Attributes.MOVEMENT_SPEED);
                    if (movement != null) movement.setBaseValue(0);
                    if (other != king) place(other, origin.add(-26 - i * 3, 0, 30));
                }
                // Native/L2 initialization can still refill health on early ticks after spawning.
                HundredRuntimeTests.after(5, () -> {
                    place(king,kingOrigin);
                    arrangeNormal(normalOrigin);
                    awaitKingApproach(0);
                });
                return;
            }
            require(elapsed < 360 && state.phase != HundredState.Phase.IDLE,
                    "first wave did not spawn: " + state.lastResult);
            HundredRuntimeTests.after(1, () -> awaitFirstWave(elapsed + 1));
        }

        void arrangeNormal(Vec3 where) {
            place(normal, where);
            normal.getNavigation().stop();
            normal.setHealth(normal.getMaxHealth() * .18F);
            require(normal.getTarget() == player, "production spawner has already assigned the authenticated raid target");
        }

        void awaitKingApproach(int elapsed) {
            place(king, kingOrigin); // stationary but active: do not disable the hundred king's AI.
            require(normal.isAlive() && normal.getTarget() == player, "target retained on every observed wounded-game tick: type="+normal.getType()+" alive="+normal.isAlive()+" hp="+normal.getHealth()+" target="+normal.getTarget());
            if(elapsed%12==0)System.out.println("HUNDRED_INSTINCT raid retreat trace: "+normal.getType()
                    +" hp="+normal.getHealth()+"/"+normal.getMaxHealth()+" state="+stance(normal)
                    +" live="+state.liveInRaid()+" spawned="+state.spawned+" kills="+state.killed
                    +" pos="+normal.position()+" nav="+normal.getNavigation().getTargetPos());
            if (stance(normal) == State.TACTICAL_RETREAT) {
                retreatBounds();
                Path path = normal.getNavigation().getPath();
                if (path != null && path.getTarget().getZ() >= kingOrigin.z - 3
                        && normal.getZ() >= normalOrigin.z + .8) {
                    require(normal.distanceToSqr(king) < normalOrigin.distanceToSqr(kingOrigin) - 4,
                            "actual retreat movement reduced distance to the local hundred king");
                    pass("wounded ordinary chose TACTICAL_RETREAT, followed a real route toward the hundred king, and kept its target");
                    arrangeNormal(origin.add(38, 0, 0));
                    awaitNearLimitRoute(0);
                    return;
                }
            }
            require(elapsed < 110, "wounded ordinary did not physically retreat toward the hundred king; pos=" + normal.position()
                    + " target=" + normal.getNavigation().getTargetPos() + " state=" + stance(normal));
            HundredRuntimeTests.after(1, () -> awaitKingApproach(elapsed + 1));
        }

        void awaitNearLimitRoute(int elapsed) {
            require(normal.getTarget() == player, "retreat near target leash keeps target");
            if (stance(normal) == State.TACTICAL_RETREAT) {
                retreatBounds();
                Path path = normal.getNavigation().getPath();
                if (path != null && path.canReach() && path.getTarget().getX() >= 38) {
                    pass("retreat route near 40 enforces both leashes on actual nodes");
                    place(player, normal.position().add(-41, 0, 0));
                    HundredRuntimeTests.after(1, () -> {
                        require(forced() && normal.getTarget() == player, "target separation >=40 immediately ends retreat");
                        pass("40-block target guard forces engagement without dropping target");
                        place(player, origin);
                        arrangeNormal(normalOrigin);
                        awaitRetreatThen(() -> {
                            Vec3 pos = normal.position();
                            state.anchorX = pos.x + 97;
                            state.anchorY = pos.y;
                            state.anchorZ = pos.z;
                            HundredRuntimeTests.after(1, () -> {
                                require(forced() && normal.getTarget() == player, "anchor >=96 immediately ends retreat");
                                pass("96-block anchor guard forces engagement without dropping target");
                                state.anchorX = origin.x;
                                state.anchorY = origin.y;
                                state.anchorZ = origin.z;
                                arrangeNormal(normalOrigin);
                                awaitRetreatThen(this::killToTwo, 0);
                            });
                        }, 0);
                    });
                    return;
                }
            }
            require(elapsed < 100, "no reachable retreat path clipped near the target leash");
            HundredRuntimeTests.after(1, () -> awaitNearLimitRoute(elapsed + 1));
        }

        void awaitRetreatThen(Runnable action, int elapsed) {
            require(normal.getTarget() == player, "retreat re-entry retains valid player");
            if (stance(normal) == State.TACTICAL_RETREAT) {
                retreatBounds();
                action.run();
                return;
            }
            require(elapsed < 100, "test could not restore a safe retreat before pressure stimulus");
            HundredRuntimeTests.after(1, () -> awaitRetreatThen(action, elapsed + 1));
        }

        void killToTwo() {
            firstWave.stream().filter(mob -> mob != normal && mob != king).forEach(this::kill);
            awaitTwo(0);
        }

        void awaitTwo(int elapsed) {
            if (state.killed == 3 && state.liveInRaid() == 2 && forced()) {
                require(normal.getTarget() == player, "last-two clamp keeps player target");
                pass("three real death callbacks left two wave beasts and forced the wounded ordinary back to combat");
                require(HundredSpawner.spawnMinion(level, player, state), "spawn real tracked timed minion");
                PathfinderMob minion = state.entities.keySet().stream().map(level::getEntity)
                        .filter(PathfinderMob.class::isInstance).map(PathfinderMob.class::cast)
                        .filter(HundredSafety::isMinion).findFirst().orElseThrow();
                require(state.entities.get(minion.getUUID()).minionDeadline()>server.overworld().getGameTime(),
                        "spawn issued a saved minion deadline and join preserved it");
                long until = level.getGameTime() + 25;
                minion.getPersistentData().putLong(HundredSafety.MINION_UNTIL, until);
                kill(normal);
                kill(king);
                awaitMinionExpiry(minion, until, 0);
                return;
            }
            require(elapsed < 50, "last-two guard did not follow genuine death accounting: killed=" + state.killed);
            HundredRuntimeTests.after(1, () -> awaitTwo(elapsed + 1));
        }

        void awaitMinionExpiry(PathfinderMob minion, long until, int elapsed) {
            if (!state.current(minion.getUUID())) {
                require(level.getGameTime() >= until && minion.getRemovalReason() == Entity.RemovalReason.DISCARDED,
                        "normal ticking removed the timed minion at expiry, without death");
                require(state.killed == 5 && state.bossKilled == 0,
                        "expiry freed the first wave without adding to either kill ledger");
                pass("real timed minion expiry freed its reservation without counting as a kill");
                awaitSecondWave(0);
                return;
            }
            require(elapsed < 65 && state.wave == 0,
                    "first wave remains reserved until the loaded timed minion expires");
            HundredRuntimeTests.after(1, () -> awaitMinionExpiry(minion, until, elapsed + 1));
        }

        void awaitSecondWave(int elapsed) {
            if (state.wave == 1 && state.spawned == state.perWave) {
                List<PathfinderMob> second = liveBeasts();
                second.forEach(mob -> secondIds.add(mob.getUUID()));
                require(state.killed == 5 && second.size() == 5 && java.util.Collections.disjoint(firstIds, secondIds),
                        "controller advanced naturally with five first-wave deaths and distinct second-wave IDs");
                require(second.stream().anyMatch(mob -> HundredSafety.realmOf(mob) == 3)
                                && second.stream().anyMatch(mob -> HundredSafety.realmOf(mob) == 4),
                        "second wave includes both high realms");
                HundredRuntimeTests.after(5, () -> {
                    for (int i = 0; i < second.size(); i++) {
                        var mob=second.get(i);
                        place(mob,origin.add(11+i*2,0,-8));
                        mob.setHealth(mob.getMaxHealth()*.18F);
                    }
                    HundredRuntimeTests.after(1, () -> {
                        var injuredRealms=new HashSet<Integer>();
                        for (PathfinderMob mob : second) {
                            require(mob.isAlive() && mob.getTarget()==player,"high-realm beast retained its real raid target");
                            if(mob.getHealth()>mob.getMaxHealth()*.30f) {
                                System.out.println("HUNDRED_INSTINCT native recovery: "+mob.getType()
                                        +" hp="+mob.getHealth()+"/"+mob.getMaxHealth()+" (above severe injury)");
                                continue;
                            }
                            require(stance(mob)==State.CORNERED_BERSERK,
                                    "still severely injured high-realm beast enters berserk immediately: "+mob.getType());
                            injuredRealms.add(HundredSafety.realmOf(mob));
                        }
                        require(injuredRealms.contains(3)&&injuredRealms.contains(4),
                                "at least one still-severely-injured actual ten-thousand king and emperor were tested: "+injuredRealms);
                        pass("actual still-injured ten-thousand kings and emperors immediately went berserk");
                        second.forEach(this::kill);
                        awaitLedger(0);
                    });
                });
                return;
            }
            require(elapsed < 360 && state.phase == HundredState.Phase.ACTIVE,
                    "second wave did not spawn after real death callbacks: " + state.lastResult);
            HundredRuntimeTests.after(1, () -> awaitSecondWave(elapsed + 1));
        }

        void awaitLedger(int elapsed) {
            if (state.phase == HundredState.Phase.IDLE) {
                require(state.wave == 1 && state.killed == state.totalPlanned && state.killed == 10
                                && state.liveInRaid() == 0 && state.bossKilled == 0
                                && firstIds.size() == 5 && secondIds.size() == 5
                                && state.lastResult.startsWith("普通兽潮击退"),
                        "two real waves finish with killed == totalPlanned, exact IDs and no final-boss debt");
                pass("two controller waves, 10 actual death callbacks, killed=totalPlanned=10");
                checkTerminalDelegate();
                close();
                next.run();
                return;
            }
            require(elapsed < 150, "raid ledger did not complete: killed=" + state.killed + " result=" + state.lastResult);
            HundredRuntimeTests.after(1, () -> awaitLedger(elapsed + 1));
        }

        void checkTerminalDelegate() {
            var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren", HundredFinalBoss.ID));
            var entity = type.create(level);
            require(entity instanceof PathfinderMob, "actual six-turn native class is a pathfinder");
            var boss = (PathfinderMob) entity;
            boss.getPersistentData().putUUID(HundredSafety.RAID, state.raid);
            boss.getPersistentData().putBoolean(HundredFinalBoss.BOSS, true);
            require(HundredFinalBoss.isBoss(boss) && get(DELEGATE, new HundredChaseGoal(boss)) == null,
                    "marked terminal native entity's real chase constructor receives no tactical delegate");
            boss.discard();
            pass("marked final boss keeps original chase (constructor guard, not terminal combat)");
        }

        void retreatBounds() {
            Vec3 anchor = new Vec3(state.anchorX, state.anchorY, state.anchorZ);
            require(normal.distanceToSqr(player) < TARGET_LIMIT_SQ && normal.distanceToSqr(anchor) < ANCHOR_LIMIT_SQ,
                    "retreat position inside strict 40/96 boundaries");
            Path path = normal.getNavigation().getPath();
            if (path == null) return;
            for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
                var node = path.getNode(i);
                var point = new Vec3(node.x + .5, node.y, node.z + .5);
                require(point.distanceToSqr(player.position()) < TARGET_LIMIT_SQ && point.distanceToSqr(anchor) < ANCHOR_LIMIT_SQ,
                        "retreat path crossed strict 40/96 boundaries at " + point);
            }
        }

        boolean forced() {
            State current = stance(normal);
            return current == State.FLANK_ENGAGE || current == State.CORNERED_BERSERK;
        }

        List<PathfinderMob> liveBeasts() {
            return state.entities.keySet().stream().filter(state::current).map(level::getEntity)
                    .filter(PathfinderMob.class::isInstance).map(PathfinderMob.class::cast)
                    .filter(mob -> mob.isAlive() && !HundredSafety.isMinion(mob)).toList();
        }

        void kill(PathfinderMob mob) {
            // Native dodge can reject the generic hit. Fallback still calls native die with a real
            // player source, preserving NeoForge death dispatch; tests never forge a kill counter.
            if (!mob.isAlive()) return;
            mob.hurt(mob.damageSources().genericKill(), Float.MAX_VALUE);
            if (mob.isAlive()) {
                mob.die(player.damageSources().playerAttack(player));
                mob.setHealth(0);
            }
            require(mob.isDeadOrDying(), "fixture forced death for " + mob.getType());
        }

        void close() {
            if (closed) return;
            closed = true;
            if (ownsState) {
                HundredController.command(server, "stop", 0);
                oldState.setDirty();
                level.getDataStorage().set("guzhenren_malice_hundred", oldState);
            }
            if (player != null) {
                players(server).remove(player);
                if (playerRegisteredInLevel) level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                else player.discard();
            }
            if (channel != null) channel.finishAndReleaseAll();
            for (ChunkPos pos : forcedByFixture) level.setChunkForced(pos.x, pos.z, false);
            HundredConfig.SUMMON_COUNT.set(previousSummons);
            HundredConfig.BATCH_SIZE.set(previousBatch);
            HundredConfig.GLOBAL_CAP.set(previousGlobal);
            HundredConfig.WAVE_CAP.set(previousCap);
            HundredConfig.EXTRA_COUNT.set(previousExtra);
            HundredConfig.BASE_COUNT.set(previousBase);
            HundredConfig.PHASE_WEIGHTS[weightPhase].set(previousWeights);
            HundredConfig.PHASE_WEIGHTS_ENABLED.set(previousPhase);
            HundredConfig.INSTINCT_RAID.set(previousTactics);
            HundredConfig.UNVALIDATED_TEST_POOL.set(previousGate);
        }
    }

    private static void place(Entity entity, Vec3 point) {
        entity.moveTo(point.x, point.y, point.z, 0, 0);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    private static State stance(PathfinderMob mob) {
        var chase = mob.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(HundredChaseGoal.class::isInstance).findFirst().orElseThrow();
        var delegate = (HundredInstinctGoal) get(DELEGATE, chase);
        require(delegate != null, "raid must use one tactical delegate");
        return ((Memory) get(MEMORY, delegate)).state();
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> players(MinecraftServer server) {
        return (List<ServerPlayer>) get(field(PlayerList.class, "players"), server.getPlayerList());
    }

    private static Field field(Class<?> owner, String name) {
        try { var field = owner.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private static Object get(Field field, Object owner) {
        try { return field.get(owner); }
        catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
    }

    private static void set(Field field, Object owner, Object value) {
        try { field.set(owner, value); }
        catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
    }

    private static void pass(String text) { System.out.println("HUNDRED_INSTINCT RAID PASS " + text); }
    private static void require(boolean check, String message) { if (!check) throw new AssertionError(message); }
}
