package com.tinphatshopBe.chatservice.service;

import com.tinphatshopBe.chatservice.dto.MongoProduct;
import com.tinphatshopBe.chatservice.service.GeminiChatService;
import com.tinphatshopBe.chatservice.dto.SeoGenerationRequest;
import com.tinphatshopBe.chatservice.entity.SeoGenerationResponse;
import lombok.RequiredArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
@Service
@RequiredArgsConstructor
public class ProductMongoDB {
    private final DSLContext context;
    private final MongoTemplate mongoTemplate;
    private final GeminiRequestSEOService geminiRequestSEOService;
    public void autoGenerateSeoForMissingProducts() {
        CompletableFuture.runAsync(() -> {
            System.out.println("🚀 Starting SEO Batch Generation...");

            Query query = new Query();
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("seoTitle").is(null),
                    Criteria.where("seoTitle").is("")
            ));

            List<MongoProduct> products = mongoTemplate.find(query, MongoProduct.class);
            System.out.println("🔍 Found " + products.size() + " products needing SEO.");

            int count = 0;
            for (MongoProduct p : products) {
                try {
                    count++;
                    System.out.println("⏳ Processing (" + count + "/" + products.size() + "): " + p.getName());

                    // 2. Prepare Data for AI
                    SeoGenerationRequest request = new SeoGenerationRequest();
                    request.setProductName(p.getName());
                    request.setCategoryName(p.getCatName() != null ? p.getCatName() : "Sản phẩm");
                    request.setPrice(p.getPrice() != null ? String.format("%.0f", p.getPrice()) : "0");
                    request.setBrand(p.getBrand() != null ? p.getBrand() : "TipaShop");

                    // Strip HTML from description to save tokens and make it cleaner for AI
                    String cleanDesc = p.getDescription() != null ? p.getDescription().replaceAll("<[^>]*>", "") : "";
                    request.setDescription(cleanDesc.length() > 500 ? cleanDesc.substring(0, 500) : cleanDesc);

                    // 3. Call Gemini (Block prevents async chaos in a batch loop)
                    SeoGenerationResponse response = geminiRequestSEOService.generateSeoAttributes(request).block();

                    if (response != null) {
                        // 4. Update Product
                        p.setSeoTitle(response.getSeoTitle());
                        p.setSeoDescription(response.getMetaDescription());
                        p.setSeoKeywords(response.getLongTailKeywords());

                        // Save immediately to safe progress
                        mongoTemplate.save(p);
                        System.out.println("✅ Saved SEO for: " + p.getName());
                    }

                    // 5. CRITICAL: Rate Limiting
                    // Sleep 4 seconds to stay under ~15 requests per minute (Safety buffer)
                    Thread.sleep(4000);

                } catch (Exception e) {
                    System.err.println("❌ Failed for product: " + p.getName() + " - " + e.getMessage());
                    // Continue to next product even if one fails
                }
            }
            System.out.println("🎉 SEO Batch Generation Completed!");
        });
    }
    public Mono<String> generateSeoForNextBatch(int batchSize) {
        return Mono.fromCallable(() -> {
                    Query query = new Query();
                    query.addCriteria(new Criteria().orOperator(
                            Criteria.where("seoTitle").is(null),
                            Criteria.where("seoTitle").is("")
                    ));
                    query.limit(batchSize);
                    query.with(Sort.by(Sort.Direction.ASC, "_id"));
                    return mongoTemplate.find(query, MongoProduct.class);
                })
                .flatMap(products -> {
                    if (products.isEmpty()) {
                        return Mono.just("✅ All products already have SEO data! No work needed.");
                    }

                    StringBuilder logBuilder = new StringBuilder();
                    logBuilder.append("🚀 Processing batch of ").append(products.size()).append(" products:\n");

                    return Flux.fromIterable(products)
                            .concatMap(p -> {
                                return processSingleProductSeo(p)
                                        .doOnNext(msg -> logBuilder.append(msg).append("\n"))
                                        .delayElement(Duration.ofSeconds(2));
                            })
                            .then(Mono.fromCallable(logBuilder::toString));
                });
    }

    private Mono<String> processSingleProductSeo(MongoProduct p) {
        SeoGenerationRequest request = new SeoGenerationRequest();
        request.setProductName(p.getName());
        request.setCategoryName(p.getCatName() != null ? p.getCatName() : "Sản phẩm");
        request.setPrice(p.getPrice() != null ? String.format("%.0f", p.getPrice()) : "0");
        request.setBrand(p.getBrand() != null ? p.getBrand() : "TipaShop");

        String cleanDesc = p.getDescription() != null ? p.getDescription().replaceAll("<[^>]*>", "") : "";
        request.setDescription(cleanDesc.length() > 500 ? cleanDesc.substring(0, 500) : cleanDesc);

        return geminiRequestSEOService.generateSeoAttributes(request)
                .map(response -> {
                    Query query = new Query(Criteria.where("_id").is(p.getId()));
                    Update update = new Update();

                    String safeTitle = response.getSeoTitle();
                    String safeDesc = response.getMetaDescription();

                    if (safeTitle != null && safeTitle.length() > 65) {
                        safeTitle = safeTitle.substring(0, 65);
                    }

                    if (safeDesc != null && safeDesc.length() > 160) {
                        safeDesc = safeDesc.substring(0, 157) + "...";
                    }

                    update.set("seoTitle", safeTitle);
                    update.set("seoDescription", safeDesc);
                    update.set("seoKeywords", response.getLongTailKeywords());

                    mongoTemplate.updateFirst(query, update, MongoProduct.class);
                    return "   ✅ Updated: " + p.getName();
                })
                .onErrorResume(e -> Mono.just("   ❌ Failed: " + p.getName() + " (" + e.getMessage() + ")"));
    }
}
