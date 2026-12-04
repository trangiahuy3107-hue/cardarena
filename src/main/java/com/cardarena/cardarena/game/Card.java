package com.cardarena.cardarena.game;

/**
 * Một lá bài UNO.
 *
 * @param id     mã duy nhất của lá (0-107), client gửi id này khi đánh bài
 * @param color  màu lá bài (WILD nếu là lá đổi màu)
 * @param type   loại lá
 * @param number số trên lá (0-9) nếu type = NUMBER, ngược lại null
 */
public record Card(int id, CardColor color, CardType type, Integer number) {

    public boolean isWild() {
        return type == CardType.WILD || type == CardType.WILD_DRAW_FOUR;
    }

    @Override
    public String toString() {
        return switch (type) {
            case NUMBER -> color + " " + number;
            default -> color + " " + type;
        };
    }
}
