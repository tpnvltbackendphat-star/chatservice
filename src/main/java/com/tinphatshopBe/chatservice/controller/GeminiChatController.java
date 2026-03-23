package com.tinphatshopBe.chatservice.controller;


import com.tinphatshopBe.chatservice.dto.ChatResponse;
import com.tinphatshopBe.chatservice.dto.ContentGenerationRequest;
import com.tinphatshopBe.chatservice.dto.SeoGenerationRequest;
import com.tinphatshopBe.chatservice.entity.GeminiChatRequest;
import com.tinphatshopBe.chatservice.entity.SeoGenerationResponse;
import com.tinphatshopBe.chatservice.service.GeminiChatService;
import com.tinphatshopBe.chatservice.service.GeminiRequestSEOService;
import com.tinphatshopBe.chatservice.service.ProductMongoDB;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api2/chat")
public class GeminiChatController {

    private final GeminiChatService geminiChatService;
    private final GeminiRequestSEOService geminiRequestSEOService;
    private final ProductMongoDB productMongoDB;

    public GeminiChatController(GeminiChatService geminiChatService, GeminiRequestSEOService geminiRequestSEOService, ProductMongoDB productMongoDB) {
        this.geminiChatService = geminiChatService;
        this.geminiRequestSEOService = geminiRequestSEOService;
        this.productMongoDB = productMongoDB;
    }
    @PostMapping("/message")
    public Mono<ResponseEntity<ChatResponse>> sendMessage(@RequestBody GeminiChatRequest request) {
        return geminiChatService.chat(request.getMessage(), request.getConversationHistory())
                .map(ResponseEntity::ok)
                .onErrorResume(e -> {
                    ChatResponse errorResponse = new ChatResponse();
                    errorResponse.setMessage("Xin lỗi, em đang gặp sự cố. Vui lòng thử lại giúp em ạ!");
                    errorResponse.setProducts(List.of());
                    errorResponse.setSuggestions(List.of("Thử lại", "Tìm sản phẩm khác"));
                    errorResponse.setTimestamp(System.currentTimeMillis());
                    return Mono.just(ResponseEntity.status(500).body(errorResponse));
                });
    }
    @PostMapping("/generate-seo")
    public Mono<ResponseEntity<SeoGenerationResponse>> generateSeo(@RequestBody SeoGenerationRequest request) {
        return geminiRequestSEOService.generateSeoAttributes(request)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(ResponseEntity.status(500).build()));
    }
    @PostMapping("/generate-missing-seo")
    public ResponseEntity<String> generateMissingSeo() {
        productMongoDB.autoGenerateSeoForMissingProducts();

        return ResponseEntity.ok("Job started! The system is generating SEO for missing products in the background. Check server logs for progress.");
    }
    @PostMapping("/generate-seo-batch")
    public Mono<ResponseEntity<String>> generateSeoBatch(@RequestParam(defaultValue = "3") int limit) {
        return productMongoDB.generateSeoForNextBatch(limit)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(ResponseEntity.status(500).body("Error: " + e.getMessage())));
    }

    @PostMapping("/generate-content")
    public Mono<ResponseEntity<Map<String, String>>> generateContent(@RequestBody ContentGenerationRequest request) {
        return geminiRequestSEOService.generateProductDescription(request)
                .map(content -> ResponseEntity.ok(Collections.singletonMap("content", content)))
                .onErrorResume(e -> Mono.just(ResponseEntity.status(500).body(Collections.singletonMap("content", ""))));
    }
    @PostMapping("/generate-short-description")
    public Mono<ResponseEntity<Map<String, String>>> generateShortDescription(@RequestBody ContentGenerationRequest request) {
        return geminiRequestSEOService.generateShortDescription(request)
                .map(content -> ResponseEntity.ok(Collections.singletonMap("content", content)))
                .onErrorResume(e -> Mono.just(ResponseEntity.status(500).body(Collections.singletonMap("content", ""))));
    }
    @PostMapping("/generate-blog-seo")
    public Mono<ResponseEntity<SeoGenerationResponse>> generateBlogSeo(@RequestBody Map<String, String> request) {
        String title = request.get("title");
        String content = request.get("content");
        if (title == null || content == null) {
            return Mono.just(ResponseEntity.badRequest().build());
        }
        return geminiRequestSEOService.generateBlogSeo(title, content)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(ResponseEntity.status(500).build()));
    }
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Chatbot service is running");
    }
}