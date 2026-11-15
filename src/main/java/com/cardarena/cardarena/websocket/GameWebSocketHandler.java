
package com.cardarena.cardarena.websocket;

import com.cardarena.cardarena.model.GameMessage;
import com.cardarena.cardarena.model.Player;
import com.cardarena.cardarena.model.Room;
import com.cardarena.cardarena.service.RoomService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@Component
public class GameWebSocketHandler extends TextWebSocketHandler {

    private final RoomService roomService;
    private final ObjectMapper objectMapper;
    private final WebSocketSessionManager sessionManager;

    public GameWebSocketHandler(
            RoomService roomService,
            ObjectMapper objectMapper,
            WebSocketSessionManager sessionManager) {

        this.roomService = roomService;
        this.objectMapper = objectMapper;
        this.sessionManager = sessionManager;
    }

    // =====================================================
    // RECEIVE MESSAGE
    // =====================================================

    @Override
    protected void handleTextMessage(
            WebSocketSession session,
            TextMessage message) throws Exception {

        System.out.println("========== RECEIVED MESSAGE ==========");
        System.out.println("Session ID: " + session.getId());
        System.out.println("Message: " + message.getPayload());

        GameMessage gameMessage;

        try {
            gameMessage = objectMapper.readValue(
                    message.getPayload(),
                    GameMessage.class
            );
        } catch (Exception e) {
            sendError(session, "Dữ liệu tin nhắn không hợp lệ!");
            return;
        }

        String type = gameMessage.getType();

        if (type == null || type.isBlank()) {
            sendError(session, "Thiếu loại tin nhắn!");
            return;
        }

        JsonNode json = objectMapper.valueToTree(gameMessage);

        switch (type) {

            case "JOIN_ROOM":
                handleJoinRoom(session, json);
                break;

            case "CHAT":
                handleChat(session, json);
                break;

            case "LEAVE_ROOM":
                handleLeaveRoom(session);
                break;

            case "PLAYER_READY":
                handlePlayerReady(session, json);
                break;

            case "START_GAME":
                handleStartGame(session);
                break;

            default:
                sendError(session, "Loại tin nhắn không hợp lệ!");
                break;
        }
    }

    // =====================================================
    // JOIN ROOM
    // =====================================================

    private void handleJoinRoom(
            WebSocketSession session,
            JsonNode json) throws Exception {

        String roomCode = json.path("roomCode").asText();
        String playerId = json.path("playerId").asText();

        if (roomCode.isBlank() || playerId.isBlank()) {
            sendError(session, "Thiếu roomCode hoặc playerId!");
            return;
        }

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            sendError(session, "Không tìm thấy phòng!");
            return;
        }

        Player player = room.getPlayers()
                .stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .findFirst()
                .orElse(null);

        if (player == null) {
            sendError(session, "Người chơi không thuộc phòng này!");
            return;
        }

        if (!player.isActive()) {
            sendError(session, "Bạn đã rời trận đấu này!");
            return;
        }

        WebSocketSession oldSession =
                sessionManager.getPlayerSession(roomCode, playerId);

        leaveCurrentRoom(session);

        session.getAttributes().put("roomCode", roomCode);
        session.getAttributes().put("playerId", playerId);
        session.getAttributes().put("username", player.getUsername());

        sessionManager.addSession(roomCode, playerId, session);

        if (oldSession != null
                && oldSession != session
                && oldSession.isOpen()) {

            try {
                oldSession.close();
            } catch (IOException e) {
                System.out.println(
                        "Không thể đóng session cũ: " + e.getMessage()
                );
            }
        }

        roomService.setPlayerConnected(
                room.getRoomId(),
                playerId,
                true
        );

        sendMessage(session, Map.of(
                "type", "JOINED_ROOM",
                "roomCode", roomCode,
                "playerId", playerId,
                "username", player.getUsername()
        ));

        broadcast(roomCode, Map.of(
                "type", "PLAYER_JOINED",
                "roomCode", roomCode,
                "playerId", playerId,
                "username", player.getUsername()
        ));

        broadcastRoomState(room);

        System.out.println(
                "Player joined: " + player.getUsername()
                        + " - Room: " + roomCode
        );
    }

    // =====================================================
    // VALIDATE SESSION
    // =====================================================

    private Player getActiveSessionPlayer(
            WebSocketSession session) {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);

        if (roomCode == null || playerId == null) {
            return null;
        }

        if (sessionManager.getPlayerSession(roomCode, playerId) != session) {
            return null;
        }

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            return null;
        }

        return room.getPlayers()
                .stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .filter(Player::isActive)
                .findFirst()
                .orElse(null);
    }

    // =====================================================
    // CHAT
    // =====================================================

    private void handleChat(
            WebSocketSession session,
            JsonNode json) throws Exception {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);
        String username = getUsername(session);

        if (roomCode == null || playerId == null) {
            sendError(session, "Bạn chưa tham gia phòng!");
            return;
        }

        Player player = getActiveSessionPlayer(session);

        if (player == null) {
            sendError(session, "Bạn không còn quyền tham gia phòng!");
            return;
        }

        String content = json.path("content").asText();

        if (content.isBlank()) {
            sendError(session, "Tin nhắn không được để trống!");
            return;
        }

        broadcast(roomCode, Map.of(
                "type", "CHAT",
                "roomCode", roomCode,
                "playerId", playerId,
                "username", username == null ? "" : username,
                "content", content
        ));
    }

    // =====================================================
    // LEAVE ROOM
    // =====================================================

    private void handleLeaveRoom(WebSocketSession session)
            throws Exception {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);
        String username = getUsername(session);

        if (roomCode == null || playerId == null) {
            sendError(session, "Bạn chưa tham gia phòng!");
            return;
        }

        Player player = getActiveSessionPlayer(session);

        if (player == null) {
            sendError(session, "Kết nối không còn hợp lệ!");
            return;
        }

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            sendError(session, "Không tìm thấy phòng!");
            return;
        }

        roomService.leaveRoom(room.getRoomId(), playerId);

        sendMessage(session, Map.of(
                "type", "LEFT_ROOM",
                "roomCode", roomCode
        ));

        leaveCurrentRoom(session);

        broadcast(roomCode, Map.of(
                "type", "PLAYER_LEFT",
                "roomCode", roomCode,
                "playerId", playerId,
                "username", username == null ? "" : username
        ));

        Room updatedRoom = roomService.findRoomByCode(roomCode);

        if (updatedRoom != null) {
            broadcastRoomState(updatedRoom);
        }

        System.out.println(
                "Player left: " + username + " - Room: " + roomCode
        );
    }

    // =====================================================
    // PLAYER READY
    // =====================================================

    private void handlePlayerReady(
            WebSocketSession session,
            JsonNode json) throws Exception {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);

        if (roomCode == null || playerId == null) {
            sendError(session, "Bạn chưa tham gia phòng!");
            return;
        }

        Player player = getActiveSessionPlayer(session);

        if (player == null) {
            sendError(session, "Bạn không còn quyền tham gia phòng!");
            return;
        }

        boolean ready = json.path("ready").asBoolean();

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            sendError(session, "Không tìm thấy phòng!");
            return;
        }

        roomService.setPlayerReady(
                room.getRoomId(),
                playerId,
                ready
        );

        broadcast(roomCode, Map.of(
                "type", "PLAYER_READY",
                "roomCode", roomCode,
                "playerId", playerId,
                "ready", ready
        ));

        broadcastRoomState(room);
    }

    // =====================================================
    // START GAME
    // =====================================================

    private void handleStartGame(WebSocketSession session)
            throws Exception {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);

        if (roomCode == null || playerId == null) {
            sendError(session, "Bạn chưa tham gia phòng!");
            return;
        }

        Player player = getActiveSessionPlayer(session);

        if (player == null) {
            sendError(session, "Bạn không còn quyền tham gia phòng!");
            return;
        }

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            sendError(session, "Không tìm thấy phòng!");
            return;
        }

        try {
            roomService.startGame(room.getRoomId(), playerId);

            broadcast(roomCode, Map.of(
                    "type", "GAME_STARTED",
                    "roomCode", roomCode
            ));

            broadcastRoomState(room);

        } catch (Exception e) {
            sendError(session, e.getMessage());
        }
    }

    // =====================================================
    // CONNECTION CLOSED
    // =====================================================

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status) throws Exception {

        System.out.println("========== AFTER CONNECTION CLOSED ==========");
        System.out.println("Session ID: " + session.getId());
        System.out.println("Close Status: " + status);

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);
        String username = getUsername(session);

        if (roomCode == null || playerId == null) {
            leaveCurrentRoom(session);
            return;
        }

        WebSocketSession currentSession =
                sessionManager.getPlayerSession(roomCode, playerId);

        if (currentSession != session) {

            System.out.println(
                    "Bo qua WebSocket cu: " + session.getId()
            );

            sessionManager.removeSession(
                    roomCode,
                    playerId,
                    session
            );

            clearSessionAttributes(session);
            return;
        }

        Room room = roomService.findRoomByCode(roomCode);

        Player player = null;

        if (room != null) {
            player = room.getPlayers()
                    .stream()
                    .filter(p -> p.getPlayerId().equals(playerId))
                    .findFirst()
                    .orElse(null);
        }

        boolean active = player != null && player.isActive();

        leaveCurrentRoom(session);

        if (room != null && active) {

            roomService.setPlayerConnected(
                    room.getRoomId(),
                    playerId,
                    false
            );

            System.out.println(
                    "Player disconnected: " + username
                            + " - Room: " + roomCode
            );

            broadcast(roomCode, Map.of(
                    "type", "PLAYER_DISCONNECTED",
                    "roomCode", roomCode,
                    "playerId", playerId,
                    "username", username == null ? "" : username
            ));

            broadcastRoomState(room);
        }

        System.out.println(
                "WebSocket disconnected: " + session.getId()
                        + " - " + status
        );
    }

    // =====================================================
    // TRANSPORT ERROR
    // =====================================================

    @Override
    public void handleTransportError(
            WebSocketSession session,
            Throwable exception) throws Exception {

        System.out.println(
                "========== WEBSOCKET TRANSPORT ERROR =========="
        );

        System.out.println("Session ID: " + session.getId());
        System.out.println("Error: " + exception.getMessage());

        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    // =====================================================
    // BROADCAST
    // =====================================================

    private void broadcast(
            String roomCode,
            Object message) throws Exception {

        Set<WebSocketSession> sessions =
                sessionManager.getRoomSessions(roomCode);

        if (sessions.isEmpty()) {
            System.out.println(
                    "Khong co session nao trong phong: " + roomCode
            );
            return;
        }

        String payload = objectMapper.writeValueAsString(message);

        System.out.println("========== BROADCAST ==========");
        System.out.println("Room: " + roomCode);
        System.out.println("Sessions: " + sessions.size());
        System.out.println("Payload: " + payload);

        for (WebSocketSession ws : sessions) {

            if (ws == null || !ws.isOpen()) {
                continue;
            }

            try {
                synchronized (ws) {
                    if (ws.isOpen()) {
                        ws.sendMessage(new TextMessage(payload));
                    }
                }

            } catch (IOException | IllegalStateException e) {

                System.out.println(
                        "Loi gui tin nhan toi session "
                                + ws.getId() + ": " + e.getMessage()
                );
            }
        }
    }

    // =====================================================
    // ROOM STATE
    // =====================================================

    private void broadcastRoomState(Room room) throws Exception {

        broadcast(room.getRoomCode(), Map.of(
                "type", "ROOM_STATE",
                "roomCode", room.getRoomCode(),
                "roomName", room.getRoomName(),
                "status", room.getStatus(),
                "playerCount", room.getPlayers().size(),
                "maxPlayers", room.getMaxPlayers(),
                "players", room.getPlayers()
        ));
    }

    // =====================================================
    // SEND MESSAGE
    // =====================================================

    private void sendMessage(
            WebSocketSession session,
            Object message) throws Exception {

        if (session == null || !session.isOpen()) {
            return;
        }

        String payload = objectMapper.writeValueAsString(message);

        synchronized (session) {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(payload));
            }
        }
    }

    // =====================================================
    // SEND ERROR
    // =====================================================

    private void sendError(
            WebSocketSession session,
            String message) throws Exception {

        sendMessage(session, Map.of(
                "type", "ERROR",
                "message", message == null
                        ? "Có lỗi xảy ra!"
                        : message
        ));
    }

    // =====================================================
    // REMOVE SESSION FROM ROOM
    // =====================================================

    private void leaveCurrentRoom(WebSocketSession session) {

        String roomCode = getRoomCode(session);
        String playerId = getPlayerId(session);

        if (roomCode == null || playerId == null) {
            return;
        }

        sessionManager.removeSession(
                roomCode,
                playerId,
                session
        );

        clearSessionAttributes(session);
    }

    private void clearSessionAttributes(WebSocketSession session) {
        session.getAttributes().remove("roomCode");
        session.getAttributes().remove("playerId");
        session.getAttributes().remove("username");
    }

    // =====================================================
    // GET SESSION ATTRIBUTES
    // =====================================================

    private String getRoomCode(WebSocketSession session) {
        return (String) session.getAttributes().get("roomCode");
    }

    private String getPlayerId(WebSocketSession session) {
        return (String) session.getAttributes().get("playerId");
    }

    private String getUsername(WebSocketSession session) {
        return (String) session.getAttributes().get("username");
    }
}
