package at.htl.textadventure.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Approved integration bindings absent from the immutable story files. Entity text stays in Story/. */
@ConfigurationProperties("game.story")
public record StoryIntegrationProperties(@DefaultValue("coin") String coinItem,
        @DefaultValue("lumbus-sticker") String baseItem,@DefaultValue("dixi-sticker") String largeItem,
        @DefaultValue("10") int largeValue,@DefaultValue("staff-rosie") String shopNpc,
        @DefaultValue("musical-tickets") String saleItem,@DefaultValue("10") int unitPrice,
        @DefaultValue("20") int taxPercent,@DefaultValue("300") int coinIntervalSeconds,
        @DefaultValue("eg-hallway-30-20") String lowerLanding,@DefaultValue("og-hallway-31-2") String upperLanding) {
    public static StoryIntegrationProperties defaults() { return new StoryIntegrationProperties("coin","lumbus-sticker","dixi-sticker",10,"staff-rosie","musical-tickets",10,20,300,"eg-hallway-30-20","og-hallway-31-2"); }
    public StoryIntegrationProperties {
        if(largeValue<1 || unitPrice<1 || taxPercent<0 || taxPercent>100 || coinIntervalSeconds<1)
            throw new IllegalArgumentException("Invalid story economy configuration");
    }
}
