package com.tinphatshopBe.chatservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tinphatshopBe.chatservice.entity.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

import static com.tinphatshopBe.chatservice.jooq.Tables.CHAT_MESSAGE;
import static com.tinphatshopBe.chatservice.jooq.Tables.CHAT_ROOM;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final DSLContext ctx;
    private final ObjectMapper objectMapper;

    public void saveMessage(ChatMessage message) {
        UUID messageId = UUID.randomUUID();
        String roomId = message.getRoomId();
        OffsetDateTime createdAt = parseTimestampOrNow(message.getTimestamp());

        if (roomId == null || roomId.isBlank()) {
            log.error("❌ Cannot save message: roomId is null or blank");
            throw new IllegalArgumentException("roomId is required");
        }
        String imageUrlJson = null;
        if (message.getImages() != null && !message.getImages().isEmpty()) {
            try {
                imageUrlJson = objectMapper.writeValueAsString(message.getImages());
                log.info("✅ Serialized {} images to JSON", message.getImages().size());
            } catch (JsonProcessingException e) {
                log.error("❌ Failed to serialize images: {}", e.getMessage(), e);
            }
        }

        try {
            ctx.insertInto(CHAT_MESSAGE)
                    .set(CHAT_MESSAGE.MESSAGE_ID, messageId)
                    .set(CHAT_MESSAGE.ROOM_ID, roomId)
                    .set(CHAT_MESSAGE.SENDER_ID, message.getUserId())
                    .set(CHAT_MESSAGE.SENDER, message.getSender())
                    .set(CHAT_MESSAGE.SENDER_TYPE, message.getSenderType())
                    .set(CHAT_MESSAGE.MSG_TYPE, message.getMsgType() != null ? message.getMsgType() : inferMsgType(message))
                    .set(CHAT_MESSAGE.CONTENT, message.getContent())
                    .set(CHAT_MESSAGE.IMAGE_URL, imageUrlJson)
                    .set(CHAT_MESSAGE.EMOJI, message.getEmoji())
                    .set(CHAT_MESSAGE.CREATED_AT, createdAt)
                    .set(CHAT_MESSAGE.IS_READ, false)
                    .execute();

            log.info("✅ Message saved: ID={}, Room={}, Sender={}, SenderType={}, HasImages={}",
                    messageId, roomId, message.getSender(), message.getSenderType(), imageUrlJson != null);
            updateRoomLastMessage(roomId, message.getContent(), createdAt, message.getSenderType());
        } catch (Exception e) {
            log.error("❌ Failed to insert message: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to save message", e);
        }
    }
    public List<ChatMessage> getMessagesByRoom(String roomId, int limit) {
        if (roomId == null || roomId.isBlank()) {
            log.warn("⚠️ getMessagesByRoom called with null/blank roomId");
            return Collections.emptyList();
        }
        try {
            var records = ctx.selectFrom(CHAT_MESSAGE)
                    .where(CHAT_MESSAGE.ROOM_ID.eq(roomId))
                    .orderBy(CHAT_MESSAGE.CREATED_AT.asc())
                    .limit(limit)
                    .fetch();

            List<ChatMessage> messages = records.stream()
                    .map(rec -> {
                        List<ChatMessage.ImageMeta> imagesList = null;
                        if (rec.getImageUrl() != null && !rec.getImageUrl().isBlank()) {
                            try {
                                imagesList = objectMapper.readValue(
                                        rec.getImageUrl(),
                                        new TypeReference<List<ChatMessage.ImageMeta>>() {}
                                );
                            } catch (JsonProcessingException e) {
                                log.error("❌ Failed to parse images JSON: {}", e.getMessage());
                            }
                        }
                        return ChatMessage.builder()
                                .roomId(rec.getRoomId())
                                .userId(rec.getSenderId())
                                .sender(rec.getSender())
                                .senderType(rec.getSenderType())
                                .msgType(rec.getMsgType())
                                .content(rec.getContent())
                                .images(imagesList)
                                .emoji(rec.getEmoji())
                                .timestamp(rec.getCreatedAt() != null ? rec.getCreatedAt().toString() : null)
                                .isRead(rec.getIsRead())
                                .build();
                    })
                    .collect(Collectors.toList());
            log.info("✅ Found {} messages for room {}", messages.size(), roomId);
            return messages;
        } catch (Exception e) {
            log.error("❌ Error getting messages for room {}: {}", roomId, e.getMessage(), e);
            return Collections.emptyList();
        }
    }
    private void updateRoomLastMessage(String roomId, String content, OffsetDateTime timestamp, String senderType) {
        try {
            String lastMsg = content != null && !content.isBlank() ? content : "[Image]";

            if (lastMsg.length() > 255) {
                lastMsg = lastMsg.substring(0, 252) + "...";
            }

            if ("USER".equals(senderType)) {
                ctx.update(CHAT_ROOM)
                        .set(CHAT_ROOM.LAST_MESSAGE, lastMsg)
                        .set(CHAT_ROOM.LAST_MESSAGE_AT, timestamp)
                        .set(CHAT_ROOM.UNREAD_COUNT, CHAT_ROOM.UNREAD_COUNT.plus(1))
                        .where(CHAT_ROOM.ROOM_ID.eq(roomId))
                        .execute();
                log.debug("✅ Updated room {} - unread increased", roomId);
            } else {
                ctx.update(CHAT_ROOM)
                        .set(CHAT_ROOM.LAST_MESSAGE, lastMsg)
                        .set(CHAT_ROOM.LAST_MESSAGE_AT, timestamp)
                        .where(CHAT_ROOM.ROOM_ID.eq(roomId))
                        .execute();
                log.debug("✅ Updated room {} - unread unchanged", roomId);
            }
        } catch (Exception e) {
            log.error("❌ Failed to update room last_message: {}", e.getMessage(), e);
        }
    }
    public void markRoomAsRead(String roomId) {
        if (roomId == null || roomId.isBlank()) return;

        try {
            int updated = ctx.update(CHAT_ROOM)
                    .set(CHAT_ROOM.UNREAD_COUNT, 0)
                    .where(CHAT_ROOM.ROOM_ID.eq(roomId))
                    .execute();
            log.info("✅ Marked room {} as read (updated {} rows)", roomId, updated);
        } catch (Exception e) {
            log.error("❌ Failed to mark room as read: {}", e.getMessage(), e);
        }
    }
    public List<ChatMessage.RoomInfo> getAdminRooms(String adminId) {
        if (adminId == null || adminId.isBlank()) {
            log.warn("⚠️ getAdminRooms called with null/blank adminId");
            return Collections.emptyList();
        }
        try {
            var records = ctx.select(
                            CHAT_ROOM.ROOM_ID,
                            CHAT_ROOM.USER_ID,
                            CHAT_ROOM.USER_NAME,
                            CHAT_ROOM.LAST_MESSAGE,
                            CHAT_ROOM.LAST_MESSAGE_AT,
                            CHAT_ROOM.UNREAD_COUNT
                    )
                    .from(CHAT_ROOM)
                    .where(CHAT_ROOM.ADMIN_ID.eq(adminId))
                    .orderBy(CHAT_ROOM.LAST_MESSAGE_AT.desc().nullsLast())
                    .fetch();
            List<ChatMessage.RoomInfo> rooms = new ArrayList<>();
            for (var r : records) {
                ChatMessage.RoomInfo room = ChatMessage.RoomInfo.builder()
                        .roomId(r.value1())
                        .userId(r.value2())
                        .userName(r.value3())
                        .lastMessage(r.value4() != null ? r.value4() : "No messages yet")
                        .timestamp(r.value5() != null ? r.value5().toString() : null)
                        .unreadCount(r.value6() != null ? r.value6() : 0)
                        .build();
                rooms.add(room);
            }
            log.info("✅ Found {} rooms for admin {}", rooms.size(), adminId);
            return rooms;
        } catch (Exception e) {
            log.error("❌ Error getting admin rooms: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }
    public String ensureRoomExists(String userId, String userName, String adminId) {
        String roomId = "room_" + userId + "_" + adminId;
        if (userId == null || adminId == null) {
            log.error("❌ Cannot create room: userId or adminId is null");
            return roomId;
        }
        try {
            int inserted = ctx.insertInto(CHAT_ROOM)
                    .set(CHAT_ROOM.ROOM_ID, roomId)
                    .set(CHAT_ROOM.USER_ID, userId)
                    .set(CHAT_ROOM.USER_NAME, userName != null ? userName : "User")
                    .set(CHAT_ROOM.ADMIN_ID, adminId)
                    .set(CHAT_ROOM.UNREAD_COUNT, 0)
                    .set(CHAT_ROOM.CREATED_AT, OffsetDateTime.now())
                    .onConflict(CHAT_ROOM.ROOM_ID)
                    .doNothing()
                    .execute();
            if (inserted > 0) {
                log.info("✅ New room created: {} for user {} ({})", roomId, userName, userId);
            } else {
                log.debug("ℹ️ Room already exists: {}", roomId);
            }
            return roomId;
        } catch (Exception e) {
            log.error("❌ Error ensuring room exists: {}", e.getMessage(), e);
            return roomId;
        }
    }
    private String inferMsgType(ChatMessage m) {
        if (m.getImages() != null && !m.getImages().isEmpty()) return "IMAGE";
        if (m.getEmoji() != null && !m.getEmoji().isBlank()) return "EMOJI";
        if (m.getContent() != null && !m.getContent().isBlank()) return "TEXT";
        return "SYSTEM";
    }
    private OffsetDateTime parseTimestampOrNow(String iso) {
        if (iso == null || iso.isBlank()) {
            return OffsetDateTime.now();
        }
        try {
            return OffsetDateTime.parse(iso);
        } catch (DateTimeParseException e) {
            log.warn("⚠️ Invalid timestamp format: {}, using now", iso);
            return OffsetDateTime.now();
        }
    }
}