package com.tinphatshopBe.chatservice.controller;

import com.tinphatshopBe.chatservice.service.ChatMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api2/chat")
@RequiredArgsConstructor
public class ChatHistoryController {
    private final ChatMessageService chatMessageService;
}
