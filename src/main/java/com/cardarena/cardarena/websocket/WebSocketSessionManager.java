
package com.cardarena.cardarena.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketSessionManager {

    // Danh sách session theo mã phòng
    private final Map<String, Set<WebSocketSession>> roomSessions =
            new ConcurrentHashMap<>();

    // Session hiện tại của từng người chơi trong từng phòng
    private final Map<String, WebSocketSession> playerSessions =
            new ConcurrentHashMap<>();

    // Tạo khóa định danh session
    private String createKey(String roomCode, String playerId) {
        return roomCode + ":" + playerId;
    }

    // Thêm session vào phòng
    public void addSession(
            String roomCode,
            String playerId,
            WebSocketSession session) {

        String key = createKey(roomCode, playerId);

        playerSessions.put(key, session);

        roomSessions.computeIfAbsent(
                roomCode,
                ignored -> ConcurrentHashMap.newKeySet()
        ).add(session);
    }

    // Lấy session hiện tại của người chơi
    public WebSocketSession getPlayerSession(
            String roomCode,
            String playerId) {

        return playerSessions.get(createKey(roomCode, playerId));
    }

    // Kiểm tra session có phải session hiện tại không
    public boolean isCurrentSession(
            String roomCode,
            String playerId,
            WebSocketSession session) {

        return playerSessions.remove(
                createKey(roomCode, playerId),
                session
        );
    }

    // Xóa session khỏi phòng
    public void removeSession(
            String roomCode,
            String playerId,
            WebSocketSession session) {

        if (roomCode == null || playerId == null || session == null) {
            return;
        }

        String key = createKey(roomCode, playerId);

        playerSessions.remove(key, session);

        Set<WebSocketSession> sessions = roomSessions.get(roomCode);

        if (sessions != null) {
            sessions.remove(session);

            if (sessions.isEmpty()) {
                roomSessions.remove(roomCode, sessions);
            }
        }
    }

    // Lấy danh sách session của phòng
    public Set<WebSocketSession> getRoomSessions(String roomCode) {

        return roomSessions.getOrDefault(
                roomCode,
                Set.of()
        );
    }

    // Xóa session đã đóng
    public void removeClosedSessions(String roomCode) {

        Set<WebSocketSession> sessions = roomSessions.get(roomCode);

        if (sessions == null) {
            return;
        }

        sessions.removeIf(session ->
                session == null || !session.isOpen()
        );

        if (sessions.isEmpty()) {
            roomSessions.remove(roomCode, sessions);
        }
    }

    // Lấy số lượng session trong phòng
    public int getSessionCount(String roomCode) {

        Set<WebSocketSession> sessions = roomSessions.get(roomCode);

        if (sessions == null) {
            return 0;
        }

        return sessions.size();
    }
}
