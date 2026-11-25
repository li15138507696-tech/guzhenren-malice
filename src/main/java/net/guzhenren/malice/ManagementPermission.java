package net.guzhenren.malice;
import net.minecraft.commands.CommandSourceStack;
public final class ManagementPermission {
    private ManagementPermission(){}
    public static boolean canEdit(CommandSourceStack src){
        var server=src.getServer();if(server==null)return false;
        var player=src.getPlayer();
        boolean dedicated=server.isDedicatedServer();
        // 1.21.1 IntegratedServer checks the owner by NAME only. Only the actual local connection
        // receives the no-cheats owner exception; an unprivileged LAN client cannot inherit it.
        boolean owner=!dedicated&&player!=null&&player.connection.getConnection().isMemoryConnection()
                &&server.isSingleplayerOwner(player.getGameProfile());
        return ManagementRules.canEdit(dedicated,owner,src.hasPermission(2));
    }
}
