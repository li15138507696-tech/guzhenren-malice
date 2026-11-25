package net.guzhenren.malice.hundred;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.guzhenren.malice.GuzhenrenMalice;
import net.guzhenren.network.GuzhenrenModVariables;
import net.guzhenren.network.GuzhenrenModVariables.PlayerVariables;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** Permanent native growth at challenge days 10,20,...,100, independent of raid completion. */
public final class HundredRewards {
    private HundredRewards() {}
    // Native 9.8 includes both spellings. daohen_zong is a recomputed total, not a path.
    private static final List<Field> DAO=Arrays.stream(PlayerVariables.class.getFields())
            .filter(f->f.getType()==double.class&&(f.getName().startsWith("daohen_")||f.getName().startsWith("dahen_")))
            .filter(f->!f.getName().equals("daohen_zong")).sorted(Comparator.comparing(Field::getName)).toList();
    private static final String FRACTION="guzhenren_malice_reward_fraction_";

    public static boolean grant(MinecraftServer server,HundredState state,List<ServerPlayer> participants,int day) {
        if(!RewardRules.due(day,state.lastRewardDay))return false;
        // Consume the milestone even if disabled or nobody can receive it; no late login/backfill.
        state.lastRewardDay=day;state.setDirty();
        if(!HundredConfig.rewardsEnabled()||participants==null||participants.isEmpty())return false;
        var roster=new LinkedHashMap<UUID,ServerPlayer>();
        for(ServerPlayer player:participants)roster.putIfAbsent(player.getUUID(),player);
        int paid=0;
        for(ServerPlayer player:roster.values()) {
            PlayerVariables vars=player.getData(GuzhenrenModVariables.PLAYER_VARIABLES);
            List<Runnable> writes=new ArrayList<>();
            try {
                // Validate the whole player's payout before applying any part of it.
                for(String name:List.of("gjl","smz")) {
                    var board=server.getScoreboard();var obj=board.getObjective(name);
                    var score=obj==null?null:board.getPlayerScoreInfo(player,obj);
                    double fraction=player.getPersistentData().getCompound("PlayerPersisted").getDouble(FRACTION+name);
                    if(!Double.isFinite(fraction)||fraction<0||fraction>=1)throw new IllegalArgumentException("invalid score fraction");
                    double next=RewardRules.grow((score==null?0:score.value())+fraction);
                    if(next>Integer.MAX_VALUE)throw new IllegalArgumentException("score overflow");
                    int whole=(int)Math.floor(next);double remainder=next-whole;
                    writes.add(()->{
                        var target=board.getObjective(name);
                        if(target==null)target=board.addObjective(name,ObjectiveCriteria.DUMMY,Component.literal(name),
                                ObjectiveCriteria.RenderType.INTEGER,false,null);
                        board.getOrCreatePlayerScore(player,target).set(whole);
                        // NeoForge copies PlayerPersisted when the player respawns.
                        var persisted=player.getPersistentData().getCompound("PlayerPersisted");
                        persisted.putDouble(FRACTION+name,remainder);
                        player.getPersistentData().put("PlayerPersisted",persisted);
                    });
                }
                double energy=RewardRules.grow(vars.zuida_jingli),soul=RewardRules.grow(vars.zuida_hunpo);
                writes.add(()->{vars.zuida_jingli=energy;vars.zuida_hunpo=soul;});
                double[] dao=new double[DAO.size()];
                for(int i=0;i<dao.length;i++)dao[i]=DAO.get(i).getDouble(vars);
                int best=RewardRules.highest(dao);
                if(best>=0) {
                    Field field=DAO.get(best);double next=RewardRules.grow(dao[best]);
                    writes.add(()->set(field,vars,next));
                }
            } catch(IllegalArgumentException|IllegalAccessException ex) {
                GuzhenrenMalice.LOGGER.warn("[百天兽潮] 第{}天玩家{}奖励跳过：{}",day,player.getUUID(),ex.getMessage());
                continue;
            }
            for(Runnable write:writes)write.run();
            vars.markSyncDirty();paid++;
            player.sendSystemMessage(Component.literal("百天成长奖励（第"+day+"天）：基础攻击、基础生命、精力/魂魄上限 +10%，最高流派道痕 +10%"));
        }
        GuzhenrenMalice.LOGGER.info("[百天兽潮] 第{}天百分比成长：领取人数={}",day,paid);
        return paid>0;
    }
    private static void set(Field field,PlayerVariables vars,double value) {
        try {field.setDouble(vars,value);}catch(IllegalAccessException ex){throw new IllegalStateException(ex);}
    }
}
