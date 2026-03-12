package com.tinphatshopBe.chatservice.entity;

import lombok.Data;
import java.util.List;

@Data
public class SeoGenerationResponse {
    private String seoTitle;
    private String metaDescription;
    private List<String> longTailKeywords;
    private String suggestion;
}