package net.guzhenren.malice.test;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.guzhenren.malice.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class PermissionRuntimeTests {
    private static int passed;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PERMISSION_TEST PASS "+(++passed)+" "+name);}
    private static int run(MinecraftServer s,CommandSourceStack src,String command)throws CommandSyntaxException{return s.getCommands().getDispatcher().execute(command,src);}
    private static boolean denied(MinecraftServer s,CommandSourceStack src,String command){try{return run(s,src,command)==0;}catch(CommandSyntaxException ex){return true;}}
    private static boolean buttons(Component c){return c.getStyle().getClickEvent()!=null||c.getSiblings().stream().anyMatch(PermissionRuntimeTests::buttons);}
    public static void dedicated(MinecraftServer s)throws Exception {
        passed=0;check(s.isDedicatedServer(),"actual dedicated server");
        var p=new FakePlayer(s.overworld(),new GameProfile(UUID.randomUUID(),"PermActor"));
        var q=new FakePlayer(s.overworld(),new GameProfile(UUID.randomUUID(),"PermTarget"));
        var channels=new ArrayList<io.netty.channel.embedded.EmbeddedChannel>();
        var field=net.minecraft.network.Connection.class.getDeclaredField("channel");field.setAccessible(true);
        for(var player:List.of(p,q)){var channel=new io.netty.channel.embedded.EmbeddedChannel();field.set(player.connection.getConnection(),channel);channels.add(channel);}
        var f=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");f.setAccessible(true);
        @SuppressWarnings("unchecked") var players=(List<ServerPlayer>)f.get(s.getPlayerList());players.add(p);players.add(q);
        var old=DifficultyState.get(s).current();var config=dev.xkmc.l2hostility.init.data.LHConfig.SERVER.maxPlayerLevel;int oldCap=config.get();
        try{
            var low=p.createCommandSourceStack().withPermission(0);var op=p.createCommandSourceStack().withPermission(2);
            check(!ManagementPermission.canEdit(low)&&ManagementPermission.canEdit(op),"dedicated normal/OP2 permissions");
            check(run(s,low,"guzhenren_malice level")==1,"normal player queries own level");
            check(denied(s,low,"guzhenren_malice level 20"),"normal player cannot set own level");
            check(denied(s,low,"guzhenren_malice level 20 PermTarget"),"normal player cannot set another player");
            check(denied(s,low,"guzhenren_malice difficulty nightmare"),"normal player cannot change world difficulty");
            check(MaliceWelcome.chooserLines(p,DifficultyState.get(s)).stream().noneMatch(PermissionRuntimeTests::buttons),"ordinary player chooser is read-only");
            check(run(s,op,"guzhenren_malice difficulty hard")==1&&DifficultyState.get(s).current()==Difficulty.HARD,"OP2 world difficulty update");
            check(run(s,op,"guzhenren_malice level 120")==1&&PlayerLevelCommands.data(p).getLevelEditor(p).getBase()==120,"OP2 sets actual native base level");
            var editor=PlayerLevelCommands.data(p).getLevelEditor(p);
            var exp=dev.xkmc.l2hostility.content.logic.DifficultyLevel.class.getDeclaredField("experience");exp.setAccessible(true);exp.setLong(editor.difficulty(),17);
            check(run(s,op,"guzhenren_malice level 120")==1&&editor.difficulty().getExp()==17,"same value does not erase experience");
            check(run(s,op,"guzhenren_malice level 80 PermTarget")==1&&PlayerLevelCommands.data(q).getLevelEditor(q).getBase()==80,"OP2 targets named player");
            check(run(s,s.createCommandSourceStack(),"guzhenren_malice level 60 PermTarget")==1&&PlayerLevelCommands.data(q).getLevelEditor(q).getBase()==60,"console targets named player");
            check(run(s,op,"guzhenren_malice level get PermTarget")==1,"admin queries another player");
            config.set(40);check(denied(s,op,"guzhenren_malice level 41")&&editor.getBase()==120,"respects real L2 configured cap without mutation");
            check(denied(s,op,"guzhenren_malice level -1"),"negative level rejected");
            check(denied(s,op,"guzhenren_malice level 100001"),"parser limit enforced");
            check(run(s,op,"guzhenren_malice level 0")==1&&editor.getBase()==0&&editor.difficulty().getExp()==0,"zero allowed and native level change resets experience");
            check(denied(s,low,"hostility player PermActor difficulty set 88"),"native L2 admin level command still denies ordinary player");
            var suggestions=s.getCommands().getDispatcher().getCompletionSuggestions(s.getCommands().getDispatcher().parse("guzhenren_malice difficulty ",low)).join();
            check(suggestions.isEmpty(),"no mutation suggestions sent to ordinary player");
            System.out.println("PERMISSION_TEST DEDICATED SUMMARY PASS "+passed);
        }finally{DifficultyState.get(s).set(old);config.set(oldCap);players.remove(p);players.remove(q);channels.forEach(c->c.finishAndReleaseAll());}
    }
    public static void single(MinecraftServer s)throws Exception{
        passed=0;var p=s.getPlayerList().getPlayers().get(0);var src=p.createCommandSourceStack();
        check(!s.isDedicatedServer()&&s.isSingleplayerOwner(p.getGameProfile()),"actual integrated-server owner");
        check(!s.getWorldData().isAllowCommands()&&!src.hasPermission(2),"actual singleplayer cheats OFF and command permission below2");
        check(ManagementPermission.canEdit(src),"owner can manage without cheats");
        check(run(s,src,"guzhenren_malice difficulty easy")==1&&DifficultyState.get(s).current()==Difficulty.EASY,"owner changes shared difficulty");
        check(run(s,src,"guzhenren_malice level 81")==1&&PlayerLevelCommands.data(p).getLevelEditor(p).getBase()==81,"owner changes native level without cheats or selectors");
        check(run(s,src,"guzhenren_malice level 80")==1&&PlayerLevelCommands.data(p).getLevelEditor(p).getBase()==80,"owner can adjust native level again");
        var guest=new FakePlayer(s.overworld(),new GameProfile(UUID.randomUUID(),"LanGuest"));var guestSrc=guest.createCommandSourceStack().withPermission(0);
        check(s.isSingleplayer()&&!s.isSingleplayerOwner(guest.getGameProfile())&&!ManagementPermission.canEdit(guestSrc),"integrated-server LAN guest does not inherit ownership");
        check(denied(s,guestSrc,"guzhenren_malice difficulty nightmare")&&denied(s,guestSrc,"guzhenren_malice level 1"),"LAN guest mutation commands rejected");
        var sameName=new FakePlayer(s.overworld(),new GameProfile(UUID.randomUUID(),p.getGameProfile().getName()));
        check(s.isSingleplayerOwner(sameName.getGameProfile())&&!ManagementPermission.canEdit(sameName.createCommandSourceStack().withPermission(0)),"same-name non-local connection cannot inherit no-cheats owner exception");
        sameName.discard();
        check(MaliceWelcome.chooserLines(p,DifficultyState.get(s)).stream().anyMatch(PermissionRuntimeTests::buttons),"owner sees clickable difficulty controls");
        check(!s.getWorldData().isAllowCommands(),"feature does not turn on cheats");
        guest.discard();System.out.println("PERMISSION_TEST SINGLE SUMMARY PASS "+passed);
    }
    public static void singleRestore(MinecraftServer s){
        passed=0;var p=s.getPlayerList().getPlayers().get(0);
        check(!s.isDedicatedServer()&&!s.getWorldData().isAllowCommands(),"real reopened singleplayer world retains cheats OFF");
        check(PlayerLevelCommands.data(p).getLevelEditor(p).getBase()==80,"native player base80 survives actual save/reopen");
        check(ManagementPermission.canEdit(p.createCommandSourceStack()),"singleplayer owner permission survives reopen");
        check(DifficultyState.get(s).current()==Difficulty.EASY,"shared difficulty survives save/reopen");
        System.out.println("PERMISSION_TEST SINGLE RESTART SUMMARY PASS "+passed);
    }
}
