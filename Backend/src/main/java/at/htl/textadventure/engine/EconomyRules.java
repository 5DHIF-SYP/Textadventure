package at.htl.textadventure.engine;
import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.ItemGrant;
import java.util.*;

/** Pure, integer-only trades. Inventory is the authoritative purse and all changes are atomic. */
public final class EconomyRules {
    private EconomyRules() { }
    public static GameState buy(GameContent content,GameState state,String npc,String item,int amount) {
        var economy=content.economy();
        var shop=economy.shops().stream().filter(s -> s.npcKey().equals(npc) && s.unitPrices().containsKey(item)).findFirst();
        if(shop.isEmpty()) throw new ItemGrants.Rejected(RejectionCode.NO_EFFECT);
        long cost=shop.get().price(item,amount);
        long wealth=economy.values().entrySet().stream().mapToLong(e -> (long)e.getValue()*state.player().inventory().getOrDefault(e.getKey(),0)).sum();
        if(wealth<cost) throw new ItemGrants.Rejected(RejectionCode.INSUFFICIENT_FUNDS);
        var inventory=new TreeMap<>(state.player().inventory());long remaining=cost;
        var denominations=economy.values().entrySet().stream().sorted(Comparator.<Map.Entry<String,Integer>>comparingInt(Map.Entry::getValue).thenComparing(Map.Entry::getKey)).toList();
        for(var currency:denominations) {
            int count=inventory.getOrDefault(currency.getKey(),0);
            int used=(int)Math.min(count,(remaining+currency.getValue()-1)/currency.getValue());
            if(used==0) continue;
            int left=count-used;if(left==0)inventory.remove(currency.getKey());else inventory.put(currency.getKey(),left);
            remaining-=(long)used*currency.getValue();
            if(remaining<=0) break;
        }
        var next=state.withPlayer(state.player().withInventory(inventory));
        var grants=new ArrayList<ItemGrant>();grants.add(new ItemGrant(item,amount));
        if(remaining<0) grants.add(new ItemGrant(economy.baseItemKey(),Math.toIntExact(-remaining)));
        return ItemGrants.apply(content,next,grants);
    }
    public static GameState exchange(GameContent content,GameState state,String npc,String from,String to,int amount) {
        var economy=content.economy();
        if(from.equals(to) || !economy.values().containsKey(from) || !economy.values().containsKey(to)
                || economy.shops().stream().noneMatch(s -> s.npcKey().equals(npc))) throw new ItemGrants.Rejected(RejectionCode.NO_EFFECT);
        if(state.player().inventory().getOrDefault(from,0)<amount) throw new ItemGrants.Rejected(RejectionCode.NOT_CARRIED);
        long value=(long)amount*economy.values().get(from);int targetValue=economy.values().get(to);
        if(value%targetValue!=0 || value/targetValue>Integer.MAX_VALUE) throw new ItemGrants.Rejected(RejectionCode.NO_EFFECT);
        var inventory=new TreeMap<>(state.player().inventory());int left=inventory.get(from)-amount;
        if(left==0)inventory.remove(from);else inventory.put(from,left);
        return ItemGrants.apply(content,state.withPlayer(state.player().withInventory(inventory)),List.of(new ItemGrant(to,(int)(value/targetValue))));
    }
    public static Optional<String> currency(GameContent content,String text) {
        for(String key:content.economy().values().keySet()) {
            var item=content.item(key).orElseThrow();
            String initials=Arrays.stream(item.name().split(" +")).filter(s -> !s.isEmpty()).map(s -> s.substring(0,1)).collect(java.util.stream.Collectors.joining());
            if(initials.equalsIgnoreCase(text)) return Optional.of(key);
        }
        return Optional.empty();
    }
}
