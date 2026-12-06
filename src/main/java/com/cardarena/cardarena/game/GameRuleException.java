package com.cardarena.cardarena.game;

/** Ném ra khi người chơi làm sai luật (không đến lượt, đánh lá không hợp lệ...). Message gửi thẳng cho client. */
public class GameRuleException extends RuntimeException {
    public GameRuleException(String message) {
        super(message);
    }
}
