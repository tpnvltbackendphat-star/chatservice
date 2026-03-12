package com.tinphatshopBe.chatservice.dto;

import lombok.Data;

@Data
public class SeoGenerationRequest {
    private String productName;
    private String categoryName;
    private String price;
    private String brand;
    private String description;
}