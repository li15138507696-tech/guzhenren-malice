package net.guzhenren.malice.hundred;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.BossEvent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class HundredController {
    private static final Map<MinecraftServer,Runtime> RUNTIMES=new IdentityHashMap<>();
    private static final class Runtime {
        final ServerBossEvent bar=new ServerBossEvent(Component.literal("蛊界百天"),BossEvent.BossBarColor.RED,BossEvent.BossBarOverlay.PROGRESS);
        final Map<UUID,LivingEntity> deaths=new HashMap<>();
        final Set<Mob> goals=Collections.newSetFromMap(new WeakHashMap<>());
        int ticks;
    }
    private HundredController() {}
    private static Runtime runtime(MinecraftServer server){return RUNTIMES.computeIfAbsent(server,k->new Runtime());}
    public static boolean eligible(ServerPlayer p) {
        GameType mode=p.gameMode.getGameModeForPlayer();
        return !p.hasDisconnected() && (mode==GameType.SURVIVAL||mode==GameType.ADVENTURE);
    }
    private static List<ServerPlayer> present(MinecraftServer server,HundredState s) {
        return server.getPlayerList().getPlayers().stream().filter(p->isParticipant(p,s)).toList();
    }
    public static boolean isParticipant(ServerPlayer p,HundredState s) {
        return p.isAlive()&&isParticipantIdentity(p,s);
    }
    public static boolean isParticipantIdentity(ServerPlayer p,HundredState s) {
        return eligible(p)&&s.participants.contains(p.getUUID())
                &&p.serverLevel().dimension().location().toString().equals(s.dimension)&&withinOrigin(p,s);
    }
    private static boolean withinOrigin(ServerPlayer p,HundredState s) {
        var o=s.origins.get(p.getUUID());
        return o!=null && p.distanceToSqr(o.x(),o.y(),o.z())<=128*128;
    }
    public static ServerPlayer targetFor(Mob mob) {
        MinecraftServer server=mob.getServer();if(server==null)return null;
        HundredState s=HundredState.get(server);
        if(!s.current(mob.getUUID())||!mob.level().dimension().location().toString().equals(s.dimension))return null;
        return present(server,s).stream().min(Comparator.comparingDouble(p->p.distanceToSqr(mob))).orElse(null);
    }
    private static HundredState instinctRaidState(Mob mob) {
        if(!(mob.level() instanceof ServerLevel level)||!HundredSafety.marked(mob))return null;
        HundredState state=HundredState.get(level.getServer());
        return state.current(mob.getUUID()) && state.raid.equals(mob.getPersistentData().getUUID(HundredSafety.RAID))
                && level.dimension().location().toString().equals(state.dimension) ? state : null;
    }
    static boolean instinctRaidActive(Mob mob) {return instinctRaidState(mob)!=null;}
    static BeastInstinctRules.RaidPressure instinctRaidPressure(Mob mob) {
        var s=instinctRaidState(mob);
        if(s==null)return null;
        // Wave two does not begin until wave one is dead. Use the spawn/kill ledger
        // so summons never disguise the last two beasts, and unloads aren't counted as kills.
        int deadThisWave=Math.max(0,s.killed-(s.wave==0?0:s.perWave));
        int alive=Math.max(0,s.spawned-deadThisWave);
        return new BeastInstinctRules.RaidPressure(Math.sqrt(mob.distanceToSqr(s.anchorX,s.anchorY,s.anchorZ)),alive);
    }
    static Vec3 instinctRaidAnchor(Mob mob) {
        var s=instinctRaidState(mob);
        return s==null?null:new Vec3(s.anchorX,s.anchorY,s.anchorZ);
    }
    static boolean instinctRaidTarget(Mob mob,LivingEntity target) {
        if(!(target instanceof ServerPlayer p)||p.level()!=mob.level())return false;
        var s=instinctRaidState(mob);
        return s!=null && isParticipant(p,s);
    }
    /** Called on a tactical goal's stagger only; walks the raid roster, not the level/player list. */
    static ServerPlayer instinctRaidFallback(Mob mob) {
        var s=instinctRaidState(mob);
        if(s==null||!(mob.level() instanceof ServerLevel level))return null;
        ServerPlayer nearest=null;double best=Double.POSITIVE_INFINITY;
        for(UUID id:s.participants) {
            if(!(level.getEntity(id) instanceof ServerPlayer p)||!isParticipant(p,s))continue;
            double d=mob.distanceToSqr(p);
            if(d<best){nearest=p;best=d;}
        }
        return nearest;
    }
    private static void announce(MinecraftServer server,String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("[蛊界百天] "+text),false);
        net.guzhenren.malice.GuzhenrenMalice.LOGGER.info("[蛊界百天] {}",text);
    }
    public static String status(MinecraftServer server) {
        HundredState s=HundredState.get(server);
        return "百天="+s.clock.status()+" 第"+HundredRules.day(s.clock.ticks())+"天 / 有效刻="+s.clock.ticks()
                +" / 阶段="+(HundredRules.stage(HundredRules.day(s.clock.ticks()))+1)
                +" / 兽潮最高境界="+HundredRealms.name(HundredRules.realm(HundredRules.day(s.clock.ticks())))+"（混合编队）"
                +" / 围攻="+s.phase+" 波="+(s.wave+1)+" 击败="+s.killed+"/"+s.totalPlanned
                +(s.bossPlanned>0?" 首领="+s.bossKilled+"/"+s.bossPlanned:"")
                +(s.phase==HundredState.Phase.IDLE?"":" / 本场编队="+formationText(s.realmPlan))
                +" / 刷怪占用="+s.spawnReservations()
                +" 待清理="+(s.entities.size()-s.spawnReservations())
                +" / 玄息子="+(s.finalBossDefeated?"已击败":s.finalBossSpawned?"已登场":s.finalBossExpected?"待登场":"无")
                +" / 最近="+s.lastResult+" / 安全池=尚未实战认证（测试候选池="+HundredConfig.UNVALIDATED_TEST_POOL.get()+"）"
                +(SpawnDiagnostics.empty()?"":" / "+SpawnDiagnostics.line());
    }
    public static String command(MinecraftServer server,String action,int day) {
        HundredState s=HundredState.get(server);
        switch(action) {
            case "start" -> {
                String gate=HundredSafety.gate();if(gate!=null)return gate;
                if(!s.clock.start())return "挑战未关闭，不能覆盖现有挑战；先明确执行 stop";
                cancel(server,s,"新挑战");s.challenge=UUID.randomUUID();s.nextRaid=HundredConfig.intervalFor(1);
                s.lastRewardDay=0;
                s.lastAttack.clear();s.attackSequence=0;s.killed=0;s.totalPlanned=0;s.bossKilled=0;s.bossPlanned=0;
                s.finalRaid=false;s.finalBossExpected=false;s.finalBossSpawned=false;s.finalBossDefeated=false;s.finalBossId=null;s.wave=0;s.spawned=0;s.elapsed=0;s.absentTicks=0;s.warningTicks=0;
                s.realmPlan=new int[0];
                announce(server,"已开启：从第1天计时。当前使用未实战认证的测试候选池。");
            }
            case "pause" -> {
                if(!s.clock.pause())return "只能暂停运行中的挑战";
                cancel(server,s,"管理员暂停，当前围攻中断");
            }
            case "resume" -> {
                String gate=HundredSafety.gate();if(gate!=null)return gate;
                if(!s.clock.resume())return "挑战不处于暂停状态";
            }
            case "stop" -> {
                if(!s.clock.stop())return "挑战已经关闭";
                cancel(server,s,"管理员关闭；新初始化妖兽恢复原难度规则");
            }
            case "retry" -> {
                String gate=HundredSafety.gate();if(gate!=null)return gate;
                if(!s.clock.retry())return "只能重试失败或中断的第100天终局";
                cancel(server,s,"管理员终局重试");
            }
            case "setday" -> {
                if(s.clock.status()==HundredClock.Status.OFF||s.clock.status()==HundredClock.Status.COMPLETE)return "请在运行或暂停的挑战中调试日期";
                cancel(server,s,"管理员setday，不补发历史兽潮");s.clock.setDay(day);
                s.lastRewardDay=Math.max(s.lastRewardDay,day/10*10);
                s.nextRaid=(s.clock.ticks()/HundredConfig.intervalFor(day)+1)*HundredConfig.intervalFor(day);
            }
            default -> {return "未知操作";}
        }
        s.setDirty();return null;
    }
    @SubscribeEvent public static void started(ServerStartedEvent event) {
        MinecraftServer server=event.getServer();HundredState s=HundredState.get(server);runtime(server);
        HundredSafety.refreshTypeOverrides();
        HundredFinalBoss.refreshGate();
        if(applyDefaults(s))announce(server,"已默认开启：从第1天计时；当前使用尚未完成长期实战验收的候选池。");
        if(s.phase!=HundredState.Phase.IDLE) {
            boolean terminal=s.finalRaid;cancel(server,s,"服务器重启：围攻中断，不重复补刷");
            if(terminal)s.clock.failFinal();
        }
        if(s.clock.status()==HundredClock.Status.RUNNING && HundredSafety.gate()!=null)s.clock.pause();
        cleanup(server,s);s.setDirty();
    }
    /** Runs once for newly created challenge data, never overrides a saved administrative choice. */
    public static boolean applyDefaults(HundredState s) {
        if(s.defaultsApplied)return false;
        s.defaultsApplied=true;s.setDirty();
        if(!HundredConfig.ENABLED_BY_DEFAULT.get()||HundredSafety.gate()!=null
                ||s.clock.status()!=HundredClock.Status.OFF)return false;
        s.clock.start();s.nextRaid=HundredConfig.intervalFor(1);s.lastResult="默认开启";
        return true;
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        Runtime r=RUNTIMES.remove(event.getServer());if(r!=null)r.bar.removeAllPlayers();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();Runtime r=runtime(server);HundredState s=HundredState.get(server);
        confirmDeaths(s,r);
        HundredFinalBoss.maintain(server,!server.isPaused()&&server.tickRateManager().runsNormally());
        if(server.isPaused()||!server.tickRateManager().runsNormally())return;
        boolean online=server.getPlayerList().getPlayers().stream().anyMatch(HundredController::eligible);
        if(s.clock.status()==HundredClock.Status.RUNNING && HundredSafety.gate()!=null) {
            cancel(server,s,"安全门禁关闭，挑战暂停");s.clock.pause();s.setDirty();
        }
        boolean advancing=s.clock.tick(online);
        if(advancing){
            s.setDirty();
            if(RewardRules.due(HundredRules.day(s.clock.ticks()),s.lastRewardDay))
                HundredRewards.grant(server,s,server.getPlayerList().getPlayers().stream()
                    .filter(HundredController::eligible).filter(ServerPlayer::isAlive).toList(),HundredRules.day(s.clock.ticks()));
        }
        if(advancing&&s.phase==HundredState.Phase.WARNING&&s.warningTicks>0)s.warningTicks--;
        // Active siege timers continue when everyone logs out, so logout cannot preserve a siege forever.
        if(s.phase!=HundredState.Phase.IDLE) {
            if(s.phase==HundredState.Phase.ACTIVE)s.elapsed++;
            if(present(server,s).isEmpty())s.absentTicks++;else s.absentTicks=0;
            if(s.absentTicks>=HundredConfig.LEAVE_GRACE_SECONDS.get()*20)fail(server,s,"目标组全部离场");
            else if(s.elapsed>=HundredConfig.TIMEOUT_SECONDS.get()*20)fail(server,s,"围攻超时");
        }
        if(++r.ticks%20!=0)return;
        cleanup(server,s);
        if(s.clock.status()==HundredClock.Status.RUNNING && online) {
            if(s.phase==HundredState.Phase.IDLE) {
                long untilFinal=HundredRules.FINAL_TICK-s.clock.ticks();
                if(!s.clock.finalStarted()&&untilFinal<=HundredConfig.WARNING_SECONDS.get()*20L)
                    warn(server,s,true,HundredRules.FINAL_TICK);
                else if(s.nextRaid<HundredRules.FINAL_TICK&&s.clock.ticks()>=s.nextRaid-HundredConfig.WARNING_SECONDS.get()*20L)
                    warn(server,s,false,s.nextRaid);
            }
            if(s.phase==HundredState.Phase.WARNING&&s.warningTicks<=0) {
                if(present(server,s).isEmpty())fail(server,s,"预告目标组已离场");
                else {s.phase=HundredState.Phase.ACTIVE;announce(server,(s.finalRaid?"最终":"普通")+"兽潮开始，两波共"+s.totalPlanned+"只"+(s.finalBossExpected?"；清完后迎战六转玄息子":""));s.setDirty();}
            }
        }
        if(s.phase==HundredState.Phase.ACTIVE)advanceWave(server,s);
        updateBar(server,s,r);
    }
    private static void warn(MinecraftServer server,HundredState s,boolean terminal,long due) {
        var members=server.getPlayerList().getPlayers().stream().filter(p->eligible(p)&&p.isAlive()).map(p->
            new HundredGroups.Member(p.getUUID(),p.serverLevel().dimension().location().toString(),p.getX(),p.getY(),p.getZ(),s.lastAttack.getOrDefault(p.getUUID(),0L))).toList();
        var group=HundredGroups.oldest(HundredGroups.group(members,96));if(group.isEmpty())return;
        s.raid=UUID.randomUUID();s.participants.clear();s.origins.clear();s.attackSequence++;
        for(var p:group){s.participants.add(p.id());s.lastAttack.put(p.id(),s.attackSequence);
            s.origins.put(p.id(),new HundredState.Origin(p.x(),p.y(),p.z()));}
        var anchor=group.get(0);s.dimension=anchor.dimension();s.anchorX=anchor.x();s.anchorY=anchor.y();s.anchorZ=anchor.z();
        s.finalBossExpected=terminal;s.finalBossSpawned=false;s.finalBossDefeated=false;s.finalBossId=null;
        s.phase=HundredState.Phase.WARNING;s.finalRaid=terminal;s.due=due;s.elapsed=0;s.absentTicks=0;s.wave=0;s.spawned=0;s.killed=0;s.bossKilled=0;
        // Spawn diagnostics are per raid: a stale counter from the previous raid must never explain this one.
        SpawnDiagnostics.reset();
        // A late/previously untargetable raid still gets the complete advertised warning.
        s.warningTicks=HundredConfig.WARNING_SECONDS.get()*20;
        s.perWave=HundredRules.waveSize(group.size(),HundredConfig.BASE_COUNT.get(),HundredConfig.EXTRA_COUNT.get(),HundredConfig.WAVE_CAP.get());
        s.totalPlanned=2*s.perWave;
        if(terminal){s.clock.beginFinal();s.totalPlanned+=HundredConfig.FINAL_BOSSES.get();}
        else s.nextRaid=due+HundredConfig.intervalFor(HundredRules.day(s.clock.ticks()));
        // The NPC boss is never part of the beast budget: one separate ledger slot instead.
        s.bossPlanned=terminal?1:0;
        s.realmPlan=HundredConfig.raidPlan(HundredRules.day(s.clock.ticks()),s.perWave,s.totalPlanned-2*s.perWave);
        s.lastResult="预告中";s.setDirty();
        announce(server,(terminal?"最终":"普通")+"兽潮将在"+((s.warningTicks+19)/20)+"个有效游戏秒后开始；目标组"+group.size()+"人；两波编队="+formationText(s.realmPlan));
    }
    private static String formationText(int[] plan) {
        int[] counts=new int[5];for(int realm:plan)if(realm>=0&&realm<5)counts[realm]++;
        List<String> parts=new ArrayList<>();
        for(int realm=0;realm<5;realm++)if(counts[realm]>0)parts.add(HundredRealms.name(realm)+"×"+counts[realm]);
        return String.join("、",parts);
    }
    private static void advanceWave(MinecraftServer server,HundredState s) {
        int beastCount=s.totalPlanned;
        if(s.wave==2){advanceFinalBoss(server,s);return;}
        int limit=s.perWave+(s.finalRaid&&s.wave==1?beastCount-2*s.perWave:0);
        if(s.spawned>=limit) {
            if(s.liveInRaid()>0)return;
            if(s.wave==0){s.wave=1;s.spawned=0;s.setDirty();announce(server,"第一波已击退，第二波开始");return;}
            if(s.finalBossExpected){s.wave=2;s.spawned=0;s.setDirty();announce(server,"终局兽群已击退；六转玄息子即将登场");return;}
            if(s.killed!=s.totalPlanned||s.bossKilled!=s.bossPlanned){fail(server,s,"实体记录不完整，不能判定胜利");return;}
            s.phase=HundredState.Phase.IDLE;s.lastResult=(s.finalRaid?"百天挑战完成":"普通兽潮击退")+diag();
            if(s.finalRaid)s.clock.complete();s.setDirty();announce(server,s.lastResult+"；世界继续保留");return;
        }
        List<ServerPlayer> targets=present(server,s);if(targets.isEmpty())return;
        ServerLevel level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(s.dimension)));
        if(level==null){fail(server,s,"目标维度不可用");return;}
        for(int n=0;n<HundredConfig.BATCH_SIZE.get()&&s.spawned<limit;n++) {
            int index=s.wave*s.perWave+s.spawned;
            if(s.realmPlan.length!=beastCount||index<0||index>=s.realmPlan.length) {
                fail(server,s,"兽潮编队数据不完整");return;
            }
            int realm=s.realmPlan[index];
            int role=s.spawned>=s.perWave||realm==4?2:realm>0?1:0;
            ServerPlayer target=targets.get(level.random.nextInt(targets.size()));
            if(!HundredSpawner.spawn(level,target,s,role,realm))break;
            s.spawned++;s.setDirty();
        }
    }
    private static void advanceFinalBoss(MinecraftServer server,HundredState s) {
        if(s.finalBossDefeated){
            if(s.liveInRaid()!=0||s.killed!=s.totalPlanned||s.bossKilled!=s.bossPlanned){fail(server,s,"终局击杀记录不完整");return;}
            s.phase=HundredState.Phase.IDLE;s.clock.complete();s.lastResult="六转玄息子已击败，百天挑战完成"+diag();
            HundredFinalBoss.maintain(server,false);s.setDirty();announce(server,s.lastResult+"；世界继续保留");return;
        }
        if(s.finalBossSpawned)return;
        var targets=present(server,s);if(targets.isEmpty())return;
        ServerLevel level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(s.dimension)));
        if(level==null){fail(server,s,"目标维度不可用");return;}
        if(HundredSpawner.spawnFinalBoss(level,targets.get(0),s))announce(server,"六转玄息子已登场！击败他才能完成挑战");
    }
    private static void fail(MinecraftServer server,HundredState s,String reason) {
        String text=reason+diag();
        boolean terminal=s.finalRaid;cancel(server,s,text);if(terminal)s.clock.failFinal();s.setDirty();
        announce(server,text+(terminal?"；停留第100天，管理员可retry":"；本次围攻结束"));
    }
    /** Why this raid spawned fewer beasts than planned, appended to the raid result; empty when clean. */
    private static String diag() {
        String line=SpawnDiagnostics.line();
        return line.isEmpty()?"":"；"+line;
    }
    private static void cancel(MinecraftServer server,HundredState s,String reason) {
        s.phase=HundredState.Phase.IDLE;s.lastResult=reason;s.participants.clear();s.origins.clear();
        cleanup(server,s);HundredFinalBoss.maintain(server,false);runtime(server).bar.removeAllPlayers();s.setDirty();
    }
    private static void cleanup(MinecraftServer server,HundredState s) {
        long now=server.overworld().getGameTime();
        for(var entry:new ArrayList<>(s.entities.entrySet())) {
            var dim=ResourceLocation.tryParse(entry.getValue().dimension());if(dim==null)continue;
            ServerLevel level=server.getLevel(ResourceKey.create(Registries.DIMENSION,dim));
            Entity e=level==null?null:level.getEntity(entry.getKey());
            if(e==null)for(ServerLevel other:server.getAllLevels()) {
                e=other.getEntity(entry.getKey());if(e!=null)break;
            }
            // A timer issued to this reservation at spawn is independent of its chunk.
            // No entity absence alone is evidence of expiry, and no chunk is force-loaded.
            if((e==null || exactTimedMinion(e,entry.getValue()))
                    && s.retireTimedReservation(entry.getKey(),entry.getValue(),now)) {
                if(e instanceof Mob mob){mob.discard();RealmProfile.forget(mob);}
                continue;
            }
            if(e instanceof LivingEntity living && (!s.current(e.getUUID())||!HundredSafety.marked(living))) {
                // UUID + independent mode marker must both match. Never remove natural entities or items.
                if(HundredSafety.marked(living)){living.discard();RealmProfile.forget(living);}
                s.entities.remove(entry.getKey());s.setDirty();
            }
        }
    }
    private static boolean exactTimedMinion(Entity entity,HundredState.Tracked row) {
        if(!(entity instanceof Mob mob))return false;
        var tags=mob.getPersistentData();
        return tags.hasUUID(HundredSafety.RAID) && row.raid().equals(tags.getUUID(HundredSafety.RAID))
                && !tags.getBoolean(HundredFinalBoss.BOSS)
                && tags.contains(HundredSafety.MINION,Tag.TAG_BYTE) && tags.getByte(HundredSafety.MINION)==1;
    }
    private static void updateBar(MinecraftServer server,HundredState s,Runtime r) {
        if(s.phase==HundredState.Phase.IDLE){r.bar.removeAllPlayers();return;}
        Set<ServerPlayer> viewers=new HashSet<>(present(server,s));
        for(ServerPlayer p:new ArrayList<>(r.bar.getPlayers()))if(!viewers.contains(p))r.bar.removePlayer(p);
        viewers.forEach(r.bar::addPlayer);
        if(s.wave==2){
            r.bar.setName(Component.literal("第100天 终局 · 六转玄息子 "+(s.finalBossSpawned?"战斗中":"待登场")+" 击败"+s.bossKilled+"/"+s.bossPlanned));
            r.bar.setProgress(s.bossPlanned==0?0:Math.min(1,(float)s.bossKilled/s.bossPlanned));return;
        }
        String progress=s.phase==HundredState.Phase.WARNING?"预告 "+((s.warningTicks+19)/20)+"秒":"围攻中";
        r.bar.setName(Component.literal("第"+HundredRules.day(s.clock.ticks())+"天 "+(s.finalRaid?"最终兽潮":"兽潮")+" "+progress+" 第"+(s.wave+1)+"/2波 击败"+s.killed+"/"+s.totalPlanned));
        r.bar.setProgress(s.totalPlanned==0?0:Math.min(1,(float)s.killed/s.totalPlanned));
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide()||!(event.getEntity() instanceof Mob mob)||!HundredSafety.marked(mob))return;
        MinecraftServer server=mob.getServer();if(server==null)return;
        HundredState s=HundredState.get(server);
        if(!s.current(mob.getUUID())||!mob.getPersistentData().getUUID(HundredSafety.RAID).equals(s.raid)) {
            mob.discard();event.setCanceled(true);s.entities.remove(mob.getUUID());s.setDirty();return;
        }
        var row=s.entities.get(mob.getUUID());
        if(exactTimedMinion(mob,row) && s.retireTimedReservation(mob.getUUID(),row,server.overworld().getGameTime())){
            mob.discard();event.setCanceled(true);return;
        }
        s.entities.put(mob.getUUID(),new HundredState.Tracked(s.raid,event.getLevel().dimension().location().toString(),row.minionDeadline()));s.setDirty();
        if(runtime(server).goals.add(mob)) {
            mob.goalSelector.addGoal(HundredFinalBoss.isBoss(mob)?0:HundredInstinctMount.TACTICAL_PRIORITY,new HundredChaseGoal(mob));
            mob.goalSelector.addGoal(1,new HundredRealmGoal(mob));
        }
        // Idempotent: re-asserts the realm/archetype attribute profile after a chunk reload.
        RealmProfile.install(mob);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent event) {
        LivingEntity e=event.getEntity();
        if(!e.level().isClientSide()&&HundredSafety.marked(e)&&e.getServer()!=null) {
            runtime(e.getServer()).deaths.put(e.getUUID(),e);
        }
    }
    private static void confirmDeaths(HundredState s,Runtime r) {
        for(var entry:r.deaths.entrySet()) {
            if(entry.getValue().isDeadOrDying()&&s.current(entry.getKey())) {
                s.entities.remove(entry.getKey());
                // Summons never consume the planned ledger, otherwise a normal raid can
                // report more kills than planned and be judged incomplete. The NPC boss has
                // its own slot so it can never stand in for a beast that failed to spawn.
                if(!HundredSafety.isMinion(entry.getValue())) {
                    if(s.finalBossExpected&&entry.getKey().equals(s.finalBossId))s.bossKilled++;
                    else s.killed++;
                }
                if(s.finalBossExpected&&entry.getKey().equals(s.finalBossId)&&HundredFinalBoss.isBoss(entry.getValue()))s.finalBossDefeated=true;
                s.setDirty();
            }
        }
        r.deaths.clear();
    }
    /** Archetype POISON lands here: one check per damage event, and only for raid beasts. */
    @SubscribeEvent public static void incoming(LivingIncomingDamageEvent event) {
        if(event.getSource().getEntity() instanceof LivingEntity attacker
                &&event.getEntity() instanceof LivingEntity target)
            RealmProfile.onHit(attacker,target);
    }
    @SubscribeEvent public static void drops(LivingDropsEvent event) {if(HundredSafety.marked(event.getEntity()))event.setCanceled(true);}
    @SubscribeEvent public static void xp(LivingExperienceDropEvent event) {if(HundredSafety.marked(event.getEntity()))event.setCanceled(true);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void interact(PlayerInteractEvent.EntityInteract event) {
        if(event.getTarget() instanceof LivingEntity e&&HundredSafety.marked(e))event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void interactSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if(event.getTarget() instanceof LivingEntity e&&HundredSafety.marked(e))event.setCanceled(true);
    }
}
