package com.tinphatshopBe.chatservice.repository;

import com.tinphatshopBe.chatservice.entity.ChatMessage;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.jooq.impl.DSL.*;

@Repository
public class ChatMessageRepositoryJooq {

    private final DSLContext ctx;

    private static final String TABLE_CHAT_MESSAGE = "chat_message";
    private static final String F_MESSAGE_ID = "message_id";
    private static final String F_ROOM_ID = "room_id";
    private static final String F_SENDER_ID = "sender_id";
    private static final String F_SENDER = "sender";
    private static final String F_SENDER_TYPE = "sender_type";
    private static final String F_MSG_TYPE = "msg_type";
    private static final String F_CONTENT = "content";
    private static final String F_IMAGE_URL = "image_url";
    private static final String F_EMOJI = "emoji";
    private static final String F_CREATED_AT = "created_at";

    public ChatMessageRepositoryJooq(DSLContext ctx) {
        this.ctx = ctx;
    }

    public UUID save(ChatMessage message, String imageUrlJson, UUID roomId) {
        UUID messageId = UUID.randomUUID();
        LocalDateTime createdAt = LocalDateTime.now();

        Record record = ctx.insertInto(table(TABLE_CHAT_MESSAGE))
                .set(field(F_MESSAGE_ID, UUID.class), messageId)
                .set(field(F_ROOM_ID, UUID.class), roomId)
                .set(field(F_SENDER_ID, String.class), message.getUserId())
                .set(field(F_SENDER, String.class), message.getSender())
                .set(field(F_SENDER_TYPE, String.class), message.getSenderType())
                .set(field(F_MSG_TYPE, String.class), message.getMsgType())
                .set(field(F_CONTENT, String.class), message.getContent())
                .set(field(F_IMAGE_URL, String.class), imageUrlJson)
                .set(field(F_EMOJI, String.class), message.getEmoji())
                .set(field(F_CREATED_AT, LocalDateTime.class), createdAt)
                .returning(field(F_MESSAGE_ID, UUID.class))
                .fetchOne();

        return record != null ? record.get(field(F_MESSAGE_ID, UUID.class)) : messageId;
    }
}