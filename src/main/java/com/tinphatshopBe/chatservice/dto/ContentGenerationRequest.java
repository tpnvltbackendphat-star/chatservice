package com.tinphatshopBe.chatservice.dto;

import lombok.Data;
import java.util.List;

@Data
public class ContentGenerationRequest {
    private String productName;
    private String brand;
    private String price;
    private String shortDescription;
    private List<String> images;
    private List<String> weight;
}