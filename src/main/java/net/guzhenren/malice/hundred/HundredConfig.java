package net.guzhenren.malice.hundred;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class HundredConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue[] MULTIPLIERS=new ModConfigSpec.DoubleValue[6];
    public static final ModConfigSpec.IntValue[] REALM_BASE_LEVELS=new ModConfigSpec.IntValue[5], REALM_TRAIT_CAPS=new ModConfigSpec.IntValue[5];
    public static final ModConfigSpec.IntValue[] KING_INITIAL_COUNTS=new ModConfigSpec.IntValue[4], KING_PEAK_COUNTS=new ModConfigSpec.IntValue[4];
    public static final ModConfigSpec.DoubleValue[] REALM_SPEED=new ModConfigSpec.DoubleValue[5], REALM_KNOCKBACK=new ModConfigSpec.DoubleValue[5];
    public static final ModConfigSpec.IntValue[] REALM_ARMOR=new ModConfigSpec.IntValue[5], REALM_FOLLOW_RANGE=new ModConfigSpec.IntValue[5];
    public static final ModConfigSpec.IntValue LEVEL_CAP, INTERVAL_DAYS, WARNING_SECONDS, TIMEOUT_SECONDS,
            BASE_COUNT, EXTRA_COUNT, WAVE_CAP, GLOBAL_CAP, BATCH_SIZE, LEAVE_GRACE_SECONDS, FINAL_BOSSES,
            NORMAL_BASE_LEVEL, ELITE_BASE_LEVEL, BOSS_BASE_LEVEL, NORMAL_TRAIT_CAP, ELITE_TRAIT_CAP, BOSS_TRAIT_CAP,
            POISON_SECONDS, POISON_AMPLIFIER, QUAKE_INTERVAL, SUMMON_INTERVAL, SUMMON_COUNT, AURA4_INTERVAL,
            MINION_LIFETIME_SECONDS;
    public static final ModConfigSpec.DoubleValue AURA1_RADIUS, AURA1_SPEED_BONUS, QUAKE_RADIUS, AURA4_RADIUS, ENRAGE_THRESHOLD;
    public static final ModConfigSpec.BooleanValue ENABLED_BY_DEFAULT, UNVALIDATED_TEST_POOL, GLOBAL_MIXIN_GATE;
    public static final ModConfigSpec.BooleanValue PHASE_WEIGHTS_ENABLED;
    public static final ModConfigSpec.BooleanValue REWARDS_ENABLED;
    public static final ModConfigSpec.BooleanValue INSTINCT_RAID, INSTINCT_NATIVE_WILD, INSTINCT_OTHER_WILD;
    public static final ModConfigSpec.IntValue[] PHASE_LAST_DAYS=new ModConfigSpec.IntValue[4], PHASE_INTERVAL_DAYS=new ModConfigSpec.IntValue[5];
    public static final ModConfigSpec.ConfigValue<String>[] PHASE_WEIGHTS=new ModConfigSpec.ConfigValue[5];
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BEAST_TYPE_OVERRIDES;
    static {
        ModConfigSpec.Builder b=new ModConfigSpec.Builder();
        b.comment("Hundred-day mode starts automatically when challenge data is first created.",
                "Initial balance parameters, not rules from the novel.").push("hundred");
        ENABLED_BY_DEFAULT=b.comment("Only applies to worlds without existing challenge data. Saved stop/pause/complete states are preserved.")
                .define("enabledByDefault",true);
        double[] values={.6,.9,1.2,1.6,2,2};
        for(int i=0;i<6;i++)MULTIPLIERS[i]=b.defineInRange("stage"+(i+1)+"Multiplier",values[i],.01,100);
        LEVEL_CAP=b.defineInRange("levelCap",300,1,300);
        b.comment("Base L2 budgets are used BEFORE stage/difficulty level multipliers. Trait caps do not guarantee a count.");
        NORMAL_BASE_LEVEL=b.defineInRange("normalBaseLevel",20,1,300);
        ELITE_BASE_LEVEL=b.defineInRange("eliteBaseLevel",55,1,300);
        BOSS_BASE_LEVEL=b.defineInRange("bossBaseLevel",120,1,300);
        NORMAL_TRAIT_CAP=b.defineInRange("normalTraitCap",1,1,3);
        ELITE_TRAIT_CAP=b.defineInRange("eliteTraitCap",2,1,3);
        BOSS_TRAIT_CAP=b.defineInRange("bossTraitCap",3,1,3);
        int[] realmBases={20,55,80,100,120},realmCaps={1,2,2,3,3};
        for(int i=0;i<5;i++) {
            REALM_BASE_LEVELS[i]=b.comment("Native realms: normal, hundred, thousand, ten-thousand, emperor. Old role keys only apply to legacy unranked entities.")
                    .defineInRange("realm"+(i+1)+"BaseLevel",realmBases[i],1,300);
            REALM_TRAIT_CAPS[i]=b.defineInRange("realm"+(i+1)+"TraitCap",realmCaps[i],1,3);
        }
        b.comment("Realm combat profile. These are MULTIPLIERS/FLAT BONUSES on vanilla attributes only;",
                "health and attack scaling stays with L2Hostility levels and is never touched here.",
                "Realm order: 1 normal, 2 hundred king, 3 thousand king, 4 ten-thousand king, 5 emperor.");
        double[] speeds={1.00,1.06,1.10,1.14,1.20},knockback={0,.25,.50,.70,.90};
        int[] armor={0,4,8,12,16},range={32,40,48,56,64};
        for(int i=0;i<5;i++) {
            REALM_SPEED[i]=b.defineInRange("realm"+(i+1)+"SpeedMul",speeds[i],.5,2);
            REALM_KNOCKBACK[i]=b.defineInRange("realm"+(i+1)+"KnockbackResist",knockback[i],0,1);
            REALM_ARMOR[i]=b.defineInRange("realm"+(i+1)+"Armor",armor[i],0,30);
            REALM_FOLLOW_RANGE[i]=b.defineInRange("realm"+(i+1)+"FollowRange",range[i],8,96);
        }
        b.comment("Per-realm behaviours. Zero disables the mechanic; nothing here runs as a global entity scan.").push("mechanics");
        AURA1_RADIUS=b.defineInRange("realm1AuraRadius",12.0,4,32);
        AURA1_SPEED_BONUS=b.defineInRange("realm1AuraSpeedBonus",.08,0,1);
        POISON_SECONDS=b.defineInRange("realm2PoisonSeconds",4,0,30);
        POISON_AMPLIFIER=b.defineInRange("realm2PoisonAmplifier",1,0,4);
        QUAKE_INTERVAL=b.defineInRange("realm3QuakeInterval",120,20,1200);
        QUAKE_RADIUS=b.defineInRange("realm3QuakeRadius",3.0,1,8);
        AURA4_RADIUS=b.defineInRange("realm4AuraRadius",8.0,2,24);
        AURA4_INTERVAL=b.defineInRange("realm4AuraInterval",100,20,600);
        SUMMON_INTERVAL=b.defineInRange("realm4SummonInterval",400,40,2400);
        SUMMON_COUNT=b.defineInRange("realm4SummonCount",2,0,6);
        MINION_LIFETIME_SECONDS=b.defineInRange("summonLifetimeSeconds",30,5,300);
        ENRAGE_THRESHOLD=b.defineInRange("realm4EnrageThreshold",.5,0,1);
        b.pop();
        b.comment("Combat archetype overrides, one per line: entityId=TypeName.",
                "TypeName is one of STRENGTH SPEED POISON FLIGHT DEFENSE GROUP SPECIAL (or its Chinese label).",
                "No entry means the built-in table in BeastTypes applies.").push("types");
        BEAST_TYPE_OVERRIDES=b.defineListAllowEmpty(List.of("beastTypeOverrides"), List.of(),()->"",o->o instanceof String);
        b.pop();
        b.comment("Server-side beast instincts. Each scope can be disabled independently.").push("instinct");
        INSTINCT_RAID=b.comment("Tactical movement for marked siege beasts; never changes the final boss.").define("raid",true);
        INSTINCT_NATIVE_WILD=b.comment("Only tier-tagged native beasts; excludes NPCs, pets and ordered units.").define("nativeWild",true);
        INSTINCT_OTHER_WILD=b.comment("Eligible vanilla and other mods' wild mobs.").define("otherWild",true);
        b.pop();
        INTERVAL_DAYS=b.defineInRange("intervalDays",5,1,50);
        int[] starts={2,1,1,1},peaks={10,6,3,2};
        String[] ranks={"hundredKing","thousandKing","tenThousandKing","emperor"};
        for(int i=0;i<4;i++) {
            KING_INITIAL_COUNTS[i]=b.comment("Quota across BOTH waves, not per player. Unlock days 11/31/51/76; grows to day99. Lower ranks fill remaining slots.")
                    .defineInRange(ranks[i]+"InitialCount",starts[i],0,48);
            KING_PEAK_COUNTS[i]=b.comment("Day99 quota; values below InitialCount are treated as InitialCount.")
                    .defineInRange(ranks[i]+"PeakCount",peaks[i],0,48);
        }
        WARNING_SECONDS=b.defineInRange("warningSeconds",60,1,600);
        TIMEOUT_SECONDS=b.defineInRange("timeoutSeconds",900,30,7200);
        BASE_COUNT=b.defineInRange("basePerWave",8,1,24);
        EXTRA_COUNT=b.defineInRange("extraPerPlayer",4,0,24);
        WAVE_CAP=b.defineInRange("perWaveCap",24,1,24);
        GLOBAL_CAP=b.defineInRange("globalAliveCap",64,1,64);
        BATCH_SIZE=b.defineInRange("spawnsPerSecond",2,1,8);
        LEAVE_GRACE_SECONDS=b.defineInRange("leaveGraceSeconds",30,1,300);
        FINAL_BOSSES=b.defineInRange("finalBossCount",2,1,8);
        b.comment("Five-phase curve: how a raid quota splits across the five realms, and how often raids happen.",
                "OFF by default: the 1.5.0 unlock/peak curve stays authoritative until this is enabled and playtested.",
                "When ON it replaces both the composition curve and intervalDays. Weights are comma separated",
                "[normal,hundredKing,thousandKing,tenThousandKing,emperor]; a malformed or all-zero row falls back",
                "to the built-in default for that phase.").push("phases");
        PHASE_WEIGHTS_ENABLED=b.define("phaseWeightsEnabled",false);
        int[] phaseLastDays={20,40,60,80}, phaseIntervals={6,5,5,4,3};
        for(int i=0;i<4;i++)PHASE_LAST_DAYS[i]=b.comment("Last day of phase "+(i+1)+" (1..100); later days are phase 5.")
                .defineInRange("phase"+(i+1)+"LastDay",phaseLastDays[i],1,100);
        for(int i=0;i<5;i++) {
            PHASE_INTERVAL_DAYS[i]=b.defineInRange("phase"+(i+1)+"IntervalDays",phaseIntervals[i],1,50);
            int[] d=HundredPhases.DEFAULT_WEIGHTS[i];
            PHASE_WEIGHTS[i]=b.define("phase"+(i+1)+"Weights",d[0]+","+d[1]+","+d[2]+","+d[3]+","+d[4]);
        }
        b.pop();
        b.comment("Every ten challenge days (10,20,...,100), online survival/adventure players receive",
                "10% permanent base-stat growth and 10% to their highest dao-mark path. No lifespan rewards.",
                "Old rewardTier lists are no longer used. Existing rewardsEnabled choices are retained.").push("rewards");
        REWARDS_ENABLED=b.define("rewardsEnabled",true);
        b.pop();
        UNVALIDATED_TEST_POOL=b.comment("FALSE by default: automatic and manual starts are blocked because the candidate pool",
                "has not completed prolonged or human-multiplayer combat certification.",
                "Set TRUE only in a dedicated test world; production servers must keep this FALSE.")
                .define("allowUnvalidatedPoolInTestWorld",false);
        GLOBAL_MIXIN_GATE=b.comment("When no hundred-day raid is active, the global entity/effect mixin hooks return immediately.",
                "Turning this off restores the 1.4.2 behaviour of evaluating every entity tick and every effect tick.")
                .define("globalMixinGate",true);
        b.pop();SPEC=b.build();
    }
    private HundredConfig() {}
    public static double multiplier(int day) {return MULTIPLIERS[HundredRules.stage(day)].get();}
    public static long interval() {return INTERVAL_DAYS.get()*HundredRules.DAY;}
    public static boolean phaseWeightsEnabled() {return PHASE_WEIGHTS_ENABLED.get();}
    public static int[] phaseLastDays() {
        int[] days=new int[4];
        for(int i=0;i<4;i++)days[i]=PHASE_LAST_DAYS[i].get();
        return days;
    }
    public static int[] phaseIntervalDays() {
        int[] days=new int[HundredPhases.COUNT];
        for(int i=0;i<HundredPhases.COUNT;i++)days[i]=PHASE_INTERVAL_DAYS[i].get();
        return days;
    }
    /** Weights for a 1..5 phase; a malformed config row falls back to that phase's default. */
    public static int[] phaseWeights(int phase) {
        int p=Math.max(1,Math.min(HundredPhases.COUNT,phase));
        return HundredPhases.parse(PHASE_WEIGHTS[p-1].get(),HundredPhases.DEFAULT_WEIGHTS[p-1]);
    }
    public static int phase(int day) {return HundredPhases.phase(day,phaseLastDays());}
    /** Raid interval for a day: phase-dependent only when the phase curve is enabled. */
    public static long intervalFor(int day) {
        if(!phaseWeightsEnabled())return interval();
        return HundredPhases.intervalDays(phase(day),phaseIntervalDays())*HundredRules.DAY;
    }
    public static int[] raidPlan(int day,int perWave,int extra) {
        if(phaseWeightsEnabled())return HundredPhases.plan(2*perWave,phaseWeights(phase(day)),extra);
        int[] initial=new int[4],peak=new int[4];
        for(int i=0;i<4;i++){initial[i]=KING_INITIAL_COUNTS[i].get();peak[i]=KING_PEAK_COUNTS[i].get();}
        return HundredRules.raidPlan(day,perWave,extra,initial,peak);
    }
    public static int roleBase(int role) {return (role>=2?BOSS_BASE_LEVEL:role==1?ELITE_BASE_LEVEL:NORMAL_BASE_LEVEL).get();}
    public static int roleTraitCap(int role) {return (role>=2?BOSS_TRAIT_CAP:role==1?ELITE_TRAIT_CAP:NORMAL_TRAIT_CAP).get();}
    private static int realm(int realm) {return Math.max(0,Math.min(4,realm));}
    public static double realmSpeed(int realm) {return REALM_SPEED[realm(realm)].get();}
    public static double realmKnockback(int realm) {return REALM_KNOCKBACK[realm(realm)].get();}
    public static double realmArmor(int realm) {return REALM_ARMOR[realm(realm)].get();}
    public static double realmFollowRange(int realm) {return REALM_FOLLOW_RANGE[realm(realm)].get();}
    public static long minionLifetime() {return MINION_LIFETIME_SECONDS.get()*20L;}
    public static boolean rewardsEnabled() {return REWARDS_ENABLED.get();}
}
