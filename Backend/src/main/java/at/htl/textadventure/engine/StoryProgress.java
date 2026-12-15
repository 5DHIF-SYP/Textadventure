package at.htl.textadventure.engine;
import java.util.*;
/** Only facts actually learned and explicit object interactions, persisted separately per player. */
public record StoryProgress(Set<String> facts,Set<String> interactions,Map<String,Integer> counters) {
    public static StoryProgress empty() { return new StoryProgress(Set.of(),Set.of(),Map.of()); }
    public StoryProgress { facts=facts==null?Set.of():Set.copyOf(facts); interactions=interactions==null?Set.of():Set.copyOf(interactions); counters=counters==null?Map.of():Map.copyOf(counters); }
    public StoryProgress learn(String key) { var set=new TreeSet<>(facts);set.add(key);return new StoryProgress(set,interactions,counters); }
    public StoryProgress interact(String key) { var set=new TreeSet<>(interactions);set.add(key);return new StoryProgress(facts,set,counters); }
    public StoryProgress count(String key,int count) { var map=new TreeMap<>(counters);map.put(key,count);return new StoryProgress(facts,interactions,map); }
}
