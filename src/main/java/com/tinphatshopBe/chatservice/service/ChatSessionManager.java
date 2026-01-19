package com.tinphatshopBe.chatservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.socket.WebSocketSession;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

@Slf4j
@Service
public class ChatSessionManager {

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    private final Map<String, String> userSessions = new ConcurrentHashMap<>();

    private final Map<String, Set<String>> roomSessions = new ConcurrentHashMap<>();

    private final Map<String, Set<String>> sessionRooms = new ConcurrentHashMap<>();

    public void addSession(String sessionId, WebSocketSession session) {
        sessions.put(sessionId, session);
        sessionRooms.put(sessionId, new CopyOnWriteArraySet<>());
        log.info("✅ Session added: {} | Total sessions: {}", sessionId, sessions.size());
    }

    public void removeSession(String sessionId) {
        sessions.remove(sessionId);

        Set<String> rooms = sessionRooms.remove(sessionId);
        if (rooms != null) {
            for (String roomId : rooms) {
                Set<String> roomSessionSet = roomSessions.get(roomId);
                if (roomSessionSet != null) {
                    roomSessionSet.remove(sessionId);
                    if (roomSessionSet.isEmpty()) {
                        roomSessions.remove(roomId);
                        log.info("🗑️ Room {} removed (no more sessions)", roomId);
                    }
                }
            }
        }
        userSessions.entrySet().removeIf(entry -> entry.getValue().equals(sessionId));
        log.info("❌ Session removed: {} | Remaining sessions: {}", sessionId, sessions.size());
        logCurrentState();
    }
    public void subscribeToRoom(String sessionId, String roomId, String userId) {
        if (roomId == null || roomId.isBlank()) {
            roomId = "default";
        }
        roomSessions.computeIfAbsent(roomId, k -> new CopyOnWriteArraySet<>()).add(sessionId);
        sessionRooms.computeIfAbsent(sessionId, k -> new CopyOnWriteArraySet<>()).add(roomId);
        if (userId != null && !userId.isBlank()) {
            String oldSession = userSessions.put(userId, sessionId);
            if (oldSession != null && !oldSession.equals(sessionId)) {
                log.info("🔄 User {} session changed: {} -> {}", userId, oldSession, sessionId);
            }
        }
        Set<String> roomSessionSet = roomSessions.get(roomId);
        log.info("✅ Session {} subscribed to room {} | userId: {} | Room size: {}",
                sessionId, roomId, userId, roomSessionSet != null ? roomSessionSet.size() : 0);
        logCurrentState();
    }
    public void unsubscribeFromRoom(String sessionId, String roomId) {
        Set<String> roomSessionSet = roomSessions.get(roomId);
        if (roomSessionSet != null) {
            roomSessionSet.remove(sessionId);
            if (roomSessionSet.isEmpty()) {
                roomSessions.remove(roomId);
            }
        }
        Set<String> rooms = sessionRooms.get(sessionId);
        if (rooms != null) {
            rooms.remove(roomId);
        }
        log.info("👋 Session {} unsubscribed from room {}", sessionId, roomId);
    }
    public boolean isSessionInRoom(String sessionId, String roomId) {
        Set<String> roomSessionSet = roomSessions.get(roomId);
        boolean result = roomSessionSet != null && roomSessionSet.contains(sessionId);
        log.debug("🔍 isSessionInRoom: session={}, room={}, result={}, roomSessions={}",
                sessionId, roomId, result, roomSessionSet);
        return result;
    }
    public String getSessionIdByUserId(String userId) {
        String sessionId = userSessions.get(userId);
        log.debug("🔍 getSessionIdByUserId: userId={}, sessionId={}", userId, sessionId);
        return sessionId;
    }
    public int getActiveSessionCount() {
        return sessions.size();
    }
    private void logCurrentState() {
        log.debug("📊 Current State:");
        log.debug("   Sessions: {}", sessions.keySet());
        log.debug("   UserSessions: {}", userSessions);
        log.debug("   RoomSessions: {}", roomSessions);
        log.debug("   SessionRooms: {}", sessionRooms);
    }
    public Set<String> getSessionsInRoom(String roomId) {
        return roomSessions.getOrDefault(roomId, new CopyOnWriteArraySet<>());
    }
    public Set<String> getRoomsOfSession(String sessionId) {
        return sessionRooms.getOrDefault(sessionId, new CopyOnWriteArraySet<>());
    }
}