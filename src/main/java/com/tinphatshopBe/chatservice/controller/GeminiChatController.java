package com.tinphatshopBe.chatservice.controller;


import com.tinphatshopBe.chatservice.dto.ChatResponse;
import com.tinphatshopBe.chatservice.entity.GeminiChatRequest;
import com.tinphatshopBe.chatservice.service.GeminiChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/api2/chat")
public class GeminiChatController {

    private final GeminiChatService geminiChatService;

    public GeminiChatController(GeminiChatService geminiChatService) {
        this.geminiChatService = geminiChatService;
    }
    @PostMapping("/message")
    public Mono<ResponseEntity<ChatResponse>> sendMessage(@RequestBody GeminiChatRequest request) {
        return geminiChatService.chat(request.getMessage(), request.getConversationHistory())
                .map(ResponseEntity::ok)
                .onErrorResume(e -> {
                    ChatResponse errorResponse = new ChatResponse();
                    errorResponse.setMessage("Xin lỗi, em đang gặp sự cố. Vui lòng thử lại!");
                    errorResponse.setProducts(List.of());
                    errorResponse.setSuggestions(List.of("Thử lại", "Tìm sản phẩm khác"));
                    errorResponse.setTimestamp(System.currentTimeMillis());
                    return Mono.just(ResponseEntity.status(500).body(errorResponse));
                });
    }
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Chatbot service is running");
    }
}