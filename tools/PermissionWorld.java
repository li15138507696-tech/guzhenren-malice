import java.nio.file.*;
import net.minecraft.nbt.*;
/** Only used on a copied, project-owned test world; never edit a running/user world. */
public final class PermissionWorld {
    public static void main(String[] args)throws Exception{
        Path path=Path.of(args[0]);
        var root=NbtIo.readCompressed(path,NbtAccounter.unlimitedHeap());var data=root.getCompound("Data");
        data.putBoolean("allowCommands",false);data.putInt("GameType",0);data.remove("Player");
        data.putString("LevelName","permission-single-no-cheats");NbtIo.writeCompressed(root,path);
        System.out.println("Copied test world: allowCommands=false, GameType=survival");
    }
}
