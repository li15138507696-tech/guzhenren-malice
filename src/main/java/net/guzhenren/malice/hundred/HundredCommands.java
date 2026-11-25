package net.guzhenren.malice.hundred;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class HundredCommands {
    private HundredCommands() {}
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        var root=Commands.literal("hundred");
        root.then(Commands.literal("status").executes(c->{
            c.getSource().sendSuccess(()->Component.literal(HundredController.status(c.getSource().getServer())),false);return 1;
        }));
        for(String action:new String[]{"start","pause","resume","stop","retry"}) {
            root.then(Commands.literal(action).requires(s->s.hasPermission(2)).executes(c->run(c.getSource(),action,0)));
        }
        root.then(Commands.literal("setday").requires(s->s.hasPermission(2)).then(
                Commands.argument("day",IntegerArgumentType.integer(1,100))
                .executes(c->run(c.getSource(),"setday",IntegerArgumentType.getInteger(c,"day")))));
        return root;
    }
    private static int run(CommandSourceStack src,String action,int day) {
        String error=HundredController.command(src.getServer(),action,day);
        if(error!=null){src.sendFailure(Component.literal(error));return 0;}
        src.sendSuccess(()->Component.literal(HundredController.status(src.getServer())),true);return 1;
    }
}
