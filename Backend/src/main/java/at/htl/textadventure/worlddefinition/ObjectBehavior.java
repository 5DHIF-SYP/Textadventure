package at.htl.textadventure.worlddefinition;
import java.util.*;
public record ObjectBehavior(Optional<String> requiredUseItemKey,Optional<String> containsItemKey,
        boolean requiresTampering,int petsRequired,List<Hint> hints) {
    public static ObjectBehavior empty() { return new ObjectBehavior(Optional.empty(),Optional.empty(),false,0,List.of()); }
    public ObjectBehavior { requiredUseItemKey=requiredUseItemKey==null?Optional.empty():requiredUseItemKey; containsItemKey=containsItemKey==null?Optional.empty():containsItemKey; hints=hints==null?List.of():List.copyOf(hints);
        if(petsRequired<0 || (!hints.isEmpty() && petsRequired<1)) throw new IllegalArgumentException("Invalid hint threshold"); }
    public record Hint(String objectiveKey,String text,Optional<String> roomKey) {
        public Hint { Keys.require(objectiveKey,"hint objective"); Keys.require(text,"hint text"); roomKey=roomKey==null?Optional.empty():roomKey; }
    }
}
