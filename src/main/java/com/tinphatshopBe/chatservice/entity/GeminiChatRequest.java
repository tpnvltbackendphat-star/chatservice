package com.tinphatshopBe.chatservice.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class GeminiChatRequest {
    private String message;
    private List<Map<String, String>> conversationHistory = new ArrayList<>();
}