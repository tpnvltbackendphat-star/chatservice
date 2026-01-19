package com.tinphatshopBe.chatservice.handler;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tinphatshopBe.chatservice.entity.ChatMessage;
import com.tinphatshopBe.chatservice.service.ChatMessageService;
import com.tinphatshopBe.chatservice.service.ChatSessionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler implements WebSocketHandler {

    private final ChatSessionManager sessionManager;
    private final ChatMessageService chatMessageService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Sinks.Many<ChatMessage> messageSink = Sinks.many().multicast().onBackpressureBuffer();
    private final Flux<ChatMessage> messageFlux = messageSink.asFlux().publish().autoConnect(0);

    // ADMIN_ID cố định - chỉ có 1 admin
    private static final String ADMIN_ID = "68ce6105adc40ab228a4a849";

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        String sessionId = session.getId();
        log.info("========================================");
        log.info("🔗 NEW WEBSOCKET CONNECTION");
        log.info("   Session ID: {}", sessionId);
        log.info("   URI: {}", session.getHandshakeInfo().getUri());
        log.info("   Remote Address: {}", session.getHandshakeInfo().getRemoteAddress());
        log.info("========================================");

        sessionManager.addSession(sessionId, session);

        Mono<Void> input = session.receive()
                .doOnNext(msg -> log.info("📥 [IN {}] {}", sessionId, msg.getPayloadAsText()))
                .flatMap(msg -> handleIncomingMessage(msg.getPayloadAsText(), session))
                .doOnError(err -> log.error("❌ Error in session {}: {}", sessionId, err.getMessage()))
                .doFinally(s -> {
                    sessionManager.removeSession(sessionId);
                    log.info("🔌 Session {} closed: {}", sessionId, s);
                })
                .then();

        Flux<WebSocketMessage> output = messageFlux
                .doOnNext(msg -> log.debug("🔍 Checking message: type={}, roomId={}, userId={}",
                        msg.getType(), msg.getRoomId(), msg.getUserId()))
                .filter(msg -> shouldSendToSession(msg, sessionId))
                .doOnNext(msg -> log.info("✅ Will send to session {}: type={}, roomId={}",
                        sessionId, msg.getType(), msg.getRoomId()))
                .map(this::serializeMessage)
                .flatMap(opt -> opt.map(Mono::just).orElseGet(Mono::empty))
                .map(session::textMessage)
                .doOnNext(m -> log.info("📤 [OUT {}] {}", sessionId, m.getPayloadAsText()));

        return session.send(output).and(input);
    }

    private Mono<Void> handleIncomingMessage(String payload, WebSocketSession session) {
        return Mono.defer(() -> {
            try {
                ChatMessage message = objectMapper.readValue(payload, ChatMessage.class);
                message.setCurrentTimestamp();


                log.info("📨 PARSED MESSAGE:");
                log.info("   Type: {}", message.getType());
                log.info("   Sender: {} ({})", message.getSender(), message.getSenderType());
                log.info("   UserId: {}", message.getUserId());
                log.info("   RoomId: {}", message.getRoomId());
                log.info("   Content: {}", message.getContent());

                switch (message.getType()) {
                    case CHAT_MESSAGE:
                        handleChatMessage(message);
                        break;

                    case TYPING:
                        handleTyping(message);
                        break;

                    case SUBSCRIBE:
                        handleSubscribe(message, session);
                        break;

                    case UNSUBSCRIBE:
                        handleUnsubscribe(message, session);
                        break;

                    default:
                        log.warn("⚠️ Unknown message type: {}", message.getType());
                }
            } catch (JsonProcessingException e) {
                log.error("❌ Error parsing message: {} - payload: {}", e.getMessage(), payload);
            }
            return Mono.empty();
        });
    }

    private void handleChatMessage(ChatMessage message) {
        log.info("💬 ====== PROCESSING CHAT_MESSAGE ======");
        log.info("   From: {} ({})", message.getSender(), message.getSenderType());
        log.info("   Room: {}", message.getRoomId());
        log.info("   Content: {}", message.getContent());

        if (message.getRoomId() == null || message.getRoomId().isBlank()) {
            log.error("❌ Message has no roomId! Ignoring...");
            return;
        }

        try {
            chatMessageService.saveMessage(message);
            log.info("✅ Message saved to database");
        } catch (Exception e) {
            log.error("❌ Failed to save message: {}", e.getMessage(), e);
        }

        log.info("📢 Broadcasting message to room: {}", message.getRoomId());
        messageSink.tryEmitNext(message);
    }
    private void handleTyping(ChatMessage message) {
        log.debug("⌨️ {} is typing in room {}", message.getSender(), message.getRoomId());
        messageSink.tryEmitNext(message);
    }

    private void handleSubscribe(ChatMessage message, WebSocketSession session) {
        String sessionId = session.getId();
        String finalRoomId = message.getRoomId();

        log.info("📝 ====== PROCESSING SUBSCRIBE ======");
        log.info("   SessionId: {}", sessionId);
        log.info("   UserId: {}", message.getUserId());
        log.info("   Sender: {}", message.getSender());
        log.info("   SenderType: {}", message.getSenderType());

        if ("USER".equals(message.getSenderType())) {
            handleUserSubscribe(message, sessionId);
        } else if ("ADMIN".equals(message.getSenderType())) {
            handleAdminSubscribe(message, sessionId);
        }
    }

    private void handleUserSubscribe(ChatMessage message, String sessionId) {
        String finalRoomId = chatMessageService.ensureRoomExists(
                message.getUserId(),
                message.getSender(),
                ADMIN_ID
        );
        message.setRoomId(finalRoomId);

        sessionManager.subscribeToRoom(sessionId, finalRoomId, message.getUserId());
        log.info("✅ USER {} subscribed to room {} (session: {})",
                message.getSender(), finalRoomId, sessionId);

        sendMessageHistory(message.getUserId(), finalRoomId, message.getTimestamp());

        ChatMessage joinMessage = ChatMessage.builder()
                .type(ChatMessage.MessageType.USER_JOINED)
                .userId(message.getUserId())
                .sender(message.getSender())
                .senderType("USER")
                .roomId(finalRoomId)
                .timestamp(message.getTimestamp())
                .build();
        log.info("📢 Broadcasting USER_JOINED to admin_lobby");
        messageSink.tryEmitNext(joinMessage);

        String adminSessionId = sessionManager.getSessionIdByUserId(ADMIN_ID);
        if (adminSessionId != null) {
            sessionManager.subscribeToRoom(adminSessionId, finalRoomId, ADMIN_ID);
            log.info("👑 ADMIN auto-subscribed to room {} (session: {})", finalRoomId, adminSessionId);
            sendRoomListToAdmin(ADMIN_ID, message.getTimestamp());
        } else {
            log.warn("⚠️ ADMIN not connected, cannot auto-subscribe to room {}", finalRoomId);
        }
        sendSubscribeConfirmation(message.getUserId(), finalRoomId, message.getTimestamp());
    }
    private void handleAdminSubscribe(ChatMessage message, String sessionId) {
        String requestedRoom = message.getRoomId();
        sessionManager.subscribeToRoom(sessionId, "admin_lobby", ADMIN_ID);
        log.info("✅ ADMIN subscribed to admin_lobby with ADMIN_ID={} (session: {})", ADMIN_ID, sessionId);

        if (requestedRoom != null && !requestedRoom.equals("admin_lobby") && !requestedRoom.isBlank()) {
            sessionManager.subscribeToRoom(sessionId, requestedRoom, ADMIN_ID);
            log.info("✅ ADMIN subscribed to specific room: {} (session: {})", requestedRoom, sessionId);
            sendMessageHistory(ADMIN_ID, requestedRoom, message.getTimestamp());
            chatMessageService.markRoomAsRead(requestedRoom);
        }

        sendRoomListToAdmin(ADMIN_ID, message.getTimestamp());
        sendSubscribeConfirmation(ADMIN_ID, requestedRoom != null ? requestedRoom : "admin_lobby", message.getTimestamp());
    }
    private void sendMessageHistory(String userId, String roomId, String timestamp) {
        List<ChatMessage> oldMessages = chatMessageService.getMessagesByRoom(roomId, 50);

        log.info("📜 Sending {} history messages to user {} for room {}",
                oldMessages.size(), userId, roomId);

        ChatMessage historyMsg = ChatMessage.builder()
                .type(ChatMessage.MessageType.MESSAGE_HISTORY)
                .userId(userId)
                .roomId(roomId)
                .messageHistory(oldMessages)
                .timestamp(timestamp)
                .build();
        messageSink.tryEmitNext(historyMsg);
    }
    private void sendRoomListToAdmin(String adminId, String timestamp) {
        List<ChatMessage.RoomInfo> rooms = chatMessageService.getAdminRooms(adminId);

        log.info("📋 Sending room list ({} rooms) to admin {}", rooms.size(), adminId);

        ChatMessage roomListMsg = ChatMessage.builder()
                .type(ChatMessage.MessageType.ROOM_LIST)
                .userId(adminId)
                .rooms(rooms)
                .timestamp(timestamp)
                .build();
        messageSink.tryEmitNext(roomListMsg);
    }
    private void sendSubscribeConfirmation(String userId, String roomId, String timestamp) {
        ChatMessage confirm = ChatMessage.builder()
                .type(ChatMessage.MessageType.SUBSCRIBE)
                .userId(userId)
                .roomId(roomId)
                .content("SUBSCRIBED")
                .timestamp(timestamp)
                .build();

        log.info("✅ Sending SUBSCRIBE confirmation to user {} for room {}", userId, roomId);
        messageSink.tryEmitNext(confirm);
    }
    private void handleUnsubscribe(ChatMessage message, WebSocketSession session) {
        sessionManager.unsubscribeFromRoom(session.getId(), message.getRoomId());
        log.info("👋 User {} unsubscribed from room {}", message.getSender(), message.getRoomId());

        ChatMessage left = ChatMessage.builder()
                .type(ChatMessage.MessageType.USER_LEFT)
                .userId(message.getUserId())
                .sender(message.getSender())
                .roomId(message.getRoomId())
                .timestamp(message.getTimestamp())
                .build();
        messageSink.tryEmitNext(left);
    }
    private boolean shouldSendToSession(ChatMessage msg, String sessionId) {
        ChatMessage.MessageType type = msg.getType();
        String roomId = msg.getRoomId();
        String userId = msg.getUserId();

        log.debug("🔍 shouldSendToSession: type={}, roomId={}, userId={}, sessionId={}",
                type, roomId, userId, sessionId);

        switch (type) {
            case TYPING:
                String senderSessionId = sessionManager.getSessionIdByUserId(msg.getUserId());
                if (sessionId.equals(senderSessionId)) {
                    return false;
                }
                return roomId != null && sessionManager.isSessionInRoom(sessionId, roomId);

            case SUBSCRIBE:
                if (userId != null) {
                    String targetSession = sessionManager.getSessionIdByUserId(userId);
                    boolean match = sessionId.equals(targetSession);
                    log.debug("📝 SUBSCRIBE confirmation: userId={}, targetSession={}, currentSession={}, match={}",
                            userId, targetSession, sessionId, match);
                    return match;
                }
                return false;

            case ROOM_LIST:
                if (userId != null) {
                    String targetSession = sessionManager.getSessionIdByUserId(userId);
                    boolean match = sessionId.equals(targetSession);
                    log.debug("📋 ROOM_LIST: userId={}, targetSession={}, currentSession={}, match={}",
                            userId, targetSession, sessionId, match);
                    return match;
                }
                return false;

            case MESSAGE_HISTORY:
                if (userId != null) {
                    String targetSession = sessionManager.getSessionIdByUserId(userId);
                    boolean match = sessionId.equals(targetSession);
                    log.debug("📜 MESSAGE_HISTORY: userId={}, targetSession={}, currentSession={}, match={}",
                            userId, targetSession, sessionId, match);
                    return match;
                }
                return false;

            case USER_JOINED:
                if ("USER".equals(msg.getSenderType())) {
                    boolean inLobby = sessionManager.isSessionInRoom(sessionId, "admin_lobby");
                    log.debug("👤 USER_JOINED: session {} in admin_lobby = {}", sessionId, inLobby);
                    return inLobby;
                }
                return false;

            case CHAT_MESSAGE:
                if (roomId != null) {
                    boolean inRoom = sessionManager.isSessionInRoom(sessionId, roomId);
                    log.debug("💬 CHAT_MESSAGE: session {} in room {} = {}", sessionId, roomId, inRoom);
                    return inRoom;
                }
                return false;

            case USER_LEFT:
                if (roomId != null) {
                    return sessionManager.isSessionInRoom(sessionId, roomId);
                }
                return false;

            default:
                log.warn("⚠️ Unknown message type in shouldSendToSession: {}", type);
                if (roomId != null) {
                    return sessionManager.isSessionInRoom(sessionId, roomId);
                }
                return false;
        }
    }
    private Optional<String> serializeMessage(ChatMessage message) {
        try {
            return Optional.of(objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException e) {
            log.error("❌ Error serializing message: {}", e.getMessage());
            return Optional.empty();
        }
    }
}