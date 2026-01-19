package com.tinphatshopBe.chatservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessage {

    public enum MessageType {
        CHAT_MESSAGE,
        TYPING,
        SUBSCRIBE,
        UNSUBSCRIBE,
        USER_JOINED,
        USER_LEFT,
        ROOM_LIST,
        MESSAGE_HISTORY,
        ERROR
    }

    private MessageType type;
    private String userId;
    private String sender;
    private String senderType;
    private String roomId;
    private String content;
    private String msgType;
    private String emoji;
    private String timestamp;
    private Boolean isRead;

    private List<ImageMeta> images;
    private List<RoomInfo> rooms;
    private List<ChatMessage> messageHistory;

    public void setCurrentTimestamp() {
        if (this.timestamp == null || this.timestamp.isBlank()) {
            this.timestamp = Instant.now().toString();
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ImageMeta {
        private String url;
        private String secure_url;
        private String public_id;
        private Integer width;
        private Integer height;
        private String format;
        private Long bytes;
        private String resource_type;
        private String created_at;
        private String etag;
        private String signature;
        private String type;
        private String version;
        private String asset_id;
        private String version_id;
        private String placeholder;
        private String original_filename;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class RoomInfo {
        private String roomId;
        private String userId;
        private String userName;
        private String lastMessage;
        private String timestamp;
        private Integer unreadCount;
    }
}