package com.cardarena.cardarena.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GameStateTest {

    @Test
    void rejectsInvalidPlayerCount() {
        assertThrows(GameRuleException.class, () -> new GameState(List.of("A")));
        assertThrows(GameRuleException.class,
                () -> new GameState(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11")));
    }

    @Test
    void playerOutOfTurnIsRejected() {
        GameState game = new GameState(List.of("A", "B", "C"));
        String current = game.viewFor("A").currentPlayerId();
        String other = List.of("A", "B", "C").stream().filter(p -> !p.equals(current)).findFirst().orElseThrow();
        assertThrows(GameRuleException.class, () -> game.drawCard(other));
    }

    @Test
    void cannotPassWithoutDrawing() {
        GameState game = new GameState(List.of("A", "B"));
        String current = game.viewFor("A").currentPlayerId();
        assertThrows(GameRuleException.class, () -> game.passTurn(current));
    }

    /** Mô phỏng nhiều ván ngẫu nhiên với 2-4 người: luôn phải kết thúc và có người thắng hết bài. */
    @Test
    void randomGamesAlwaysFinish() {
        Random rnd = new Random(7);
        for (int players = 2; players <= 4; players++) {
            for (int g = 0; g < 50; g++) {
                List<String> ids = List.of("P1", "P2", "P3", "P4").subList(0, players);
                GameState game = new GameState(ids);
                int steps = 0;
                while (!game.isFinished() && steps++ < 20000) {
                    String cur = game.viewFor(ids.get(0)).currentPlayerId();
                    GameView v = game.viewFor(cur);
                    if (!v.playableCardIds().isEmpty()) {
                        int id = v.playableCardIds().get(rnd.nextInt(v.playableCardIds().size()));
                        CardColor color = CardColor.values()[rnd.nextInt(4)];
                        game.playCard(cur, id, color, true);
                    } else if (v.canPass()) {
                        game.passTurn(cur);
                    } else {
                        game.drawCard(cur);
                    }
                }
                assertTrue(game.isFinished(), "Ván không kết thúc");
                String winner = game.getWinnerId();
                assertNotNull(winner);
                assertEquals(0, game.viewFor(winner).handCounts().get(winner));
            }
        }
    }

    @Test
    void leavingPlayerLeavesLastOneAsWinner() {
        GameState game = new GameState(List.of("A", "B"));
        game.removePlayer("A");
        assertTrue(game.isFinished());
        assertEquals("B", game.getWinnerId());
    }
}
