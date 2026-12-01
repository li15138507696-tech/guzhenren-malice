package net.guzhenren.malice;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 蛊真人 × 莱特兰恶意 的适配附属。
 *
 * <p>三档妖兽接入、四档世界难度，以及首次建立挑战数据时默认开启的百天兽潮。
 * 强度复用L2，不修改本体基础属性；9.8专用Mixin只隔离带模式标记实体的死亡掉落尾部。
 */
@Mod(GuzhenrenMalice.MODID)
public class GuzhenrenMalice {

    public static final String MODID = "guzhenren_malice";
    public static final Logger LOGGER = LoggerFactory.getLogger("guzhenren_malice");

    public GuzhenrenMalice(IEventBus modBus, ModContainer container) {
        modBus.addListener(net.guzhenren.malice.hundred.HundredBossInventory::register);
        modBus.addListener(DisabledAccessories::creative);
        NeoForge.EVENT_BUS.register(DisabledAccessories.class);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON,
                net.guzhenren.malice.hundred.HundredConfig.SPEC);
        NeoForge.EVENT_BUS.register(net.guzhenren.malice.hundred.HundredController.class);
        NeoForge.EVENT_BUS.register(net.guzhenren.malice.hundred.HundredInstinctMount.class);
        NeoForge.EVENT_BUS.register(net.guzhenren.malice.hundred.HundredFinalBoss.class);
        NeoForge.EVENT_BUS.register(MaliceEvents.class);
        NeoForge.EVENT_BUS.register(MaliceCommands.class);
        NeoForge.EVENT_BUS.register(MaliceDiagnostics.class);
        NeoForge.EVENT_BUS.register(MaliceWelcome.class);
        LOGGER.info("[蛊界100天] 适配已加载：三档怪物 + 四档难度 + 百天兽潮（新挑战默认开启）");
    }
}
