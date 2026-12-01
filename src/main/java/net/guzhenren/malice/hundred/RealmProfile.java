package net.guzhenren.malice.hundred;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;

/**
 * Realm (1..5) and archetype differentiation for raid beasts.
 *
 * <p>Levels from L2Hostility already scale health and damage; this class deliberately does NOT
 * touch either scale, so the two systems cannot multiply each other. It only shapes movement,
 * knockback resistance, armour, follow range and a small set of per-realm behaviours.
 */
public final class RealmProfile {
    private static final ResourceLocation SPEED_ID = id("realm_speed");
    private static final ResourceLocation KB_ID = id("realm_knockback");
    private static final ResourceLocation ARMOR_ID = id("realm_armor");
    private static final ResourceLocation ATTACK_ID = id("type_attack");
    private static final ResourceLocation AURA_SPEED_ID = id("aura_speed");
    private static final ResourceLocation ENRAGE_ID = id("realm_enrage");

    /** Allies buffed by a rank-1 aura, with the game time their modifier expires. Weak keys. */
    private static final Map<LivingEntity, Long> AURA_UNTIL = new WeakHashMap<>();

    private RealmProfile() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("guzhenren_malice", path);
    }

    /** Applies the permanent archetype/realm attribute profile. Safe to call repeatedly. */
    public static void install(Mob mob) {
        if (mob.level().isClientSide()) return;
        int realm = HundredSafety.realmOf(mob);
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
        BeastTypes.Type type = BeastTypes.type(path);

        double speed = type.speedMul() * (realm >= 0 ? HundredConfig.realmSpeed(realm) : 1.0);
        double kb = Math.min(0.95, type.knockbackResist() + (realm >= 0 ? HundredConfig.realmKnockback(realm) : 0));
        double armor = type.armorBonus() + (realm >= 0 ? HundredConfig.realmArmor(realm) : 0);

        multiply(mob, Attributes.MOVEMENT_SPEED, SPEED_ID, speed);
        add(mob, Attributes.KNOCKBACK_RESISTANCE, KB_ID, kb);
        add(mob, Attributes.ARMOR, ARMOR_ID, armor);
        multiply(mob, Attributes.ATTACK_DAMAGE, ATTACK_ID, type.attackMul());
        if (realm >= 0) {
            AttributeInstance range = mob.getAttribute(Attributes.FOLLOW_RANGE);
            double wanted = HundredConfig.realmFollowRange(realm);
            if (range != null && range.getBaseValue() < wanted) range.setBaseValue(wanted);
        }
    }

    private static void multiply(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                 ResourceLocation key, double factor) {
        double bonus = factor - 1.0;
        if (Math.abs(bonus) < 1e-6) {
            AttributeInstance inst = mob.getAttribute(attribute);
            if (inst != null) inst.removeModifier(key);
            return;
        }
        AttributeInstance inst = mob.getAttribute(attribute);
        if (inst == null) return;
        inst.addOrReplacePermanentModifier(
                new AttributeModifier(key, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static void add(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                            ResourceLocation key, double amount) {
        AttributeInstance inst = mob.getAttribute(attribute);
        if (inst == null) return;
        if (amount == 0) {
            inst.removeModifier(key);
            return;
        }
        inst.addOrReplacePermanentModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    /** Poison application for archetype POISON on a successful hit. Called once per damage event. */
    public static void onHit(LivingEntity attacker, LivingEntity target) {
        if (attacker.level().isClientSide() || !HundredSafety.marked(attacker)) return;
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getPath();
        if (BeastTypes.type(path) != BeastTypes.Type.POISON) return;
        int seconds = HundredConfig.POISON_SECONDS.get();
        if (seconds <= 0) return;
        target.addEffect(new MobEffectInstance(MobEffects.POISON, seconds * 20, HundredConfig.POISON_AMPLIFIER.get()),
                attacker);
    }

    /**
     * Per-rock mechanics, driven from the mob's own AI tick (never a global entity scan).
     *
     * @param age ticks since the goal started tracking this mob
     */
    public static void tick(Mob mob, int age) {
        if (mob.level().isClientSide()) return;
        if (HundredSafety.isMinion(mob)) {
            expireMinion(mob);
            return;
        }
        int realm = HundredSafety.realmOf(mob);
        if (realm < 0) return;
        switch (realm) {
            case 1 -> {
                if (age % 20 == 0) auraSpeed(mob);
            }
            case 3 -> {
                if (age % Math.max(20, HundredConfig.QUAKE_INTERVAL.get()) == 0) quake(mob);
            }
            case 4 -> {
                if (age % Math.max(20, HundredConfig.AURA4_INTERVAL.get()) == 0) weakenAura(mob);
                if (age % Math.max(40, HundredConfig.SUMMON_INTERVAL.get()) == 0) summon(mob);
                enrage(mob);
            }
            default -> {
            }
        }
    }

    private static void auraSpeed(Mob source) {
        double radius = HundredConfig.AURA1_RADIUS.get();
        double bonus = HundredConfig.AURA1_SPEED_BONUS.get();
        if (radius <= 0 || bonus <= 0) return;
        long now = source.level().getGameTime();
        AABB box = source.getBoundingBox().inflate(radius);
        for (Mob ally : source.level().getEntitiesOfClass(Mob.class, box,
                m -> m != source && HundredSafety.marked(m) && HundredSafety.realmOf(m) == 0)) {
            AttributeInstance inst = ally.getAttribute(Attributes.MOVEMENT_SPEED);
            if (inst == null) continue;
            // Transient: an aura must never be written into the entity save file.
            inst.addOrUpdateTransientModifier(
                    new AttributeModifier(AURA_SPEED_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            AURA_UNTIL.put(ally, now + 45);
        }
        Iterator<Map.Entry<LivingEntity, Long>> it = AURA_UNTIL.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Long> entry = it.next();
            if (now <= entry.getValue()) continue;
            AttributeInstance inst = entry.getKey().getAttribute(Attributes.MOVEMENT_SPEED);
            if (inst != null) inst.removeModifier(AURA_SPEED_ID);
            it.remove();
        }
    }

    private static void quake(Mob source) {
        double radius = HundredConfig.QUAKE_RADIUS.get();
        if (radius <= 0) return;
        AABB box = source.getBoundingBox().inflate(radius);
        for (var player : source.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box,
                p -> p.isAlive() && !p.isSpectator())) {
            double dx = player.getX() - source.getX(), dz = player.getZ() - source.getZ();
            double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
            player.push(dx / len * 0.6, 0.35, dz / len * 0.6);
            player.hurtMarked = true;
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1), source);
        }
    }

    private static void weakenAura(Mob source) {
        double radius = HundredConfig.AURA4_RADIUS.get();
        if (radius <= 0) return;
        AABB box = source.getBoundingBox().inflate(radius);
        for (var player : source.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box,
                p -> p.isAlive() && !p.isSpectator())) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), source);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0), source);
        }
    }

    /** One-time speed boost once a rank-4 beast drops below the configured health fraction. */
    private static void enrage(Mob mob) {
        double threshold = HundredConfig.ENRAGE_THRESHOLD.get();
        if (threshold <= 0 || threshold >= 1) return;
        if (mob.getHealth() > mob.getMaxHealth() * threshold) return;
        AttributeInstance inst = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst == null || inst.hasModifier(ENRAGE_ID)) return;
        inst.addOrReplacePermanentModifier(
                new AttributeModifier(ENRAGE_ID, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static void summon(Mob source) {
        int count = HundredConfig.SUMMON_COUNT.get();
        if (count <= 0) return;
        if (!(source.level() instanceof ServerLevel level)) return;
        var server = level.getServer();
        if (server == null) return;
        HundredState state = HundredState.get(server);
        if (state.phase != HundredState.Phase.ACTIVE || !state.current(source.getUUID())) return;
        // While tactical movement owns this raid beast, reuse its validated target.
        // Summons do not trigger another roster or proximity search outside the stagger.
        ServerPlayer target;
        if (HundredConfig.INSTINCT_RAID.get() && source instanceof PathfinderMob && !HundredFinalBoss.isBoss(source)) {
            target = source.getTarget() instanceof ServerPlayer player && HundredController.instinctRaidTarget(source, player)
                    ? player : null;
        } else target = HundredController.targetFor(source);
        if (target == null) return;
        for (int i = 0; i < count; i++) HundredSpawner.spawnMinion(level, target, state);
    }

    private static void expireMinion(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive() || mob.isRemoved()) return;
        var tags = mob.getPersistentData();
        if (!tags.contains(HundredSafety.MINION_UNTIL, Tag.TAG_LONG)) return;
        long now = level.getGameTime(), until = tags.getLong(HundredSafety.MINION_UNTIL);
        if (until <= 0 || now < until) return;
        var id = mob.getUUID();
        var state = HundredState.get(level.getServer());
        if (state.releaseExpiredMinion(id, level.dimension().location().toString(), tags, now, level.getEntity(id) == mob)) {
            // discard is non-death: do not forward it to damage, kill, reward or death hooks.
            mob.discard();
            forget(mob);
        }
    }

    /** Called when a raid beast leaves the world so the aura bookkeeping does not retain it. */
    public static void forget(LivingEntity entity) {
        AURA_UNTIL.remove(entity);
    }
}
