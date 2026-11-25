package net.guzhenren.malice.hundred;

import java.util.*;

public final class HundredGroups {
    public record Member(UUID id, String dimension, double x, double y, double z, long lastAttack) {}
    private HundredGroups() {}
    public static List<List<Member>> group(List<Member> input, double radius) {
        List<Member> remaining = new ArrayList<>(input);
        remaining.sort(Comparator.comparing(m->m.id().toString()));
        List<List<Member>> result=new ArrayList<>();
        while(!remaining.isEmpty()) {
            List<Member> group=new ArrayList<>();group.add(remaining.remove(0));
            for(int i=0;i<group.size();i++) {
                Member a=group.get(i);
                for(Iterator<Member> it=remaining.iterator();it.hasNext();) {
                    Member b=it.next();
                    double dx=a.x-b.x, dy=a.y-b.y, dz=a.z-b.z;
                    if(a.dimension.equals(b.dimension)&&dx*dx+dy*dy+dz*dz<=radius*radius) {
                        group.add(b);it.remove();
                    }
                }
            }
            result.add(group);
        }
        return result;
    }
    public static List<Member> oldest(List<List<Member>> groups) {
        return groups.stream().min(Comparator.<List<Member>>comparingLong(
                g->g.stream().mapToLong(Member::lastAttack).max().orElse(0))
                .thenComparing(g->g.get(0).id.toString())).orElse(List.of());
    }
}
