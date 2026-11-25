import net.guzhenren.malice.ManagementRules;
public class ManagementRulesTest {
    public static void main(String[] args){
        for(boolean dedicated:new boolean[]{false,true})for(boolean owner:new boolean[]{false,true})for(boolean op:new boolean[]{false,true}){
            boolean expected=op||(!dedicated&&owner);
            if(ManagementRules.canEdit(dedicated,owner,op)!=expected)throw new AssertionError("permission matrix");
        }
        System.out.println("ManagementRulesTest PASS (dedicated OP, solo owner without cheats, LAN guests, console)");
    }
}
