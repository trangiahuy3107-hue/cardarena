package com.cardarena.cardarena.game;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

/**
 * Quản lý các ván UNO đang chạy, mỗi phòng một ván (khoá theo roomCode hoặc roomId, tuỳ nhóm chọn,
 * miễn dùng thống nhất). Các hàm ném GameRuleException khi sai luật, handler WebSocket bắt lại
 * và gửi message ERROR cho người chơi.
 */
@Service
public class GameService {

    private final Map<String, GameState> games = new ConcurrentHashMap<>();

    /** Bắt đầu ván mới cho phòng (gọi khi START_GAME hợp lệ). Ghi đè ván cũ nếu có. */
    public GameState startGame(String roomKey, List<String> playerIds) {
        GameState game = new GameState(playerIds);
        games.put(roomKey, game);
        return game;
    }

    public void playCard(String roomKey, String playerId, int cardId, CardColor color, boolean calledUno) {
        get(roomKey).playCard(playerId, cardId, color, calledUno);
    }

    public void drawCard(String roomKey, String playerId) {
        get(roomKey).drawCard(playerId);
    }

    public void passTurn(String roomKey, String playerId) {
        get(roomKey).passTurn(playerId);
    }

    public void removePlayer(String roomKey, String playerId) {
        GameState game = games.get(roomKey);
        if (game != null) {
            game.removePlayer(playerId);
        }
    }

    public GameView getView(String roomKey, String playerId) {
        return get(roomKey).viewFor(playerId);
    }

    public boolean hasGame(String roomKey) {
        return games.containsKey(roomKey);
    }

    public String getCurrentPlayerId(String roomKey) {
        return get(roomKey).getCurrentPlayerId();
    }

    public boolean isFinished(String roomKey) {
        return get(roomKey).isFinished();
    }

    /** Xoá ván khi phòng đóng hoặc cần chơi lại. */
    public void endGame(String roomKey) {
        games.remove(roomKey);
    }

    private GameState get(String roomKey) {
        GameState game = games.get(roomKey);
        if (game == null) {
            throw new GameRuleException("Phòng này chưa có ván chơi nào!");
        }
        return game;
    }
}
