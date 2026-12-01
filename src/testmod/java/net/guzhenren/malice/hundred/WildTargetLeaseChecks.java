package net.guzhenren.malice.hundred;

/** Tests the actual lease using synchronous target-event sequences, without a game world. */
public final class WildTargetLeaseChecks {
    public static void main(String[] args) {
        Object a = new Object(), b = new Object();
        var mob = new Slot();
        mob.publish(a);
        require(mob.target == a && mob.lease.owned() == a, "successful publication acquires lease");
        mob.release();
        require(mob.target == null && mob.lease.owned() == null, "handoff clears the goal's unchanged target");

        mob.external(a);
        mob.publish(a);
        mob.release();
        require(mob.target == a, "existing native seed was never owned");

        mob.external(null);
        mob.publish(a);
        mob.external(b);
        mob.release();
        require(mob.target == b, "different native replacement is preserved");

        mob.external(null);
        mob.publish(a);
        mob.external(a);
        mob.release();
        require(mob.target == a, "same-entity native/RTS reassignment transfers ownership");

        mob.external(null);
        mob.publish(a);
        mob.cancel = true;
        mob.external(b);
        mob.cancel = false;
        mob.release();
        require(mob.target == null, "canceled external replacement does not revoke ownership");

        mob.cancel = true;
        mob.publish(a);
        require(mob.lease.owned() == null && mob.target == null, "canceled publication is not owned");
        mob.cancel = false;
        mob.redirect = b;
        mob.publish(a);
        mob.release();
        require(mob.target == b && mob.lease.owned() == null, "event's redirected target is not owned");

        mob.external(null);
        mob.publish(a);
        mob.cancel = true;
        mob.release();
        require(mob.target == a && mob.lease.owned() == a, "a vetoed clear is not treated as complete");
        mob.cancel = false;
        mob.release();
        require(mob.target == null, "a subsequent accepted clear completes the handoff");

        mob.nested = b;
        mob.publish(a);
        mob.release();
        require(mob.target == a && mob.lease.owned() == null, "reentrant external writer makes attribution conservative");
        System.out.println("WildTargetLeaseChecks PASS (native/RTS identity, veto, redirect, nested event)");
    }

    private static final class Slot {
        final WildTargetLease<Object> lease = new WildTargetLease<>();
        Object target, redirect, nested;
        boolean cancel;
        void publish(Object wanted) {lease.publish(wanted, ()->target, this::set);}
        void release() {lease.release(()->target, this::set);}
        void external(Object wanted) {set(wanted);}
        void set(Object wanted) {
            Object event = new Object();
            lease.opened(event,wanted);
            if(nested!=null) {Object other=nested;nested=null;set(other);}
            if(cancel)return;
            Object result=redirect==null?wanted:redirect;
            redirect=null;
            lease.accepted(event,result);
            target=result;
        }
    }

    private static void require(boolean okay, String label) {
        if(!okay)throw new AssertionError(label);
    }
}
