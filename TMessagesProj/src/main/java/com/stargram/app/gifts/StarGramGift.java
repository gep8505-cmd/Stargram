package com.stargram.app.gifts;

public class StarGramGift {

    private final String id;
    private final String name;
    private final String imageUrl;
    private final String rarity;
    private final long price;
    private final boolean collectible;

    public StarGramGift(
            String id,
            String name,
            String imageUrl,
            String rarity,
            long price,
            boolean collectible
    ) {
        this.id = id;
        this.name = name;
        this.imageUrl = imageUrl;
        this.rarity = rarity;
        this.price = price;
        this.collectible = collectible;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getRarity() {
        return rarity;
    }

    public long getPrice() {
        return price;
    }

    public boolean isCollectible() {
        return collectible;
    }
}
