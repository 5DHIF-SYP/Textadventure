package at.htl.textadventure.worlddefinition;
import java.util.*;

/** Integer sticker values and shop bindings; no floating-point money or client-owned balances. */
public record EconomyDefinition(String baseItemKey,Map<String,Integer> values,List<Shop> shops,int coinIntervalSeconds,String coinItemKey,String coinTileKey) {
    public static EconomyDefinition empty() { return new EconomyDefinition("",Map.of(),List.of(),0,"",""); }
    public EconomyDefinition { values=Map.copyOf(values); shops=List.copyOf(shops); }
    public record Shop(String key,String npcKey,int taxPercent,Map<String,Integer> unitPrices) {
        public Shop { Keys.require(key,"shop key"); Keys.require(npcKey,"shop NPC"); unitPrices=Map.copyOf(unitPrices);
            if(taxPercent<0 || taxPercent>100 || unitPrices.values().stream().anyMatch(p -> p<1)) throw new IllegalArgumentException("Invalid shop price/tax"); }
        public long price(String item,int amount) {
            long net=Math.multiplyExact((long)unitPrices.get(item),amount);
            return Math.addExact(net,Math.addExact(Math.multiplyExact(net,taxPercent),99)/100);
        }
    }
}
