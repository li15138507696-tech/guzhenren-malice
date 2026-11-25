package net.guzhenren.malice;
/** Integrated-world ownership is not the same as every player on an integrated server. */
public final class ManagementRules {
    private ManagementRules(){}
    public static boolean canEdit(boolean dedicated,boolean owner,boolean op){return op||(!dedicated&&owner);}
}
