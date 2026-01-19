package com.tinphatshopBe.chatservice.config;

import com.tinphatshopBe.chatservice.service.GeminiChatService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GeminiConfig {

    @Bean
    public CommandLineRunner loadProductData(GeminiChatService geminiChatService) {
        return args -> {
            try {
                geminiChatService.loadProductData("Danh_Sach_San_Pham.csv");
            } catch (Exception e) {
                e.printStackTrace();
            }
        };
    }
}
