package net.guzhenren.malice.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.guzhenren.malice.hundred.BeastInstinctRules.Memory;
import net.guzhenren.malice.hundred.BeastInstinctRules.State;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredInstinctGoal;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;

/** In-world wild AI checks, called only by the disposable-server instinct suite. */
final class HundredInstinctWildTests {
    private static final ResourceLocation SPEED = ResourceLocation.fromNamespaceAndPath("guzhenren_malice", "instinct_speed");
    private static final Field MEMORY = field(HundredInstinctGoal.class, "memory");
    private static final Field ALPHA = field(HundredInstinctGoal.class, "alpha");
    private static final Field INSTINCT_PATH = field(HundredInstinctGoal.class, "ownedPath");
    private static final Field CONNECTION_CHANNEL = field(Connection.class, "channel");
    private static final int RADIUS = 23;

    private HundredInstinctWildTests() {}

    static void run(MinecraftServer server, Runnable next) {
        Fixture fixture = new Fixture(server.overworld());
        HundredRuntimeTests.instinctCleanup(fixture::close);
        fixture.prepare();
        await(100, () -> fixture.level.isPositionEntityTicking(fixture.origin), "temporary wild arena ticking",
                () -> fixture.herbivores(next));
    }

    private static final class Fixture {
        final ServerLevel level;
        final BlockPos origin;
        final List<PathfinderMob> mobs = new ArrayList<>();
        final Map<FakePlayer, EmbeddedChannel> players = new LinkedHashMap<>();
        final List<ChunkPos> forced = new ArrayList<>();
        final Map<BlockPos, BlockState> floor = new LinkedHashMap<>();
        boolean closed;

        Fixture(ServerLevel level) {
            this.level = level;
            var spawn = level.getSharedSpawnPos();
            // Keep the ordinary navigation arena comparable across vanilla and extended-height worlds.
            int arenaY=Integer.getInteger("hundred.instinctArenaY",Math.min(192,level.getMaxBuildHeight()-40));
            origin = new BlockPos(spawn.getX() + 96, arenaY, spawn.getZ() - 96);
        }

        void prepare() {
            for (int x = (origin.getX() - RADIUS) >> 4; x <= (origin.getX() + RADIUS) >> 4; ++x) {
                for (int z = (origin.getZ() - RADIUS) >> 4; z <= (origin.getZ() + RADIUS) >> 4; ++z) {
                    if (level.setChunkForced(x, z, true)) forced.add(new ChunkPos(x, z));
                    level.getChunk(x, z);
                }
            }
            for (int x = -RADIUS; x <= RADIUS; ++x) for (int z = -RADIUS; z <= RADIUS; ++z) {
                var pos = origin.offset(x, -1, z);
                for (int dy = -1; dy <= 3; ++dy) {
                    check(level.isEmptyBlock(origin.offset(x, dy, z)), "wild fixture requires a clear sky platform");
                }
                floor.put(pos, level.getBlockState(pos));
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        void herbivores(Runnable next) {
            FakePlayer visitor = player("WildVisitor", 0, 11);
            var deer = add("lu", -5, 0);
            var crane = add("fengyun_he", 5, 0);
            check(wrapped(deer) != null && wrapped(crane) != null, "native herbivores attached on real join");
            everyTick(27, () -> {
                check(deer.isAlive() && crane.isAlive(), "herbivores live through the unprovoked encounter");
                check(deer.getTarget() == null && crane.getTarget() == null,
                        "untouched deer/crane cannot autonomously target a visible Survival player");
                // Keep the controlled observation in range despite native random flight.
                place(deer,-5,0);place(crane,5,0);
                deer.setDeltaMovement(Vec3.ZERO);crane.setDeltaMovement(Vec3.ZERO);
            }, () -> {
                check(state(deer) == State.HERBIVORE_ALERT && state(crane) == State.HERBIVORE_ALERT,
                        "absence of aggression is observed after live instinct sensing: "+state(deer)+"/"+state(crane));
                check(deer.tickCount >= 20 && crane.tickCount >= 20, "both herbivores actually ticked");
                check(deer.hasLineOfSight(visitor) && crane.hasLineOfSight(visitor), "visitor is visible to both fixtures");
                hit(deer, visitor);
                hit(crane, visitor);
                await(24, () -> {
                            if(deer.tickCount%6==0)System.out.println("HUNDRED_INSTINCT stampede trace: "+stampedeTrace(deer)+" | "+stampedeTrace(crane));
                            return stampingAway(deer, visitor) && stampingAway(crane, visitor);
                        },
                        "hurt deer/crane enter HERD_STAMPEDE, gain transient speed, and navigate away without a target",
                        () -> relinquish(deer, crane, visitor, next));
            });
        }

        void relinquish(PathfinderMob deer, PathfinderMob crane, FakePlayer visitor, Runnable next) {
            var waitKey = ResourceKey.create(Registries.MOB_EFFECT, nativeId("yuan_di_dai_mian"));
            var wait = BuiltInRegistries.MOB_EFFECT.getHolder(waitKey).orElseThrow();
            check(deer instanceof TamableAnimal, "native deer exposes OwnableEntity via TamableAnimal");
            ((TamableAnimal) deer).setOwnerUUID(UUID.randomUUID()); // offline owner, no change to the tame bit
            check(crane.addEffect(new MobEffectInstance(wait, 100)), "native wait effect applied to active crane");
            int beforeDeer = deer.tickCount, beforeCrane = crane.tickCount;
            HundredRuntimeTests.after(1, () -> {
                check(deer.tickCount > beforeDeer && crane.tickCount > beforeCrane, "next real entity ticks ran");
                for (PathfinderMob mob : List.of(deer, crane)) {
                    var goal = (HundredInstinctGoal) wrapped(mob).getGoal();
                    check(!goal.canUse() && !goal.canContinueToUse(), "dynamic exemption blocks start and continuation " + mob.getType());
                    check(!mob.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(SPEED), "next tick removes transient instinct speed " + mob.getType());
                    check(state(mob) == State.IDLE_PACK, "next tick resets active tactical state " + mob.getType());
                }
                // Vanilla clears its wrapper running bit on the next full GoalSelector pass.
                await(3, () -> !wrapped(deer).isRunning() && !wrapped(crane).isRunning(),
                        "owned and waiting animals release vanilla GoalSelector slots", () -> {
                            deer.discard(); crane.discard();
                            highHerbivore(visitor, next);
                        });
            });
        }

        void highHerbivore(FakePlayer visitor, Runnable next) {
            var elder = add("qianlianguichenlu", 0, 0);
            check(wrapped(elder) != null && elder.hasLineOfSight(visitor), "elder deer senses the innocent visitor");
            // Allow the deferred native/L2 attachment to finish before conditioning health.
            HundredRuntimeTests.after(4, () -> examineInjuredHerbivore(elder, visitor, next));
        }

        void examineInjuredHerbivore(PathfinderMob elder, FakePlayer visitor, Runnable next) {
            // Set health directly to represent an unrelated old injury, not an attack by this player.
            elder.setHealth(elder.getMaxHealth() * .20f);
            everyTick(29, () -> {
                check(elder.isAlive() && elder.getHealth() <= elder.getMaxHealth() * .30f,
                        "deer is still badly wounded during the peaceful observation");
                check(elder.getTarget() == null,
                        "a badly wounded high-rank herbivore does not target a visible bystander");
                place(elder,0,0);elder.setDeltaMovement(Vec3.ZERO);
            }, () -> {
                var attacker = player("WildDeerThreat", -8, 0);
                provoke(elder, attacker);
                await(12, () -> elder.getTarget() == attacker && state(elder) == State.CORNERED_BERSERK,
                        "the same elder still retaliates against its real attacker", () -> {
                            removePlayer(attacker);
                            await(8, () -> elder.getTarget() == null, "the bystander never inherits expired retaliation", () -> {
                                everyTick(24, () -> check(elder.isAlive() && elder.getTarget() == null,
                                        "a lost attacker cannot be replaced by an innocent visitor"), () -> {
                                    removePlayer(visitor);
                                    System.out.println("HUNDRED_INSTINCT WILD PASS (injured high-rank herbivore and retaliation provenance)");
                                    ownershipHandoff(elder,next);
                                });
                            });
                        });
            });
        }

        void ownershipHandoff(PathfinderMob elder, Runnable next) {
            var attacker = player("WildOwnerCheck", -8, 0);
            provoke(elder,attacker);
            await(12, () -> elder.getTarget()==attacker, "wild deer has a live tactical target before ownership", () -> {
                check(elder instanceof TamableAnimal, "ownership can change without despawning the deer");
                ((TamableAnimal)elder).setOwnerUUID(UUID.randomUUID());
                HundredRuntimeTests.after(1, () -> {
                    check(elder.getTarget()==null && state(elder)==State.IDLE_PACK,
                            "new ownership clears the old tactical target and releases instinct");
                    elder.discard();removePlayer(attacker);
                    System.out.println("HUNDRED_INSTINCT WILD PASS (target withdrawal after owner handoff)");
                    wolves(next);
                });
            });
        }

        void wolves(Runnable next) {
            var decoy = player("WildDecoy", -14, 0);
            var follower = add("hui_lang", -8, 0);
            var leader = add("hao_dian_lang", 0, 0);
            check(wrapped(follower) != null && wrapped(leader) != null, "both native wolf realms have live goals");
            await(45, () -> alpha(follower) == leader && alpha(leader) == leader && follower.getTarget() == decoy,
                    "higher-realm wolf wins real pack election while follower initially sees the decoy", () -> {
                        var attacker = player("WildAlphaThreat", 10, 0);
                        check(follower.distanceToSqr(decoy) < follower.distanceToSqr(attacker), "decoy is materially nearer the follower");
                        provoke(leader, attacker);
                        await(25, () -> leader.getTarget() == attacker && follower.getTarget() == attacker,
                                "follower switches to the actual alpha's attacker rather than retaining nearer decoy", () -> {
                                    check(alpha(follower) == leader && follower.getLastHurtByMob() != attacker,
                                            "target is inherited, not the follower's own retaliation");
                                    check(follower.distanceToSqr(decoy) < follower.distanceToSqr(attacker),
                                            "shared target was acquired while the decoy was still closer");
                                    leader.discard(); follower.discard();
                                    removePlayer(decoy); removePlayer(attacker);
                                    assertUntouched("tieguanyingxuying");
                                    // This is the natural, unmarked entity. The marked terminal boss is a separate raid branch.
                                    assertUntouched(HundredFinalBoss.ID);
                                    close();
                                    System.out.println("HUNDRED_INSTINCT WILD PASS (herbivores, pack targets, dynamic release, native exclusions)");
                                    next.run();
                                });
                    });
        }

        void assertUntouched(String id) {
            var mob = create(id, 4, -8);
            var original = new HashSet<>(mob.goalSelector.getAvailableGoals());
            var targets = new HashSet<>(mob.targetSelector.getAvailableGoals());
            enter(mob);
            check(wrapped(mob) == null && !HundredSafety.marked(mob), "native " + id + " did not mount or get a raid marker");
            check(mob.goalSelector.getAvailableGoals().containsAll(original)
                    && mob.targetSelector.getAvailableGoals().containsAll(targets), "native " + id + " retains original goal identities");
            var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
            check(speed == null || !speed.hasModifier(SPEED), "native " + id + " never gained tactical speed");
            mob.discard();
        }

        PathfinderMob add(String id, int x, int z) { var mob = create(id, x, z); enter(mob); return mob; }

        PathfinderMob create(String id, int x, int z) {
            var registryId = nativeId(id);
            check(BuiltInRegistries.ENTITY_TYPE.containsKey(registryId), "registered real fixture " + id);
            var made = BuiltInRegistries.ENTITY_TYPE.get(registryId).create(level);
            if (!(made instanceof PathfinderMob mob)) throw new AssertionError("Not a native PathfinderMob: " + id);
            mobs.add(mob);
            place(mob, x, z);
            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.COMMAND, null);
            check(!mob.isSpawnCancelled() && !mob.isRemoved(), "native finalization accepted " + id);
            return mob;
        }

        void enter(PathfinderMob mob) { check(level.addFreshEntity(mob), "native entry " + mob.getType()); }

        FakePlayer player(String name, int x, int z) {
            check(name.length() <= 16, "fake player uses a legal game profile name");
            var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name));
            var channel = new EmbeddedChannel();
            players.put(player, channel);
            try { CONNECTION_CHANNEL.set(player.connection.getConnection(), channel); }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            place(player, x, z);
            // A roster-only FakePlayer is invisible to the goal's real level entity queries.
            level.addNewPlayer(player);
            check(level.getEntitiesOfClass(FakePlayer.class, player.getBoundingBox().inflate(1)).contains(player),
                    "fixture player in the level's live sensing index");
            return player;
        }

        void place(Entity entity, int x, int z) {
            entity.moveTo(origin.getX() + x + .5, origin.getY(), origin.getZ() + z + .5, 0, 0);
        }

        void removePlayer(FakePlayer player) {
            var channel = players.remove(player);
            try { if (!player.isRemoved()) level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
            finally { if (channel != null) channel.finishAndReleaseAll(); }
        }

        void close() {
            if (closed) return;
            closed = true;
            try { mobs.forEach(Entity::discard); }
            finally {
                try { List.copyOf(players.keySet()).forEach(this::removePlayer); }
                finally {
                    try { floor.forEach((pos, block) -> level.setBlock(pos, block, Block.UPDATE_CLIENTS)); }
                    finally { forced.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false)); }
                }
            }
        }
    }

    private static void hit(PathfinderMob mob, FakePlayer attacker) {
        float before = mob.getHealth();
        float damage=Math.min(12,before/4);
        boolean accepted=mob.hurt(attacker.damageSources().playerAttack(attacker),damage);
        if(mob.isAlive() && (mob.getHealth()>=before || mob.getLastHurtByMob()!=attacker)) {
            // The native high-rank dodge/mitigation can absorb the ordinary fixture hit.
            // Use a real nonlethal damage event carrying the same player as its cause.
            var bypass = new net.minecraft.world.damagesource.DamageSource(
                    attacker.damageSources().genericKill().typeHolder(),attacker);
            accepted=mob.hurt(bypass,damage);
        }
        check(accepted && mob.getHealth()<before && mob.getLastHurtByMob()==attacker && mob.isAlive(),
                "real nonlethal Survival-player injury "+mob.getType()+" accepted="+accepted
                        +" health="+before+"->"+mob.getHealth()+" actualAttacker="+mob.getLastHurtByMob());
    }

    private static void provoke(PathfinderMob mob, FakePlayer attacker) {
        // Some native high ranks absorb health damage but still record the real attacking player.
        // For retaliation provenance the real engine's attacker/timestamp is the observed input.
        int before=mob.getLastHurtByMobTimestamp();
        check(mob.getLastHurtByMob()!=attacker,"new attacker in retaliation fixture");
        mob.hurt(attacker.damageSources().playerAttack(attacker),Math.min(12,mob.getHealth()/4));
        check(mob.isAlive() && mob.getLastHurtByMob()==attacker && mob.getLastHurtByMobTimestamp()>before,
                "real nonlethal player provocation "+mob.getType());
    }

    private static boolean stampingAway(PathfinderMob mob, FakePlayer attacker) {
        if (state(mob) != State.HERD_STAMPEDE || mob.getTarget() != null) return false;
        var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(SPEED);
        if (speed == null || Math.abs(speed.amount() - .18) > .001) return false;
        var path = (Path) read(INSTINCT_PATH, wrapped(mob).getGoal());
        if (path == null || path != mob.getNavigation().getPath()) return false;
        Vec3 from = mob.position().subtract(attacker.position());
        var to = Vec3.atBottomCenterOf(path.getTarget()).subtract(mob.position());
        return from.x * to.x + from.z * to.z > 0;
    }

    private static String stampedeTrace(PathfinderMob mob) {
        var speed=mob.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(SPEED);
        var path=(Path)read(INSTINCT_PATH,wrapped(mob).getGoal());
        return mob.getType()+" state="+state(mob)+" active="+wrapped(mob).isRunning()
                +" speed="+(speed==null?"none":speed.amount())+" target="+mob.getTarget()
                +" navigation="+mob.getNavigation().getClass().getSimpleName()
                +" pos="+mob.position()+" path="+(path==null?"none":path.getTarget())
                +" ownedPath="+(path!=null&&path==mob.getNavigation().getPath())
                +" nativeRange="+mob.getAttributeValue(Attributes.FOLLOW_RANGE);
    }

    private static WrappedGoal wrapped(PathfinderMob mob) {
        GoalSelector goals = mob.goalSelector;
        return goals.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof HundredInstinctGoal).findFirst().orElse(null);
    }

    private static State state(PathfinderMob mob) { return ((Memory) read(MEMORY, wrapped(mob).getGoal())).state(); }
    private static Object alpha(PathfinderMob mob) { return read(ALPHA, wrapped(mob).getGoal()); }

    private static void await(int attempts, BooleanSupplier ok, String assertion, Runnable next) {
        if (ok.getAsBoolean()) { next.run(); return; }
        if (attempts == 0) throw new AssertionError("Timed out: " + assertion);
        HundredRuntimeTests.after(1, () -> await(attempts - 1, ok, assertion, next));
    }

    private static void everyTick(int ticks, Runnable check, Runnable next) {
        if (ticks == 0) { next.run(); return; }
        HundredRuntimeTests.after(1, () -> { check.run(); everyTick(ticks - 1, check, next); });
    }

    private static Field field(Class<?> owner, String name) {
        try { Field field = owner.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    private static Object read(Field field, Object owner) {
        try { return field.get(owner); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private static ResourceLocation nativeId(String path) { return ResourceLocation.fromNamespaceAndPath("guzhenren", path); }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
