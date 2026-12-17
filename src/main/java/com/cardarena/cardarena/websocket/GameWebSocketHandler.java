
package com.cardarena.cardarena.websocket;

import com.cardarena.cardarena.game.CardColor;
import com.cardarena.cardarena.game.GameRuleException;
import com.cardarena.cardarena.game.GameService;
import com.cardarena.cardarena.model.GameMessage;
import com.cardarena.cardarena.model.Player;
import com.cardarena.cardarena.model.Room;
import com.cardarena.cardarena.model.RoomStatus;
import com.cardarena.cardarena.service.RoomService;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Component
public class GameWebSocketHandler extends TextWebSocketHandler {

    private final RoomService roomService;
    private final ObjectMapper objectMapper;
    private final WebSocketSessionManager sessionManager;
    private final GameService gameService;

    private static final long TURN_TIME_SECONDS = 30;

    private final ScheduledExecutorService timerExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "cardarena-turn-timer");
                thread.setDaemon(true);
                return thread;
            });

    private final Map<String, TimerState> turnTimers =
            new ConcurrentHashMap<>();

    private static class TimerState {
        private final String playerId;
        private final long deadline;
        private ScheduledFuture<?> future;

        private TimerState(String playerId, long deadline) {
            this.playerId = playerId;
            this.deadline = deadline;
        }
    }

    public GameWebSocketHandler(
            RoomService roomService,
            ObjectMapper objectMapper,
            WebSocketSessionManager sessionManager,
            GameService gameService) {

        this.roomService = roomService;
        this.objectMapper = objectMapper;
        this.sessionManager = sessionManager;
        this.gameService = gameService;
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
            gameMessage = objectMapper
                    .readerFor(GameMessage.class)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(message.getPayload());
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
        JsonNode raw = objectMapper.readTree(message.getPayload());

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

            case "RESET_GAME":
                handleResetGame(session);
                break;

            case "PLAY_CARD":
            case "DRAW_CARD":
            case "PASS_TURN":
                handleGameAction(session, type, raw);
                break;

            case "GET_GAME_STATE":
                handleGetGameState(session);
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

        if (gameService.hasGame(room.getRoomCode())) {
            sendMessage(session, buildGameStateMessage(room, playerId));
            sendTurnTimerToSession(session, room.getRoomCode());
        }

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

        boolean wasPlaying = room.getStatus() == RoomStatus.PLAYING;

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

        if (wasPlaying && gameService.hasGame(room.getRoomCode())) {
            gameService.removePlayer(room.getRoomCode(), playerId);
            afterGameAction(room);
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

            List<String> playerIds = room.getPlayers()
                    .stream()
                    .filter(Player::isActive)
                    .map(Player::getPlayerId)
                    .toList();

            gameService.startGame(room.getRoomCode(), playerIds);

            broadcast(roomCode, Map.of(
                    "type", "GAME_STARTED",
                    "roomCode", roomCode
            ));

            broadcastRoomState(room);

            sendGameState(room);
            startTurnTimer(room.getRoomCode());

        } catch (Exception e) {
            sendError(session, e.getMessage());
        }
    }

    // =====================================================
    // RESET GAME - CHƠI LẠI TRONG CÙNG PHÒNG
    // =====================================================

    private void handleResetGame(WebSocketSession session)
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
            if (room.getStatus() != RoomStatus.FINISHED) {
                throw new IllegalArgumentException(
                        "Ván đấu chưa kết thúc!"
                );
            }

            // Dừng và hủy đồng hồ lượt cũ.
            stopTurnTimer(roomCode, true);

            // Xóa dữ liệu ván UNO cũ.
            gameService.endGame(roomCode);

            // Đưa phòng về trạng thái chờ.
            Room updatedRoom = roomService.resetRoom(
                    room.getRoomId(),
                    playerId
            );

            // Thông báo reset thành công.
            broadcast(roomCode, Map.of(
                    "type", "GAME_RESET",
                    "roomCode", roomCode,
                    "message", "Ván đấu đã được đặt lại. Mọi người hãy sẵn sàng!"
            ));

            // Đồng bộ phòng cho tất cả người chơi.
            broadcastRoomState(updatedRoom);

            System.out.println(
                    "Game reset: Room " + roomCode
                            + " - Requested by " + player.getUsername()
            );

        } catch (Exception e) {
            sendError(session, e.getMessage());
        }
    }

    // =====================================================
    // GAME ACTIONS (UNO)
    // =====================================================

    private void handleGameAction(
            WebSocketSession session,
            String type,
            JsonNode raw) throws Exception {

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

        if (room.getStatus() != RoomStatus.PLAYING
                || !gameService.hasGame(room.getRoomCode())) {
            sendError(session, "Trò chơi chưa bắt đầu!");
            return;
        }

        String gameKey = room.getRoomCode();

        try {
            switch (type) {

                case "PLAY_CARD":
                    if (!raw.hasNonNull("cardId")) {
                        throw new GameRuleException("Thiếu cardId!");
                    }

                    gameService.playCard(
                            gameKey,
                            playerId,
                            raw.path("cardId").asInt(),
                            parseColor(raw.path("color").asText(null)),
                            raw.path("calledUno").asBoolean(false)
                    );
                    break;

                case "DRAW_CARD":
                    gameService.drawCard(gameKey, playerId);
                    break;

                case "PASS_TURN":
                    gameService.passTurn(gameKey, playerId);
                    break;

                default:
                    break;
            }

        } catch (GameRuleException e) {
            sendError(session, e.getMessage());
            return;
        }

        afterGameAction(room);
    }

    // =====================================================
    // GET GAME STATE
    // =====================================================

    private void handleGetGameState(WebSocketSession session)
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

        if (room == null || !gameService.hasGame(room.getRoomCode())) {
            sendError(session, "Phòng này chưa có ván chơi nào!");
            return;
        }

        sendMessage(session, buildGameStateMessage(room, playerId));
    }

    // =====================================================
    // AFTER GAME ACTION
    // =====================================================

    private void afterGameAction(Room room) throws Exception {

        String roomCode = room.getRoomCode();

        if (!gameService.hasGame(roomCode)) {
            stopTurnTimer(roomCode, true);
            return;
        }

        syncTurnTimer(roomCode);
        sendGameState(room);

        if (!gameService.isFinished(roomCode)) {
            return;
        }

        stopTurnTimer(roomCode, true);

        String anyPlayerId = room.getPlayers().stream()
                .filter(Player::isActive)
                .map(Player::getPlayerId)
                .findFirst()
                .orElseGet(() -> room.getPlayers().isEmpty()
                        ? null : room.getPlayers().get(0).getPlayerId());

        String winnerId = anyPlayerId == null
                ? null
                : gameService.getView(roomCode, anyPlayerId).winnerId();

        String winnerName = room.getPlayers().stream()
                .filter(p -> p.getPlayerId().equals(winnerId))
                .map(Player::getUsername)
                .findFirst()
                .orElse("");

        room.setStatus(RoomStatus.FINISHED);

        broadcast(roomCode, Map.of(
                "type", "GAME_FINISHED",
                "roomCode", roomCode,
                "winnerId", winnerId == null ? "" : winnerId,
                "winnerUsername", winnerName
        ));

        broadcastRoomState(room);

        gameService.endGame(roomCode);
    }

    // =====================================================
    // TURN TIMER
    // =====================================================

    private synchronized void startTurnTimer(String roomCode)
            throws Exception {

        if (!gameService.hasGame(roomCode) || gameService.isFinished(roomCode)) {
            stopTurnTimer(roomCode, true);
            return;
        }

        String playerId = gameService.getCurrentPlayerId(roomCode);

        if (playerId == null) {
            stopTurnTimer(roomCode, true);
            return;
        }

        TimerState previous = turnTimers.remove(roomCode);

        if (previous != null && previous.future != null) {
            previous.future.cancel(false);
        }

        long deadline = System.currentTimeMillis()
                + TURN_TIME_SECONDS * 1000;

        TimerState timer = new TimerState(playerId, deadline);
        turnTimers.put(roomCode, timer);

        timer.future = timerExecutor.schedule(
                () -> handleTurnTimeout(roomCode, timer),
                TURN_TIME_SECONDS,
                TimeUnit.SECONDS
        );

        broadcastTurnTimer(roomCode, playerId, deadline);
    }

    private synchronized void syncTurnTimer(String roomCode)
            throws Exception {

        if (!gameService.hasGame(roomCode) || gameService.isFinished(roomCode)) {
            stopTurnTimer(roomCode, true);
            return;
        }

        String currentPlayerId = gameService.getCurrentPlayerId(roomCode);
        TimerState timer = turnTimers.get(roomCode);

        if (timer != null && timer.playerId.equals(currentPlayerId)) {
            return;
        }

        startTurnTimer(roomCode);
    }

    private void broadcastTurnTimer(
            String roomCode,
            String playerId,
            long deadline) throws Exception {

        long remainingMs = Math.max(
                0L,
                deadline - System.currentTimeMillis()
        );

        Map<String, Object> message = new HashMap<>();
        message.put("type", "TURN_TIMER");
        message.put("roomCode", roomCode);
        message.put("currentPlayerId", playerId);
        message.put("remainingMs", remainingMs);

        broadcast(roomCode, message);
    }

    private synchronized void stopTurnTimer(
            String roomCode,
            boolean notifyClients) throws Exception {

        TimerState timer = turnTimers.remove(roomCode);

        if (timer != null && timer.future != null) {
            timer.future.cancel(false);
        }

        if (notifyClients) {
            Map<String, Object> message = new HashMap<>();
            message.put("type", "TURN_TIMER");
            message.put("roomCode", roomCode);
            message.put("currentPlayerId", null);
            message.put("remainingMs", null);

            broadcast(roomCode, message);
        }
    }

    private void sendTurnTimerToSession(
            WebSocketSession session,
            String roomCode) throws Exception {

        TimerState timer = turnTimers.get(roomCode);

        if (timer == null) {
            return;
        }

        long remainingMs = Math.max(
                0L,
                timer.deadline - System.currentTimeMillis()
        );

        Map<String, Object> message = new HashMap<>();
        message.put("type", "TURN_TIMER");
        message.put("roomCode", roomCode);
        message.put("currentPlayerId", timer.playerId);
        message.put("remainingMs", remainingMs);

        sendMessage(session, message);
    }

    private synchronized void handleTurnTimeout(
            String roomCode,
            TimerState expectedTimer) {

        try {
            if (turnTimers.get(roomCode) != expectedTimer) {
                return;
            }

            if (!gameService.hasGame(roomCode) || gameService.isFinished(roomCode)) {
                stopTurnTimer(roomCode, true);
                return;
            }

            String currentPlayerId = gameService.getCurrentPlayerId(roomCode);

            if (currentPlayerId == null
                    || !currentPlayerId.equals(expectedTimer.playerId)) {
                syncTurnTimer(roomCode);
                return;
            }

            Room room = roomService.findRoomByCode(roomCode);

            if (room == null) {
                stopTurnTimer(roomCode, false);
                return;
            }

            turnTimers.remove(roomCode);

            if (expectedTimer.future != null) {
                expectedTimer.future.cancel(false);
            }

            Player timedOutPlayer = room.getPlayers().stream()
                    .filter(p -> p.getPlayerId().equals(currentPlayerId))
                    .findFirst()
                    .orElse(null);

            String username = timedOutPlayer == null
                    ? "Người chơi"
                    : timedOutPlayer.getUsername();

            roomService.leaveRoom(room.getRoomId(), currentPlayerId);
            gameService.removePlayer(roomCode, currentPlayerId);

            Map<String, Object> timeoutMessage = new HashMap<>();
            timeoutMessage.put("type", "PLAYER_TIMEOUT");
            timeoutMessage.put("roomCode", roomCode);
            timeoutMessage.put("playerId", currentPlayerId);
            timeoutMessage.put("username", username);
            timeoutMessage.put(
                    "message",
                    username + " đã bị loại vì hết thời gian!"
            );

            broadcast(roomCode, timeoutMessage);

            Room updatedRoom = roomService.findRoomByCode(roomCode);

            if (updatedRoom != null) {
                broadcastRoomState(updatedRoom);
                afterGameAction(updatedRoom);
            }

            System.out.println(
                    "Player timeout: " + username
                            + " - Room: " + roomCode
            );

        } catch (Exception e) {
            System.err.println(
                    "Lỗi xử lý hết giờ phòng "
                            + roomCode + ": " + e.getMessage()
            );
            e.printStackTrace();
        }
    }

    // =====================================================
    // SHUTDOWN TIMER
    // =====================================================

    @PreDestroy
    public void shutdownTimer() {

        for (TimerState timer : turnTimers.values()) {
            if (timer.future != null) {
                timer.future.cancel(false);
            }
        }

        turnTimers.clear();
        timerExecutor.shutdownNow();
    }

    // =====================================================
    // SEND GAME STATE
    // =====================================================

    private void sendGameState(Room room) throws Exception {

        String roomCode = room.getRoomCode();

        if (!gameService.hasGame(roomCode)) {
            return;
        }

        for (Player p : room.getPlayers()) {

            if (!p.isActive()) {
                continue;
            }

            WebSocketSession ws =
                    sessionManager.getPlayerSession(
                            roomCode,
                            p.getPlayerId()
                    );

            if (ws == null || !ws.isOpen()) {
                continue;
            }

            sendMessage(
                    ws,
                    buildGameStateMessage(room, p.getPlayerId())
            );
        }
    }

    private Map<String, Object> buildGameStateMessage(
            Room room,
            String playerId) {

        return Map.of(
                "type", "GAME_STATE",
                "roomCode", room.getRoomCode(),
                "data", gameService.getView(room.getRoomCode(), playerId)
        );
    }

    // =====================================================
    // PARSE CARD COLOR
    // =====================================================

    private CardColor parseColor(String color) {

        if (color == null || color.isBlank()) {
            return null;
        }

        try {
            return CardColor.valueOf(color.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new GameRuleException("Màu không hợp lệ!");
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
