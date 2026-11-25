package net.guzhenren.malice.hundred;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/** User-specified 1..5 classification, checked against 9.8. Catalogue is separate from raid admission. */
public final class HundredRealms {
    public static final List<String> NAMES=List.of("普通妖兽","百兽王","千兽王","万兽王","兽皇");
    private static final List<List<String>> CATALOGUE=List.of(
            List.of("bao","bing_jiao_sha","dian_lang","dian_xiong","hong_xiong","hui_lang","hui_xiong","huli_0","huli_1","hunshou_1","lan_feng_sun","lu","mumeishujing_1","qiliu_he","shi_ying_she","shuilingyang","tu_lang","tu_quan","xiong","xuefu","yingkegui"),
            List.of("anduodiao","bing_lin_sha","bishuiling","feng_huo_ying","fengyun_he","gangjiagui","hao_dian_lang","hu","huli_2","hunshou_2","huoyanxiong","ke_wen_she","mumeishujing_2","rongwenlu","xunjiejinbao","xuxuyifu","yan_xu_quan"),
            List.of("chuanyuqingbao","daochixuefu","huli_3","hunshou_3","jinfenghu","lei_dian_lang","lianchenlu","lie_gang_feng_ying","lieyanxiong","lingbohe","lueshiying","mumeishujing_3","shangjianxuangui","su_hui_she","xuan_shuang_bing_sha","yao_ya_quan","yuanyuelin"),
            List.of("biao","cangyuelingjun","dilaoleiguantoulang","han_yuan_bing_sha","huishangao","huli_4","hunshou_4","jinrenwanghu","lei_guan_tou_lang","liandingjielu","liaoyuanhuoxiong","mumeishujing_4","qiebaoxuanying","xueyingxionghe","xueyuxingfu","yao_guang_feng_sun","yue_ao_yan_quan","zhou_shi_ling_ran","zixiaojiebao"),
            List.of("bing_po_long_wen_sha","bumiexuanwu","fengleidianlanghuang","hhongtaofuhailing","huli_5","hunshou","ji_feng_lve_yun_diao","jinhuomoyanxiong","lixuemofu","mumeishujing_5","qianlianguichenlu","shan_mai_di_yan_quan","shentouguiduoxiao","shi_kong_zhen_yu_mang","xiongshabaihu","yinyangshengsihe","ziyaojiexingbao"));
    private static final Map<String,Integer> RANKS=buildRanks();
    private static final List<List<String>> POOLS=List.of(
            // 1.5.0 widened the raid pool from 13 to 32 so every realm and every combat
            // archetype is actually reachable. Every ID below is also in CATALOGUE.
            List.of("hui_lang","tu_quan","dian_lang","xiong","hui_xiong","hong_xiong","dian_xiong","tu_lang","bao","shi_ying_she"),
            List.of("yan_xu_quan","hu","gangjiagui","xunjiejinbao","ke_wen_she"),
            List.of("yao_ya_quan","lei_dian_lang","lianchenlu","shangjianxuangui","su_hui_she"),
            List.of("yue_ao_yan_quan","dilaoleiguantoulang","lei_guan_tou_lang","liaoyuanhuoxiong","jinrenwanghu","qiebaoxuanying"),
            List.of("shan_mai_di_yan_quan","bumiexuanwu","fengleidianlanghuang","xiongshabaihu","hhongtaofuhailing","ji_feng_lve_yun_diao"));
    private HundredRealms() {}
    private static Map<String,Integer> buildRanks() {
        Map<String,Integer> ranks=new HashMap<>();
        for(int rank=0;rank<CATALOGUE.size();rank++)for(String id:CATALOGUE.get(rank))
            if(ranks.put(id,rank)!=null)throw new IllegalStateException("Duplicate native beast rank: "+id);
        return Map.copyOf(ranks);
    }
    /** Zero-based native rank; unknown IDs, other namespaces and effects return -1. */
    public static int rank(String id) {
        if(id==null)return -1;
        if(id.startsWith("guzhenren:"))id=id.substring("guzhenren:".length());
        return RANKS.getOrDefault(id,-1);
    }
    public static List<String> catalogue(int rank) {return CATALOGUE.get(rank);}
    public static List<String> pool(int realm) {return POOLS.get(realm);}
    public static String name(int realm) {return NAMES.get(realm);}
}
