package net.guzhenren.malice;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.xkmc.l2hostility.content.capability.player.PlayerDifficulty;
import dev.xkmc.l2hostility.init.data.LHConfig;
import dev.xkmc.l2hostility.init.registrate.LHMiscs;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Uses the actual 3.0.18 editor and its sync/persistence path, never a duplicate level counter. */
public final class PlayerLevelCommands {
    private PlayerLevelCommands(){}
    public static PlayerDifficulty data(ServerPlayer player){return LHMiscs.PLAYER.type().getOrCreate(player);}
    public static int maximum(){return Math.max(0,LHConfig.SERVER.maxPlayerLevel.get());}
    public static LiteralArgumentBuilder<CommandSourceStack> node(){
        return Commands.literal("level")
            .executes(c->show(c.getSource(),c.getSource().getPlayerOrException()))
            .then(Commands.literal("get").requires(ManagementPermission::canEdit)
                .then(Commands.argument("player",EntityArgument.player()).executes(c->show(c.getSource(),EntityArgument.getPlayer(c,"player")))))
            .then(Commands.argument("value",IntegerArgumentType.integer(0,100000)).requires(ManagementPermission::canEdit)
                .executes(c->set(c.getSource(),c.getSource().getPlayerOrException(),IntegerArgumentType.getInteger(c,"value")))
                .then(Commands.argument("player",EntityArgument.player()).executes(c->set(c.getSource(),EntityArgument.getPlayer(c,"player"),IntegerArgumentType.getInteger(c,"value")))));
    }
    private static int show(CommandSourceStack src,ServerPlayer player){
        var editor=data(player).getLevelEditor(player);
        src.sendSuccess(()->Component.literal(player.getGameProfile().getName()+"：恶意基础等级="+editor.getBase()+"，当前总等级="+editor.getTotal()+"；基础等级上限="+maximum()),false);
        if(!ManagementPermission.canEdit(src))src.sendSuccess(()->Component.literal("多人服务器仅管理员可修改；可查询自己的等级。"),false);
        return 1;
    }
    private static int set(CommandSourceStack src,ServerPlayer player,int value) throws CommandSyntaxException {
        if(!ManagementPermission.canEdit(src)){src.sendFailure(Component.literal("仅服务器管理员或单人房主可调整恶意等级。"));return 0;}
        if(value<0||value>maximum()){src.sendFailure(Component.literal("等级超出恶意配置上限：0–"+maximum()));return 0;}
        var cap=data(player);var editor=cap.getLevelEditor(player);
        // Native setBase resets experience even when the numeric level is unchanged.
        if(editor.getBase()==value)return show(src,player);
        editor.setBase(value);cap.sync(player);
        src.sendSuccess(()->Component.literal("已将 "+player.getGameProfile().getName()+" 的恶意基础等级设为 "+value+"（按原生规则清零该级经验）；百天兽潮仍按阶段成长。"),true);
        return 1;
    }
}
