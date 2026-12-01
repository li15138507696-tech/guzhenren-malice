package net.guzhenren.malice.hundred;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Per-mob ownership for writes made via the synchronous, cancellable Mob target event. */
final class WildTargetLease<T> {
    private T owned, requested;
    private Object ownEvent;
    private long externalRevision;
    private boolean writing, acceptedUnchanged;

    T owned() {return owned;}

    void opened(Object event, T original) {
        if(writing && ownEvent==null && original==requested)ownEvent=event;
    }

    /** Called for accepted MOB_TARGET events only. A reassignment to the same entity still counts. */
    boolean accepted(Object event, T resolved) {
        if(writing && event==ownEvent && resolved==requested) {
            acceptedUnchanged=true;
            return false;
        }
        externalRevision++;
        owned=null;
        return true;
    }

    void publish(T wanted, Supplier<T> current, Consumer<T> setter) {
        if(wanted==null||writing||current.get()==wanted)return;
        long before=externalRevision;
        boolean accepted=write(wanted,setter);
        T actual=current.get();
        if(accepted && externalRevision==before && actual==wanted)owned=wanted;
        else if(actual!=owned)owned=null;
    }

    void release(Supplier<T> current, Consumer<T> setter) {
        if(owned==null||writing)return;
        T prior=owned;
        if(current.get()!=prior){owned=null;return;}
        write(null,setter);
        // A listener can veto or redirect the clear. Never force a target change.
        if(current.get()!=prior)owned=null;
    }

    private boolean write(T target, Consumer<T> setter) {
        writing=true;
        requested=target;
        try {
            setter.accept(target);
            return acceptedUnchanged;
        } finally {
            writing=false;
            acceptedUnchanged=false;
            requested=null;
            ownEvent=null;
        }
    }
}
