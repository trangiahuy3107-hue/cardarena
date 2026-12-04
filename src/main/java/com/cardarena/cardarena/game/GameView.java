package com.cardarena.cardarena.game;

import java.util.List;
import java.util.Map;

/**
 * Ảnh chụp trạng thái ván bài dành riêng cho MỘT người chơi (gửi qua WebSocket, đặt vào GameMessage.data).
 * Chỉ chứa bài của chính người đó, người khác chỉ thấy số lá.
 */
public record GameView(
        String status,                 // PLAYING / FINISHED
        Card topCard,                  // lá trên cùng chồng bỏ
        CardColor currentColor,        // màu đang áp dụng (quan trọng khi lá trên cùng là Wild)
        String currentPlayerId,        // người đang đến lượt (null nếu đã kết thúc)
        boolean clockwise,             // chiều chơi
        int drawPileSize,              // số lá còn trong chồng rút
        Map<String, Integer> handCounts, // số lá của từng người (theo thứ tự lượt)
        List<Card> yourHand,           // bài trên tay của người nhận
        List<Integer> playableCardIds, // id các lá người nhận được phép đánh ngay lúc này
        boolean canPass,               // true nếu vừa rút bài và được bỏ lượt
        String winnerId,               // người thắng (null nếu chưa kết thúc)
        String lastEvent               // mô tả sự kiện gần nhất, để hiện thông báo
) {
}
