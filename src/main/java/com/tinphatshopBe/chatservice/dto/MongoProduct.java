package com.tinphatshopBe.chatservice.dto;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;
import java.util.List;
import java.util.ArrayList;

@Document("products")
@Data
public class MongoProduct {
    @Id
    private String id;
    private String name;
    private String slug;

    private String description;
    private List<String> images;
    private String brand;
    private String brand1;

    private Double price;
    private Double oldPrice;

    private String catName;
    private String catId;
    private String subCat;
    private String thirdSubCat;

    private int countInStock;
    private int rating = 5;
    private int discount = 0;
    private int sale = 0;

    private List<String> productRam;
    private List<String> size;
    private List<String> productWeight;

    private String seoTitle;
    private String seoDescription;
    private List<String> seoKeywords = new ArrayList<>();

    private Date createdAt;
    private Date updatedAt;
}
