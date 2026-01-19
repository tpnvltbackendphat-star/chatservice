package com.tinphatshopBe.chatservice.dto;

import lombok.Data;
import java.util.List;

@Data
public class ChatResponse {
    private String message;
    private List<ProductCard> products;
    private List<String> suggestions;
    private long timestamp;

    @Data
    public static class ProductCard {
        private String id;
        private String name;
        private String price;
        private String originalPrice;
        private String discount;
        private String image;
        private String link;
        private String brand;
        private String category;
    }
}