package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.guzhenren.malice.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Dedicated-server integration checks; not shipped in the release JAR. */
@Mod("hundred_runtime_tests")
public class HundredRuntimeTests {
    private static int passed;
    private record Deferred(int ticks,Runnable action) {}
    private static final List<Deferred> deferred=new ArrayList<>();
    private static Runnable release=()->{};
    private static final Deque<Runnable> instinctTeardown=new ArrayDeque<>();
    private static MinecraftServer instinctServer;
    private static int instinctStartTick;
    @SubscribeEvent(priority=EventPriority.LOWEST) public void tick(ServerTickEvent.Post e) {
        if(instinctServer==e.getServer() && instinctServer.getTickCount()-instinctStartTick>=2400){
            finishInstinct(new IllegalStateException("Instinct suite exceeded 2400 server ticks"));return;
        }
        var batch=new ArrayList<>(deferred);deferred.clear();
        for(var task:batch) {
            if(task.ticks()>1){deferred.add(new Deferred(task.ticks()-1,task.action()));continue;}
            try{task.action().run();}catch(Throwable ex){
                if(instinctServer==e.getServer()){finishInstinct(ex);break;}
                ex.printStackTrace();release.run();deferred.clear();
            }
        }
    }
    static void after(int ticks,Runnable action){deferred.add(new Deferred(ticks,action));}
    static void instinctCleanup(Runnable cleanup) {
        if(instinctServer==null)throw new IllegalStateException("No instinct suite is running");
        instinctTeardown.push(cleanup);
    }
    private static void finishInstinct(Throwable failure) {
        while(!instinctTeardown.isEmpty()) {
            try{instinctTeardown.pop().run();}catch(Throwable cleanup) {
                if(failure==null)failure=cleanup;else if(failure!=cleanup)failure.addSuppressed(cleanup);
            }
        }
        instinctServer=null;deferred.clear();
        if(failure==null)System.out.println("HUNDRED_INSTINCT SUMMARY PASS (isolated server fixtures, not multiplayer balancing)");
        else {failure.printStackTrace();System.out.println("HUNDRED_INSTINCT SUMMARY FAIL");}
    }
    private static int startInstinct(MinecraftServer server) {
        if(!Boolean.getBoolean("hundred.testInstinct")||!server.isDedicatedServer())
            throw new IllegalStateException("Run only on a disposable dedicated server with -Dhundred.testInstinct=true");
        if(instinctServer!=null||!deferred.isEmpty()||!server.getPlayerList().getPlayers().isEmpty())
            throw new IllegalStateException("Use an idle, empty test server");
        var siege=HundredState.get(server);
        if(siege.phase!=HundredState.Phase.IDLE||!siege.entities.isEmpty())
            throw new IllegalStateException("Use a fresh test save with no raid reservations");
        var level=server.overworld();
        var spawning=level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        boolean oldSpawning=spawning.get(), raid=HundredConfig.INSTINCT_RAID.get(),
                nativeWild=HundredConfig.INSTINCT_NATIVE_WILD.get(), otherWild=HundredConfig.INSTINCT_OTHER_WILD.get();
        Difficulty difficulty=level.getDifficulty();
        instinctServer=server;
        instinctStartTick=server.getTickCount();
        instinctCleanup(()->{
            spawning.set(oldSpawning,server);server.setDifficulty(difficulty,true);
            HundredConfig.INSTINCT_RAID.set(raid);HundredConfig.INSTINCT_NATIVE_WILD.set(nativeWild);
            HundredConfig.INSTINCT_OTHER_WILD.set(otherWild);
        });
        try {
            spawning.set(false,server);server.setDifficulty(Difficulty.NORMAL,true);
            HundredConfig.INSTINCT_RAID.set(true);HundredConfig.INSTINCT_NATIVE_WILD.set(true);
            HundredConfig.INSTINCT_OTHER_WILD.set(true);
            HundredInstinctWildTests.run(server,()->HundredInstinctRaidTests.run(server,()->finishInstinct(null)));
            return 1;
        } catch(Throwable ex){finishInstinct(ex);return 0;}
    }
    public HundredRuntimeTests(){NeoForge.EVENT_BUS.register(this);NeoForge.EVENT_BUS.register(HundredCombatTrial.class);NeoForge.EVENT_BUS.register(HundredRealmTests.class);NeoForge.EVENT_BUS.register(HundredBossView.class);}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void instinctHuiReproduction(ServerTickEvent.Post event){
        if(!Boolean.getBoolean("hundred.forceHui")||instinctServer!=event.getServer())return;
        var s=HundredState.get(event.getServer());
        if((s.phase!=HundredState.Phase.ACTIVE&&!(s.phase==HundredState.Phase.WARNING&&s.warningTicks<=0))
                ||s.wave!=0||s.spawned!=0||s.perWave!=5)return;
        var random=event.getServer().overworld().random;
        for(long seed=0;seed<1000;seed++){
            random.setSeed(seed);random.nextInt(1);
            if(random.nextInt(HundredRealms.pool(0).size())==0){random.setSeed(seed);break;}
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public void instinctTargetTrace(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event){
        if(!Boolean.getBoolean("hundred.traceInstinct")||!(event.getEntity() instanceof Mob mob)
                ||!HundredSafety.marked(mob)||mob.getTarget()==event.getNewAboutToBeSetTarget())return;
        System.out.println("HUNDRED_TARGET_WRITE "+mob.getType()+" old="+mob.getTarget()+" new="+event.getNewAboutToBeSetTarget()+" canceled="+event.isCanceled()+" callers="
            +Arrays.stream(Thread.currentThread().getStackTrace()).filter(f->f.getClassName().contains("guzhenren")
                ||f.getClassName().contains("Goal")||f.getClassName().equals("net.minecraft.world.entity.Mob")).limit(14).toList());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public void canceledJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if(event.getEntity().getPersistentData().hasUUID(HundredFinalBoss.CHILD))HundredBossTests.observedChildren.add(BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).getPath());
        if(event.getEntity().getPersistentData().getBoolean("HundredCancelFixture"))event.setCanceled(true);
    }
    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hundredtest").requires(s->s.hasPermission(2))
            .then(Commands.literal("prepare").executes(c->{
                var l=c.getSource().getServer().overworld();
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)l.setChunkForced(x,z,true);
                System.out.println("HUNDRED_TEST fixture chunks forced in isolated test world only");return 1;
            }))
            .then(Commands.literal("run").executes(c->{try{run(c.getSource().getServer());return 1;}catch(Throwable ex){ex.printStackTrace();return 0;}}))
            .then(Commands.literal("instinct").executes(c->startInstinct(c.getSource().getServer())))
            .then(Commands.literal("stress").executes(c->{try{stress(c.getSource().getServer());return 1;}catch(Throwable ex){ex.printStackTrace();release.run();return 0;}}))
            .then(Commands.literal("soak").executes(c->{try{stress(c.getSource().getServer(),1200);return 1;}catch(Throwable ex){ex.printStackTrace();release.run();return 0;}}))
            .then(Commands.literal("combat").executes(c->{HundredCombatTrial.start(c.getSource().getServer());return 1;}))
            .then(Commands.literal("realms").executes(c->{try{HundredRealmTests.run(c.getSource().getServer());return 1;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}))
            .then(Commands.literal("realmdrop").executes(c->{RealmDropTests.run(c.getSource().getServer());return 1;}))
            .then(Commands.literal("directdrop").executes(c->{RealmDropTests.direct(c.getSource().getServer());return 1;}))
                .then(Commands.literal("phases").executes(c->{try{HundredPhaseTests.run(c.getSource().getServer());return 1;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}))
            .then(Commands.literal("spawndiag").executes(c->{spawnDiag(c.getSource().getServer());return 1;}))
            .then(Commands.literal("rewards").executes(c->{rewards(c.getSource().getServer());return 1;}))
            .then(Commands.literal("serverdropaudit").executes(c->{ServerDropAudit.run(c.getSource().getServer());return 1;}))
            .then(Commands.literal("formation").executes(c->{try{HundredFormationTests.run(c.getSource().getServer());return 1;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}))
            .then(Commands.literal("permissions").executes(c->{try{PermissionRuntimeTests.dedicated(c.getSource().getServer());return 1;}catch(Throwable ex){ex.printStackTrace();System.out.println("PERMISSION_TEST FAIL");return 0;}}))
            .then(Commands.literal("accessories").executes(c->{try{AccessoryRuntimeTests.run(c.getSource().getServer());return 1;}catch(Throwable ex){ex.printStackTrace();System.out.println("ACCESSORY_TEST FAIL");return 0;}}))
            .then(Commands.literal("bossview").executes(c->{try{HundredBossView.start(c.getSource().getServer());return 1;}catch(Exception ex){ex.printStackTrace();return 0;}}))
            .then(Commands.literal("bosslife").executes(c->{try{HundredBossLifecycleTests.run(c.getSource().getServer());return 1;}catch(Exception ex){ex.printStackTrace();return 0;}}))
            .then(Commands.literal("bossrestart").executes(c->{HundredBossLifecycleTests.restart(c.getSource().getServer());return 1;}))
            .then(Commands.literal("boss").executes(c->{try{HundredBossTests.run(c.getSource().getServer());return 1;}catch(Exception ex){ex.printStackTrace();return 0;}}))
            .then(Commands.literal("pool").executes(c->{try{HundredPoolTests.run(c.getSource().getServer());return 1;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}))
            .then(Commands.literal("multicombat").executes(c->{HundredCombatTrial.start(c.getSource().getServer(),true);return 1;}))
            .then(Commands.literal("matrix").executes(c->{try{matrix(c.getSource().getServer());return 1;}catch(Throwable ex){ex.printStackTrace();release.run();return 0;}}))
            .then(Commands.literal("defaults").executes(c->{defaults(c.getSource().getServer());return 1;}))
            .then(Commands.literal("defaultsstopped").executes(c->{
                var s=HundredState.get(c.getSource().getServer());
                check(s.defaultsApplied&&s.clock.status()==HundredClock.Status.OFF&&s.clock.ticks()==0&&s.lastResult.contains("管理员关闭"),"actual restart respects administrator stop despite enabled defaults");
                System.out.println("HUNDRED_TEST DEFAULTS STOPPED SUMMARY PASS");return 1;
            }))
            .then(Commands.literal("verifyrestart").executes(c->{verifyRestart(c.getSource().getServer());return 1;})));
    }
    private static void check(boolean value,String label) {
        if(!value)throw new AssertionError("FAIL "+label);
        System.out.println("HUNDRED_TEST PASS "+(++passed)+" "+label);
    }
    private static void run(MinecraftServer server) {
        passed=0;ServerLevel level=server.overworld();HundredState s=HundredState.get(server);
        var expectedBase=GuzhenrenVersion.V98;
        if(Boolean.getBoolean("hundred.test1122"))expectedBase=GuzhenrenVersion.V1122;
        if(Boolean.getBoolean("hundred.testSect"))expectedBase=GuzhenrenVersion.VSECT;
        check(GuzhenrenVersion.detect()==expectedBase,"actual base-mod fingerprint: "+expectedBase.label());
        boolean oldDefault=HundredConfig.ENABLED_BY_DEFAULT.get();
        HundredConfig.ENABLED_BY_DEFAULT.set(true);HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        HundredState fresh=new HundredState();
        check(HundredController.applyDefaults(fresh)&&fresh.clock.status()==HundredClock.Status.RUNNING&&fresh.clock.ticks()==0,"fresh challenge starts automatically at day1");
        check(fresh.nextRaid==HundredConfig.interval(),"automatic start uses configured raid interval");
        fresh.clock.stop();
        check(!HundredController.applyDefaults(fresh)&&fresh.clock.status()==HundredClock.Status.OFF,"explicit stop not undone by repeated initialization");
        var restored=HundredState.load(fresh.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
        check(!HundredController.applyDefaults(restored)&&restored.clock.status()==HundredClock.Status.OFF,"saved OFF remains OFF after default change and restart");
        fresh.clock.start();fresh.clock.pause();
        restored=HundredState.load(fresh.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
        check(!HundredController.applyDefaults(restored)&&restored.clock.status()==HundredClock.Status.PAUSED,"saved PAUSED preserved");
        fresh.clock.complete();
        restored=HundredState.load(fresh.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
        check(!HundredController.applyDefaults(restored)&&restored.clock.status()==HundredClock.Status.COMPLETE,"saved COMPLETE preserved");
        CompoundTag legacy=fresh.save(new CompoundTag(),server.registryAccess());legacy.remove("defaultsApplied");legacy.putInt("schema",1);legacy.putString("status","OFF");
        restored=HundredState.load(legacy,server.registryAccess());
        check(!HundredController.applyDefaults(restored)&&restored.clock.status()==HundredClock.Status.OFF,"legacy OFF challenge not implicitly restarted");
        HundredConfig.ENABLED_BY_DEFAULT.set(false);
        check(!HundredController.applyDefaults(new HundredState()),"automatic start can be disabled in config");
        HundredConfig.ENABLED_BY_DEFAULT.set(true);HundredConfig.UNVALIDATED_TEST_POOL.set(false);
        check(!HundredController.applyDefaults(new HundredState()),"explicit pool disable still prevents auto start");
        HundredConfig.ENABLED_BY_DEFAULT.set(oldDefault);
        HundredConfig.UNVALIDATED_TEST_POOL.set(false);
        check(HundredController.command(server,"start",0)!=null,"production safety gate rejects start");
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        check(HundredController.command(server,"start",0)==null,"explicit test pool start");
        FakePlayer player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HundredTest"));
        io.netty.channel.embedded.EmbeddedChannel fixtureChannel=new io.netty.channel.embedded.EmbeddedChannel();
        try {
            var channelField=net.minecraft.network.Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);channelField.set(player.connection.getConnection(),fixtureChannel);
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
        player.setGameMode(GameType.SURVIVAL);player.moveTo(0,-60,0,0,0);
        List<ServerPlayer> fixturePlayers=mutablePlayers(server);
        fixturePlayers.add(player);
        release=()->{fixturePlayers.remove(player);fixtureChannel.finishAndReleaseAll();};
        boolean asynchronous=false;
        try {
            check(HundredController.eligible(player),"survival eligibility");
            player.setGameMode(GameType.CREATIVE);check(!HundredController.eligible(player),"creative excluded");
            player.setGameMode(GameType.ADVENTURE);check(HundredController.eligible(player),"adventure eligibility");
            player.setGameMode(GameType.SURVIVAL);
            // Explicit test-world chunk preparation; production spawner never calls getChunk.
            for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)level.getChunk(x,z);
            // Match production warn(): each new siege receives a fresh ownership UUID.
            s.raid=UUID.randomUUID();
            s.phase=HundredState.Phase.ACTIVE;s.participants.add(player.getUUID());s.origins.put(player.getUUID(),new HundredState.Origin(0,-60,0));
            s.dimension=level.dimension().location().toString();s.anchorY=-60;
            Set<UUID> previousIds=Set.copyOf(s.entities.keySet());
            int before=s.entities.size();
            boolean spawned=HundredSpawner.spawn(level,player,s,0,0);
            if(!spawned)for(int x:new int[]{-48,0,48})for(int z:new int[]{-48,0,48}){
                BlockPos p=new BlockPos(x,level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
                System.out.println("HUNDRED_TEST spawn diagnostic "+p+" loaded="+level.isLoaded(p)+" entityTicking="+level.isPositionEntityTicking(p)+" sky="+level.canSeeSky(p)+" below="+level.getBlockState(p.below()));
            }
            check(spawned,"flat-ground loaded outdoor spawn (collision regression)");
            check(s.entities.size()==before+1,"one UUID reserved");
            UUID id=s.entities.keySet().stream().filter(key->!previousIds.contains(key)).findFirst().orElseThrow();Mob mob=(Mob)level.getEntity(id);
            check(mob!=null&&mob.distanceToSqr(player)>=32*32&&mob.distanceToSqr(player)<=64*64,"exact final-position spawn radius 32..64");
            check(HundredController.targetFor(mob)==player,"active player target");
            var cap=HundredSafety.holder().getExisting(mob).orElseThrow();
            check(cap.isInitialized()&&cap.getLevel()>0&&cap.getLevel()<=300,"L2 initialized and capped");
            check(HundredSafety.traitsSafe(cap),"safe trait whitelist");
            int[] oldBases={HundredConfig.NORMAL_BASE_LEVEL.get(),HundredConfig.ELITE_BASE_LEVEL.get(),HundredConfig.BOSS_BASE_LEVEL.get()};
            int[] oldCaps={HundredConfig.NORMAL_TRAIT_CAP.get(),HundredConfig.ELITE_TRAIT_CAP.get(),HundredConfig.BOSS_TRAIT_CAP.get()};
            HundredConfig.NORMAL_BASE_LEVEL.set(33);HundredConfig.ELITE_BASE_LEVEL.set(66);HundredConfig.BOSS_BASE_LEVEL.set(99);
            HundredConfig.NORMAL_TRAIT_CAP.set(3);HundredConfig.ELITE_TRAIT_CAP.set(1);HundredConfig.BOSS_TRAIT_CAP.set(2);
            try {
                for(int role=0;role<3;role++) {
                    LivingEntity fixture=(LivingEntity)mob.getType().create(level);
                    fixture.getPersistentData().putUUID(HundredSafety.RAID,UUID.randomUUID());fixture.getPersistentData().putInt(HundredSafety.ROLE,role);
                    var fixtureCap=HundredSafety.holder().getOrCreate(fixture);var original=fixtureCap.getConfigCache(fixture);
                    int previousCap=original.maxTraitCount;
                    HundredSafety.prepare(fixture,fixtureCap);var configured=fixtureCap.getConfigCache(fixture);
                    check(configured.difficulty().base()==(role+1)*33&&configured.maxTraitCount==new int[]{3,1,2}[role],"configured base and trait cap applied to actual L2 role "+role);
                    check(configured!=original&&original.maxTraitCount==previousCap,"role "+role+" configuration does not mutate shared datapack config");
                }
            }finally {
                HundredConfig.NORMAL_BASE_LEVEL.set(oldBases[0]);HundredConfig.ELITE_BASE_LEVEL.set(oldBases[1]);HundredConfig.BOSS_BASE_LEVEL.set(oldBases[2]);
                HundredConfig.NORMAL_TRAIT_CAP.set(oldCaps[0]);HundredConfig.ELITE_TRAIT_CAP.set(oldCaps[1]);HundredConfig.BOSS_TRAIT_CAP.set(oldCaps[2]);
            }
            int initial=cap.getLevel();cap.reinit(mob,20,false);
            check(cap.getLevel()>0&&cap.getLevel()<=300,"reinit nonnull private difficulty");
            int reinitialized=cap.getLevel();
            System.out.println("HUNDRED_TEST birthLevel="+initial+" fixedReinitLevel="+reinitialized);
            double stage=mob.getPersistentData().getDouble("GuzhenrenHundredMultiplier");
            s.clock.setDay(76);cap.reinit(mob,20,false);
            check(mob.getPersistentData().getDouble("GuzhenrenHundredMultiplier")==stage,"existing mob retains original stage snapshot");
            check(cap.getLevel()==reinitialized,"same-input repeated init does not compound stage multiplier");
            LivingEntity copy=(LivingEntity)mob.getType().create(level);
            var copyCap=HundredSafety.holder().getOrCreate(copy);copyCap.copyFrom(mob,copy,cap);
            check(copyCap.getLevel()==cap.getLevel(),"COPY inherits final level without applying multiplier twice");
            var petType=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("guzhenren:tu_quan"));
            TamableAnimal pet=(TamableAnimal)petType.create(level);pet.setOwnerUUID(UUID.randomUUID());
            check(HundredGrowth.protectedEntity(pet),"offline owner UUID pet exclusion");
            var petCap=HundredSafety.holder().getOrCreate(pet);
            petCap.init(level,pet,dev.xkmc.l2hostility.content.capability.chunk.ChunkDifficulty.at(level,player.blockPosition()).orElseThrow());
            check(petCap.getLevel()==0&&petCap.traits.isEmpty(),"owned pet actual L2 Pre cancellation");
            var npcType=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("guzhenren:ren_wu_npc_1"));
            LivingEntity npc=(LivingEntity)npcType.create(level);
            check(HundredGrowth.protectedEntity(npc),"NPC tag exclusion");
            var npcCap=HundredSafety.holder().getOrCreate(npc);
            npcCap.init(level,npc,dev.xkmc.l2hostility.content.capability.chunk.ChunkDifficulty.at(level,player.blockPosition()).orElseThrow());
            check(npcCap.getLevel()==0&&npcCap.traits.isEmpty(),"NPC actual L2 Pre cancellation");
            if(Hundred1122.enabled()){
                LivingEntity factionNpc=(LivingEntity)BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("guzhenren:gu_xiu")).create(level);
                check(HundredGrowth.protectedEntity(factionNpc),"11.22 faction GuXiu NPC excluded");
                var factionCap=HundredSafety.holder().getOrCreate(factionNpc);
                factionCap.init(level,factionNpc,dev.xkmc.l2hostility.content.capability.chunk.ChunkDifficulty.at(level,player.blockPosition()).orElseThrow());
                check(factionCap.getLevel()==0&&factionCap.traits.isEmpty(),"11.22 faction NPC receives no L2 levels or traits");
                factionNpc.discard();
            }
            TamableAnimal scripted=(TamableAnimal)petType.create(level);
            scripted.moveTo(12.5,-60,0,0,0);level.addFreshEntity(scripted);
            scripted.setOwnerUUID(UUID.randomUUID()); // Native scripts can set ownership AFTER addFreshEntity.
            LivingEntity rejected=(LivingEntity)petType.create(level);rejected.moveTo(14.5,-60,0,0,0);
            rejected.getPersistentData().putBoolean("HundredCancelFixture",true);
            check(!level.addFreshEntity(rejected),"late listener cancels fixture join");
            var saved=s.save(new CompoundTag(),server.registryAccess());var loaded=HundredState.load(saved,server.registryAccess());
            check(loaded.clock.ticks()==s.clock.ticks(),"real NBT clock roundtrip");
            check(loaded.entities.equals(s.entities),"real NBT UUID ledger roundtrip");
            check(loaded.origins.equals(s.origins),"real NBT participant origins roundtrip");
            int dropsBefore=level.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(4)).size();
            mob.hurt(level.damageSources().genericKill(),Float.MAX_VALUE);
            check(mob.isDeadOrDying(),"native candidate actually dies");
            int dropsAfter=level.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(4)).size();
            check(dropsBefore==dropsAfter,"native death drop tail and L2 drops suppressed");
            // Model the first wave as exactly this mob; let the REAL tick controller settle it.
            s.perWave=1;s.totalPlanned=2;s.spawned=1;s.wave=0;s.killed=0;
            s.realmPlan=HundredConfig.raidPlan(HundredRules.day(s.clock.ticks()),1,0);
            asynchronous=true;
            after(2,()->{
                var scriptCap=HundredSafety.holder().getExisting(scripted);
                check(scriptCap.isEmpty()||(scriptCap.get().getLevel()==0&&scriptCap.get().traits.isEmpty()),"post-join script ownership is protected before fallback initialization");
                scripted.discard();
                var rejectedCap=HundredSafety.holder().getExisting(rejected);
                check(rejectedCap.isEmpty()||!rejectedCap.get().isInitialized(),"canceled join never receives fallback initialization");
                check(!s.entities.containsKey(id)&&s.killed==1,"death confirmed next tick; reservation released once");
                after(2,()->{
                    check(s.killed==1,"death is not counted twice");
                    long beforeTicks=s.clock.ticks();player.setGameMode(GameType.CREATIVE);
                    after(3,()->{
                        check(s.clock.ticks()==beforeTicks,"no eligible players pauses real tick clock");
                        player.setGameMode(GameType.ADVENTURE);long old=s.clock.ticks();
                        level.setDayTime(999999);
                        after(3,()->{
                            check(s.clock.ticks()==old+3,"adventure advances exactly once per tick; time set ignored");
                            player.setGameMode(GameType.SURVIVAL);
                            pollNormal(server,s,level,0);
                        });
                    });
                });
            });
        }finally{if(!asynchronous)release.run();}
    }
    private static void killLive(HundredState s,ServerLevel level) {
        for(UUID id:new ArrayList<>(s.entities.keySet())){
            Entity e=level.getEntity(id);
            if(e instanceof LivingEntity living&&living.isAlive()&&!HundredFinalBoss.isBoss(living))
                living.hurt(level.damageSources().genericKill(),Float.MAX_VALUE);
        }
    }
    private static void pollNormal(MinecraftServer server,HundredState s,ServerLevel level,int attempts) {
        if(s.phase==HundredState.Phase.IDLE) {
            check(s.killed==2&&s.clock.status()==HundredClock.Status.RUNNING,"both normal waves cleared without completing challenge");
            check(HundredController.command(server,"pause",0)==null,"pause");
            long frozen=s.clock.ticks();
            after(3,()->{
                check(s.clock.ticks()==frozen,"paused clock stays frozen");
                check(HundredController.command(server,"resume",0)==null,"resume");
                s.clock.setDay(100);s.clock.beginFinal();s.phase=HundredState.Phase.ACTIVE;s.finalRaid=true;
                s.finalBossExpected=true;s.wave=0;s.spawned=0;s.killed=0;s.perWave=1;s.totalPlanned=3;s.bossPlanned=1;s.bossKilled=0;s.elapsed=0;
                s.realmPlan=HundredConfig.raidPlan(100,1,1);
                // Restore participant snapshot after pause interrupted it.
                ServerPlayer p=server.getPlayerList().getPlayers().get(0);
                s.participants.add(p.getUUID());s.origins.put(p.getUUID(),new HundredState.Origin(0,-60,0));
                pollFinal(server,s,level,0);
            });return;
        }
        if(attempts>80)throw new AssertionError("normal wave did not finish");
        killLive(s,level);after(4,()->pollNormal(server,s,level,attempts+1));
    }
    private static void pollFinal(MinecraftServer server,HundredState s,ServerLevel level,int attempts) {
        if(s.clock.status()==HundredClock.Status.COMPLETE) {
            check(s.killed==3&&s.bossKilled==1&&s.liveInRaid()==0&&s.clock.growthEnabled(),"final two waves and boss confirmed; COMPLETE retains growth");
            check(HundredController.command(server,"stop",0)==null,"stop completed challenge");
            check(HundredController.command(server,"start",0)==null,"start fresh after explicit stop");
            s.clock.setDay(100);s.clock.beginFinal();s.phase=HundredState.Phase.ACTIVE;s.finalRaid=true;
            s.finalBossExpected=true;s.wave=0;s.spawned=0;s.perWave=8;s.totalPlanned=18;s.killed=0;s.bossPlanned=1;s.bossKilled=0;s.elapsed=0;s.absentTicks=0;
            s.lastResult="restart integration fixture";s.setDirty();release.run();
            System.out.println("HUNDRED_TEST SUMMARY PASS "+passed+"; restart fixture saved; server-side fake players are NOT client combat acceptance");return;
        }
        if(attempts>80)throw new AssertionError("final wave did not finish: status="+s.clock.status()+" phase="+s.phase+" beasts="+s.killed+"/"+s.totalPlanned+" boss="+s.bossKilled+"/"+s.bossPlanned+" defeated="+s.finalBossDefeated+" result="+s.lastResult+" tracked="+s.entities.keySet().stream().map(id->{var e=level.getEntity(id);return id+":"+(e==null?"missing":e.getType()+" alive="+e.isAlive()+" removed="+e.isRemoved()+(e instanceof LivingEntity l?" health="+l.getHealth():""));}).toList());
        killLive(s,level);
        if(s.finalBossId!=null&&level.getEntity(s.finalBossId) instanceof LivingEntity boss&&boss.isAlive()){
            ServerPlayer participant=server.getPlayerList().getPlayers().getFirst();
            // Drive the player-attributed death contract tested by HundredBossTests.
            boss.die(level.damageSources().playerAttack(participant));
            boss.setHealth(0);
        }
        after(4,()->pollFinal(server,s,level,attempts+1));
    }
    @SuppressWarnings("unchecked") private static List<ServerPlayer> mutablePlayers(MinecraftServer server) {
        // NeoForge exposes an unmodifiable view; test-only fixture touches the backing list.
        try {
            var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
            field.setAccessible(true);return (List<ServerPlayer>)field.get(server.getPlayerList());
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private static void verifyRestart(MinecraftServer server) {
        HundredState s=HundredState.get(server);
        check(s.clock.status()==HundredClock.Status.WAIT_RETRY,"restart final interrupted without replay");
        check(s.clock.ticks()==HundredRules.FINAL_TICK,"restart retains day100");
        check(s.phase==HundredState.Phase.IDLE,"restart has no active wave");
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        check(HundredController.command(server,"retry",0)==null,"admin retry after restart");
        check(HundredController.command(server,"stop",0)==null&&!s.clock.growthEnabled(),"stop restores new initialization rules");
        HundredConfig.UNVALIDATED_TEST_POOL.set(false);
        System.out.println("HUNDRED_TEST RESTART SUMMARY PASS");
    }
    private static void defaults(MinecraftServer server) {
        HundredState s=HundredState.get(server);
        // 1.5.0: the default-on switch stays, but the unvalidated candidate pool is gated off.
        check(HundredConfig.ENABLED_BY_DEFAULT.get()&&!HundredConfig.UNVALIDATED_TEST_POOL.get(),"fresh generated config keeps default-on switch, candidate pool gated off");
        check(s.defaultsApplied&&s.clock.status()!=HundredClock.Status.RUNNING,"gate closed means the world does not auto-start a hundred-day run");
        check(HundredController.command(server,"start",0)!=null,"start refused while the candidate pool is unvalidated");
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        check(HundredController.command(server,"start",0)==null,"administrator can start after opting into the candidate pool");
        check(HundredController.command(server,"stop",0)==null,"administrator can stop automatic challenge");
        System.out.println("HUNDRED_TEST DEFAULTS SUMMARY PASS");
    }
    private static void matrix(MinecraftServer server) throws ReflectiveOperationException {
        passed=0;ServerLevel level=server.overworld();HundredState s=HundredState.get(server);
        int oldWarning=HundredConfig.WARNING_SECONDS.get(),oldGrace=HundredConfig.LEAVE_GRACE_SECONDS.get();
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);HundredConfig.WARNING_SECONDS.set(60);HundredConfig.LEAVE_GRACE_SECONDS.set(1);
        HundredController.command(server,"stop",0);
        check(HundredController.command(server,"start",0)==null,"matrix new challenge");
        var players=mutablePlayers(server);
        List<FakePlayer> fixtures=new ArrayList<>();
        List<io.netty.channel.embedded.EmbeddedChannel> channels=new ArrayList<>();
        var channelField=net.minecraft.network.Connection.class.getDeclaredField("channel");channelField.setAccessible(true);
        for(int i=0;i<3;i++) {
            FakePlayer p=new FakePlayer(level,new GameProfile(new UUID(0,i+1),"Matrix"+i));
            var channel=new io.netty.channel.embedded.EmbeddedChannel();channelField.set(p.connection.getConnection(),channel);
            p.setGameMode(GameType.SURVIVAL);p.moveTo(i==2?250:i*40,-60,0,0,0);
            fixtures.add(p);channels.add(channel);players.add(p);
        }
        FakePlayer a=fixtures.get(0),b=fixtures.get(1),c=fixtures.get(2);
        release=()->{
            players.removeAll(fixtures);channels.forEach(io.netty.channel.embedded.EmbeddedChannel::finishAndReleaseAll);
            HundredController.command(server,"stop",0);HundredConfig.WARNING_SECONDS.set(oldWarning);
            HundredConfig.LEAVE_GRACE_SECONDS.set(oldGrace);HundredConfig.UNVALIDATED_TEST_POOL.set(false);
        };
        var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);warn.setAccessible(true);
        warn.invoke(null,server,s,false,120000L);
        check(s.participants.equals(Set.of(a.getUUID(),b.getUUID()))&&s.perWave==12,"nearby pair grouped; distant player excluded; 12 per wave");
        HundredController.command(server,"pause",0);HundredController.command(server,"resume",0);
        warn.invoke(null,server,s,false,240000L);
        check(s.participants.equals(Set.of(c.getUUID()))&&s.perWave==8,"oldest unbesieged distant group selected next");
        HundredController.command(server,"pause",0);HundredController.command(server,"resume",0);
        players.remove(c);players.add(c); // Same UUID reconnect, fairness must survive.
        warn.invoke(null,server,s,false,360000L);
        check(s.participants.equals(Set.of(a.getUUID(),b.getUUID())),"reconnect cannot reset persisted attack order");
        s.phase=HundredState.Phase.ACTIVE;s.elapsed=0;s.perWave=8;s.totalPlanned=16;s.spawned=0;
        s.realmPlan=HundredConfig.raidPlan(HundredRules.day(s.clock.ticks()),8,0);
        check(HundredSpawner.spawn(level,a,s,0),"matrix active horde spawn");
        UUID id=s.entities.keySet().iterator().next();Mob mob=(Mob)level.getEntity(id);
        long before=s.clock.ticks();a.setHealth(0);
        check(HundredController.targetFor(mob)==b,"dead participant replaced by alive teammate");
        after(3,()->{
            check(s.phase==HundredState.Phase.ACTIVE&&s.clock.ticks()>before,"individual death retains challenge and active group");
            a.setHealth(a.getMaxHealth());
            check(HundredController.eligible(a)&&s.participants.contains(a.getUUID()),"return after death retains participant progress");
            a.moveTo(500,-60,0,0,0);b.moveTo(500,-60,40,0,0);
            check(HundredController.targetFor(mob)==null,"all members leave origins; distant bystander cannot take target");
            after(22,()->{
                check(s.phase==HundredState.Phase.IDLE&&s.killed==0&&s.entities.isEmpty(),"all leave cancels only mode entities without victory");
                check(s.clock.status()==HundredClock.Status.RUNNING,"ordinary failure retains running challenge");
                a.moveTo(0,-60,0,0,0);b.moveTo(40,-60,0,0,0);c.moveTo(250,-60,0,0,0);
                try{warn.invoke(null,server,s,true,HundredRules.FINAL_TICK);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
                players.removeAll(fixtures);
                after(22,()->{
                    check(s.clock.status()==HundredClock.Status.WAIT_RETRY&&s.clock.ticks()==HundredRules.FINAL_TICK,"final all-disconnect fails at day100");
                    long frozen=s.clock.ticks();
                    after(3,()->{
                        check(s.clock.ticks()==frozen&&s.phase==HundredState.Phase.IDLE,"offline final failure does not replay");
                        check(HundredController.command(server,"retry",0)==null,"administrator can retry failed final");
                        s.phase=HundredState.Phase.ACTIVE;s.finalRaid=true;s.elapsed=HundredConfig.TIMEOUT_SECONDS.get()*20;s.absentTicks=0;
                        players.add(a);s.participants.add(a.getUUID());s.origins.put(a.getUUID(),new HundredState.Origin(0,-60,0));
                        after(2,()->{
                            check(s.clock.status()==HundredClock.Status.WAIT_RETRY&&s.phase==HundredState.Phase.IDLE,"final timeout returns to retry state");
                            release.run();System.out.println("HUNDRED_TEST MATRIX SUMMARY PASS "+passed+"; fake-player lifecycle, not human multiplayer combat");
                        });
                    });
                });
            });
        });
    }
    /**
     * The aggregate spawn diagnostics are only useful if a refusal actually reaches status/log.
     * This drives one deterministic refusal (zero global cap) through the real spawner and checks
     * both the counters and the operator-facing text, then restores the config and clears them.
     */
    private static void spawnDiag(MinecraftServer server) {
        passed=0;var level=server.overworld();var s=HundredState.get(server);
        net.guzhenren.malice.hundred.SpawnDiagnostics.reset();
        boolean pool=HundredConfig.UNVALIDATED_TEST_POOL.get();
        int cap=HundredConfig.GLOBAL_CAP.get();
        // The gate runs before the cap, so the candidate pool must be open for the cap to be reached.
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        try {
            HundredConfig.GLOBAL_CAP.set(0);
            check(!HundredSpawner.spawnMinion(level,null,s),"zero global cap refuses the spawn");
            check(net.guzhenren.malice.hundred.SpawnDiagnostics.count(
                    net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.GLOBAL_CAP)==1,"refusal counted once");
            check(net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures()==1,"no other reason recorded");
            check(net.guzhenren.malice.hundred.SpawnDiagnostics.spawnedCount()==0,"nothing counted as spawned");
            String line=net.guzhenren.malice.hundred.SpawnDiagnostics.line();
            check(line.contains("生成诊断")&&line.contains("达到全服上限"),"line names the dominant reason: "+line);
            check(HundredController.status(server).contains("生成诊断"),"status surfaces the diagnostics");
            HundredConfig.GLOBAL_CAP.set(cap);
            net.guzhenren.malice.hundred.SpawnDiagnostics.reset();
            check(!HundredController.status(server).contains("生成诊断"),"status hides a clean counter");
            // A successful spawn must be counted as spawned, not as a failure. Needs a real
            // online player as the summon anchor, so it is only asserted when one is present.
            var online=server.getPlayerList().getPlayers();
            if(online.isEmpty()) {
                System.out.println("HUNDRED_SPAWNDIAG SKIP live-success; no player online to anchor a summon");
            } else {
                long before=s.entities.size();
                boolean spawned=HundredSpawner.spawnMinion(level,online.get(0),s);
                check(spawned&&s.entities.size()==before+1,"minion spawned after restore");
                check(net.guzhenren.malice.hundred.SpawnDiagnostics.spawnedCount()==1,"success counted");
                check(net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures()==0,"clean run has no failures");
                for(UUID id:new ArrayList<>(s.entities.keySet()))s.entities.remove(id);
                s.setDirty();
            }
        } finally {
            HundredConfig.GLOBAL_CAP.set(cap);
            HundredConfig.UNVALIDATED_TEST_POOL.set(pool);
            net.guzhenren.malice.hundred.SpawnDiagnostics.reset();
        }
        System.out.println("HUNDRED_SPAWNDIAG SUMMARY PASS "+passed+"; counters, status text and reset");
    }
    /** Runs percentage rewards against native data, scoreboard recomputation and saved milestones. */
    private static void rewards(MinecraftServer server) {
        passed=0;var level=server.overworld();var s=HundredState.get(server);
        boolean on=HundredConfig.REWARDS_ENABLED.get();int last=s.lastRewardDay;
        FakePlayer p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HundredReward"));
        FakePlayer q=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HundredReward2"));
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var channel2=new io.netty.channel.embedded.EmbeddedChannel();var board=server.getScoreboard();
        try {
            var connection=net.minecraft.network.Connection.class.getDeclaredField("channel");
            connection.setAccessible(true);connection.set(p.connection.getConnection(),channel);connection.set(q.connection.getConnection(),channel2);
            var vars=p.getData(net.guzhenren.network.GuzhenrenModVariables.PLAYER_VARIABLES);
            var other=q.getData(net.guzhenren.network.GuzhenrenModVariables.PLAYER_VARIABLES);
            var dao=java.util.Arrays.stream(vars.getClass().getFields()).filter(f->f.getType()==double.class
                    &&(f.getName().startsWith("daohen_")||f.getName().startsWith("dahen_"))&&!f.getName().equals("daohen_zong"))
                    .sorted(java.util.Comparator.comparing(java.lang.reflect.Field::getName)).toList();
            check(dao.size()==44,"all 44 native dao paths inventoried");
            for(var f:dao){f.setDouble(vars,0);f.setDouble(other,0);}
            vars.daohen_lidao=100;vars.daohen_shuidao=50;vars.daohen_zong=99999;vars.shouyuan=50;
            vars.zuida_jingli=100;vars.zuida_hunpo=200;vars.zuida_zhenyuan=80;
            other.daohen_shuidao=200;other.zuida_jingli=50;
            for(String name:List.of("gjl","smz")) {
                var obj=board.getObjective(name);
                if(obj==null)obj=board.addObjective(name,net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY,
                        net.minecraft.network.chat.Component.literal(name),net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.INTEGER,false,null);
                board.getOrCreatePlayerScore(p,obj).set(name.equals("gjl")?7:100);
                board.getOrCreatePlayerScore(q,obj).set(name.equals("gjl")?20:200);
            }
            s.lastRewardDay=0;HundredConfig.REWARDS_ENABLED.set(false);
            check(!HundredRewards.grant(server,s,List.of(p),10)&&vars.daohen_lidao==100,"disabled pays nothing");
            check(s.lastRewardDay==10,"disabled milestone consumed without later backfill");
            HundredConfig.REWARDS_ENABLED.set(true);s.lastRewardDay=0;
            check(!HundredRewards.grant(server,s,List.of(p),9),"ordinary days pay nothing");
            check(HundredRewards.grant(server,s,List.of(p,p,q),10),"ten-day payout with unique multiplayer roster");
            check(vars.daohen_lidao==110&&vars.daohen_shuidao==50&&vars.daohen_zong==99999,"only highest actual path grows, total ignored");
            check(other.daohen_shuidao==220,"second player grows own highest path without splitting");
            check(vars.shouyuan==50,"lifespan never rewarded");
            check(vars.zuida_jingli==110&&vars.zuida_hunpo==220,"energy and soul caps grow ten percent");
            check(vars.zuida_zhenyuan==80,"essence cap remains unchanged");
            check(board.getPlayerScoreInfo(p,board.getObjective("smz")).value()==110,"base health grows ten percent");
            check(board.getPlayerScoreInfo(q,board.getObjective("smz")).value()==220,"each player's own base health grows");
            check(board.getPlayerScoreInfo(p,board.getObjective("gjl")).value()==7
                    &&Math.abs(p.getPersistentData().getCompound("PlayerPersisted").getDouble("guzhenren_malice_reward_fraction_gjl")-.7)<1e-8,"integer score preserves fractional progress");
            check(!HundredRewards.grant(server,s,List.of(p,q),10)&&vars.daohen_lidao==110,"same milestone never pays twice");
            var restored=new net.guzhenren.network.GuzhenrenModVariables.PlayerVariables();
            restored.deserializeNBT(level.registryAccess(),vars.serializeNBT(level.registryAccess()));
            check(restored.daohen_lidao==110&&restored.zuida_jingli==110&&restored.zuida_hunpo==220&&restored.shouyuan==50,"native NBT preserves growth");
            var saved=s.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
            var loaded=HundredState.load(saved,level.registryAccess());
            check(loaded.lastRewardDay==10&&!HundredRewards.grant(server,loaded,List.of(p),10),"saved milestone blocks restart duplicate");
            saved.remove("lastRewardDay");saved.putLong("ticks",49*HundredRules.DAY);
            check(HundredState.load(saved,level.registryAccess()).lastRewardDay==50,"old saves skip historical milestones");
            net.guzhenren.procedures.PlayerShuXingProcedure.execute(level,p.getX(),p.getY(),p.getZ(),p);
            check(board.getPlayerScoreInfo(p,board.getObjective("smz")).value()==110,"native recomputation keeps base score");
            check(HundredRewards.grant(server,s,List.of(p),20)&&vars.daohen_lidao==121,"percentage rewards compound");
            check(board.getPlayerScoreInfo(p,board.getObjective("gjl")).value()==8
                    &&Math.abs(p.getPersistentData().getCompound("PlayerPersisted").getDouble("guzhenren_malice_reward_fraction_gjl")-.47)<1e-8,"small score fractional rewards compound");
            for(var f:dao)f.setDouble(vars,0);
            s.lastRewardDay=20;check(HundredRewards.grant(server,s,List.of(p),30),"zero dao still permits base growth");
            check(dao.stream().allMatch(f->{try{return f.getDouble(vars)==0;}catch(Exception ex){throw new IllegalStateException(ex);}}),"no dao created from zero");
            for(var f:dao) {
                for(var reset:dao)reset.setDouble(vars,0);
                f.setDouble(vars,100);s.lastRewardDay=0;
                check(HundredRewards.grant(server,s,List.of(p),10)&&f.getDouble(vars)==110,"highest path supported: "+f.getName());
            }
            for(var f:dao)f.setDouble(vars,100);
            s.lastRewardDay=0;HundredRewards.grant(server,s,List.of(p),10);
            long grown=0;for(var f:dao)if(f.getDouble(vars)==110)grown++;
            check(grown==1&&dao.getFirst().getDouble(vars)==110,"ties select exactly one deterministic path");
            board.getOrCreatePlayerScore(p,board.getObjective("gjl")).set(Integer.MAX_VALUE);
            double before=vars.zuida_jingli;s.lastRewardDay=0;
            check(!HundredRewards.grant(server,s,List.of(p),10)&&vars.zuida_jingli==before,"overflow rejects entire player payout");
            check(!HundredRewards.grant(server,s,List.of(p),10),"failed payout milestone cannot repeat");
            s.lastRewardDay=0;check(!HundredRewards.grant(server,s,List.of(),100)&&s.lastRewardDay==100,"empty final milestone consumed");
            check(p.getInventory().isEmpty()&&q.getInventory().isEmpty(),"no item rewards");
        } catch(ReflectiveOperationException ex) {throw new IllegalStateException(ex);
        } finally {
            HundredConfig.REWARDS_ENABLED.set(on);s.lastRewardDay=last;s.setDirty();
            board.resetAllPlayerScores(p);board.resetAllPlayerScores(q);
            p.discard();q.discard();channel.finishAndReleaseAll();channel2.finishAndReleaseAll();
        }
        System.out.println("HUNDRED_REWARD SUMMARY PASS "+passed+"; percentage growth, 44 dao paths, multiplayer, persistence, no lifespan, overflow");
    }
    private static void stress(MinecraftServer server) throws ReflectiveOperationException {
        stress(server,200);
    }
    private static void stress(MinecraftServer server,int duration) throws ReflectiveOperationException {
        passed=0;var level=server.overworld();var s=HundredState.get(server);
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);HundredController.command(server,"stop",0);
        check(HundredController.command(server,"start",0)==null,"stress fixture start");
        FakePlayer p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"HundredLoad"));
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var field=net.minecraft.network.Connection.class.getDeclaredField("channel");field.setAccessible(true);field.set(p.connection.getConnection(),channel);
        p.setGameMode(GameType.SURVIVAL);p.moveTo(0,-60,0,0,0);
        var players=mutablePlayers(server);players.add(p);release=()->{players.remove(p);channel.finishAndReleaseAll();};
        s.clock=HundredClock.restore("RUNNING",130000,false);
        var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);
        warn.setAccessible(true);warn.invoke(null,server,s,false,120000L);
        check(s.warningTicks==HundredConfig.WARNING_SECONDS.get()*20,"overdue normal siege still receives full warning");
        s.clock.setDay(76);s.phase=HundredState.Phase.ACTIVE;s.raid=UUID.randomUUID();
        s.dimension=level.dimension().location().toString();s.participants.add(p.getUUID());s.origins.put(p.getUUID(),new HundredState.Origin(0,-60,0));
        s.perWave=24;s.totalPlanned=48;s.wave=0;s.spawned=0;s.killed=0;s.elapsed=0;s.absentTicks=0;
        Map<BlockPos,net.minecraft.world.level.block.state.BlockState> blocks=new LinkedHashMap<>();
        for(int x=-3;x<=3;x++)for(int y=0;y<3;y++){
            BlockPos pos=new BlockPos(x,-60+y,3);
            var block=(x%2==0?net.minecraft.world.level.block.Blocks.OAK_PLANKS:net.minecraft.world.level.block.Blocks.COBBLESTONE).defaultBlockState();
            level.setBlockAndUpdate(pos,block);blocks.put(pos,block);
        }
        BlockPos chestPos=new BlockPos(0,-60,2);level.setBlockAndUpdate(chestPos,net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        var chest=(net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(chestPos);
        chest.setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,7));
        var chestNbt=chest.saveWithFullMetadata(level.registryAccess());
        ItemEntity drop=new ItemEntity(level,0,-59,0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE));
        level.addFreshEntity(drop);
        HundredTrace.IDS.add(drop.getUUID());
        Set<String> types=new HashSet<>();
        for(int attempt=0;attempt<256&&s.entities.size()<64;attempt++)HundredSpawner.spawn(level,p,s,0,4);
        for(UUID id:s.entities.keySet()){
            Entity e=level.getEntity(id);if(e!=null)types.add(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
        }
        check(s.entities.size()==64,"64 real live candidate entities reserved");
        check(s.entities.keySet().stream().allMatch(id->{Entity e=level.getEntity(id);return e!=null&&e.distanceToSqr(p)>=32*32&&e.distanceToSqr(p)<=64*64;}),"all 64 actual spawn positions remain in exact radius");
        Map<UUID,Mob> original=new HashMap<>();
        for(UUID id:s.entities.keySet()){original.put(id,(Mob)level.getEntity(id));HundredTrace.IDS.add(id);}
        check(!HundredSpawner.spawn(level,p,s,0,4)&&s.entities.size()==64,"65th spawn rejected");
        System.out.println("HUNDRED_STRESS pool="+types+" baselineAverageMs="+server.getAverageTickTimeNanos()/1e6);
        after(duration,()->{
            System.out.println("HUNDRED_STRESS lifecycle phase="+s.phase+" reserved="+s.entities.size()+" confirmedDeaths="+s.killed+" playerAlive="+p.isAlive()+" elapsed="+s.elapsed+" reason="+s.lastResult);
            for(var entry:original.entrySet())if(!s.entities.containsKey(entry.getKey())){
                Mob m=entry.getValue();System.out.println("HUNDRED_STRESS missing="+BuiltInRegistries.ENTITY_TYPE.getKey(m.getType())+" alive="+m.isAlive()+" removed="+m.getRemovalReason()+" lastAttacker="+m.getLastHurtByMob());
            }
            check(s.entities.size()==64,"64 live reservations retained for "+duration+" real server ticks");
            check(blocks.entrySet().stream().allMatch(e->level.getBlockState(e.getKey()).equals(e.getValue())),"wood/cobblestone wall sample unchanged after AI siege");
            check(chestNbt.equals(chest.saveWithFullMetadata(level.registryAccess())),"chest NBT and seven diamonds unchanged");
            long[] times=server.getTickTimesNanos().clone();Arrays.sort(times);
            System.out.println("HUNDRED_STRESS meanMs="+Arrays.stream(times).average().orElse(0)/1e6+" p95Ms="+times[(int)(times.length*.95)-1]/1e6+" maxMs="+times[times.length-1]/1e6);
            System.out.println("HUNDRED_STRESS originalItemBeforeCancel alive="+!drop.isRemoved()+" reason="+drop.getRemovalReason());
            // Isolate cancellation from 200 ticks of item pickup/merging/damage by native entities.
            ItemEntity sentinel=new ItemEntity(level,0,-59,0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE));
            level.addFreshEntity(sentinel);
            check(!sentinel.isRemoved()&&level.getEntity(sentinel.getUUID())==sentinel,"unrelated item present immediately before cancellation");
            check(HundredController.command(server,"stop",0)==null&&s.entities.isEmpty(),"cancel discards all 64 loaded mode entities");
            check(!sentinel.isRemoved()&&level.getEntity(sentinel.getUUID())==sentinel,"unrelated item entity preserved across cancellation without intervening world ticks");
            release.run();HundredConfig.UNVALIDATED_TEST_POOL.set(false);
            HundredTrace.IDS.clear();
            System.out.println("HUNDRED_TEST STRESS SUMMARY PASS "+passed+"; durationTicks="+duration+", not human/client combat certification");
        });
    }
}
