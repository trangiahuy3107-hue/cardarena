package com.cardarena.cardarena.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * Một ván UNO đang diễn ra trong một phòng (2-10 người). Toàn bộ luật chơi nằm ở đây.
 * Class không phụ thuộc Spring nên test được trực tiếp.
 * Mọi hàm public đều synchronized vì nhiều WebSocket session có thể gọi cùng lúc.
 *
 * Luật áp dụng (UNO chuẩn):
 * - Chia 7 lá mỗi người, lật 1 lá làm lá đầu (nếu là Wild +4 thì trả về bộ bài, lật lại).
 * - Đánh lá cùng màu, cùng số, hoặc cùng loại (Skip/Reverse/+2). Wild đánh được bất cứ lúc nào.
 * - Wild +4 chỉ được đánh khi trên tay không còn lá nào cùng màu hiện tại.
 * - Không có lá để đánh thì rút 1 lá; lá vừa rút đánh được thì đánh hoặc bỏ lượt, không đánh được thì tự mất lượt.
 * - Không cộng dồn +2 / +4: người bị +2/+4 rút bài và mất lượt.
 * - Còn 1 lá mà không báo UNO khi đánh thì bị phạt rút 2 lá.
 * - 2 người chơi: Reverse hoạt động như Skip.
 * - Hết bài trên tay là thắng.
 */
public class GameState {

    public static final int HAND_SIZE = 7;
    private static final CardColor[] COLORS =
            {CardColor.RED, CardColor.YELLOW, CardColor.GREEN, CardColor.BLUE};

    private final Deck deck = new Deck();
    private final Random random = new Random();
    private final List<String> order = new ArrayList<>();          // thứ tự ngồi
    private final Map<String, List<Card>> hands = new LinkedHashMap<>();

    private int current = 0;          // vị trí người đang đến lượt trong order
    private int direction = 1;        // 1 = thuận, -1 = ngược
    private CardColor currentColor;
    private boolean drewThisTurn = false;
    private Card drawnCard = null;
    private boolean finished = false;
    private String winnerId = null;
    private String lastEvent = "Ván bài bắt đầu!";

    public GameState(List<String> playerIds) {
        if (playerIds == null || playerIds.size() < 2 || playerIds.size() > 10) {
            throw new GameRuleException("UNO cần từ 2 đến 10 người chơi!");
        }
        if (new HashSet<>(playerIds).size() != playerIds.size()) {
            throw new GameRuleException("Danh sách người chơi bị trùng!");
        }
        for (String id : playerIds) {
            order.add(id);
            hands.put(id, deck.deal(HAND_SIZE));
        }
        startDiscardPile();
    }

    // ------------------------------------------------------------------ bắt đầu ván

    private void startDiscardPile() {
        Card first = deck.draw();
        while (first.type() == CardType.WILD_DRAW_FOUR) {
            deck.putBack(first);
            first = deck.draw();
        }
        deck.discard(first);
        currentColor = first.isWild() ? COLORS[random.nextInt(COLORS.length)] : first.color();

        int n = order.size();
        switch (first.type()) {
            case SKIP -> current = 1;
            case REVERSE -> {
                direction = -1;
                current = n - 1;
            }
            case DRAW_TWO -> {
                drawCards(order.get(0), 2);
                current = 1;
            }
            default -> current = 0;
        }
        lastEvent = "Ván bài bắt đầu, lá đầu tiên: " + first;
    }

    // ------------------------------------------------------------------ hành động của người chơi

    /**
     * Đánh một lá bài.
     *
     * @param chosenColor màu chọn khi đánh Wild / Wild +4 (bỏ qua với lá thường)
     * @param calledUno   true nếu người chơi báo UNO cùng lúc đánh lá này
     */
    public synchronized void playCard(String playerId, int cardId, CardColor chosenColor, boolean calledUno) {
        ensureRunning();
        ensureTurn(playerId);
        List<Card> hand = hands.get(playerId);

        Card card = findCard(hand, cardId);
        if (card == null) {
            throw new GameRuleException("Bạn không có lá bài này!");
        }
        if (drewThisTurn && card.id() != drawnCard.id()) {
            throw new GameRuleException("Sau khi rút bài, bạn chỉ được đánh lá vừa rút hoặc bỏ lượt!");
        }
        if (!isPlayable(card, hand)) {
            throw new GameRuleException(card.type() == CardType.WILD_DRAW_FOUR
                    ? "Chỉ được đánh Wild +4 khi bạn không còn lá nào cùng màu hiện tại!"
                    : "Lá bài này không hợp lệ!");
        }
        if (card.isWild() && (chosenColor == null || chosenColor == CardColor.WILD)) {
            throw new GameRuleException("Hãy chọn một màu (RED, YELLOW, GREEN, BLUE)!");
        }

        hand.remove(card);
        deck.discard(card);
        currentColor = card.isWild() ? chosenColor : card.color();
        lastEvent = playerId + " đánh " + card + (card.isWild() ? " và chọn màu " + chosenColor : "");

        if (hand.isEmpty()) {
            finished = true;
            winnerId = playerId;
            lastEvent = playerId + " đã hết bài và chiến thắng!";
            return;
        }
        if (hand.size() == 1 && !calledUno) {
            drawCards(playerId, 2);
            lastEvent += " (quên báo UNO, bị phạt rút 2 lá)";
        } else if (hand.size() == 1) {
            lastEvent += " (UNO!)";
        }
        applyEffect(card);
    }

    /** Rút 1 lá khi không có bài để đánh (mỗi lượt rút một lần). */
    public synchronized void drawCard(String playerId) {
        ensureRunning();
        ensureTurn(playerId);
        if (drewThisTurn) {
            throw new GameRuleException("Bạn đã rút bài rồi, hãy đánh lá vừa rút hoặc bỏ lượt!");
        }
        List<Card> hand = hands.get(playerId);
        Card card = deck.draw();
        if (card == null) {
            lastEvent = "Hết bài để rút, " + playerId + " bị mất lượt";
            advance(1);
            return;
        }
        hand.add(card);
        drewThisTurn = true;
        drawnCard = card;
        if (isPlayable(card, hand)) {
            lastEvent = playerId + " rút 1 lá";
        } else {
            lastEvent = playerId + " rút 1 lá nhưng không đánh được, mất lượt";
            advance(1);
        }
    }

    /** Bỏ lượt, chỉ được phép sau khi đã rút bài. */
    public synchronized void passTurn(String playerId) {
        ensureRunning();
        ensureTurn(playerId);
        if (!drewThisTurn) {
            throw new GameRuleException("Bạn phải rút bài trước khi bỏ lượt!");
        }
        lastEvent = playerId + " bỏ lượt";
        advance(1);
    }

    /** Người chơi rời / bị xoá khỏi ván giữa chừng. Bài trên tay được trả về bộ bài. */
    public synchronized void removePlayer(String playerId) {
        int idx = order.indexOf(playerId);
        if (idx < 0) {
            return;
        }
        List<Card> hand = hands.remove(playerId);
        order.remove(idx);
        for (Card c : hand) {
            deck.putBack(c);
        }
        if (finished) {
            return;
        }
        if (order.size() == 1) {
            finished = true;
            winnerId = order.get(0);
            lastEvent = playerId + " đã rời ván, " + winnerId + " thắng!";
            return;
        }
        lastEvent = playerId + " đã rời ván";
        if (idx < current) {
            current--;
        } else if (idx == current) {
            current = direction == 1 ? idx % order.size() : Math.floorMod(idx - 1, order.size());
            drewThisTurn = false;
            drawnCard = null;
        }
    }

    // ------------------------------------------------------------------ trạng thái gửi cho client

    public synchronized GameView viewFor(String playerId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String id : order) {
            counts.put(id, hands.get(id).size());
        }
        List<Card> mine = hands.getOrDefault(playerId, List.of());
        boolean myTurn = !finished && playerId.equals(order.get(current));

        List<Integer> playable = new ArrayList<>();
        if (myTurn) {
            for (Card c : mine) {
                if (drewThisTurn && c.id() != drawnCard.id()) {
                    continue;
                }
                if (isPlayable(c, mine)) {
                    playable.add(c.id());
                }
            }
        }
        return new GameView(
                finished ? "FINISHED" : "PLAYING",
                deck.topDiscard(),
                currentColor,
                finished ? null : order.get(current),
                direction == 1,
                deck.drawPileSize(),
                counts,
                List.copyOf(mine),
                playable,
                myTurn && drewThisTurn,
                winnerId,
                lastEvent);
    }

    public synchronized boolean isFinished() {
        return finished;
    }

    public synchronized String getWinnerId() {
        return winnerId;
    }

    public synchronized List<String> getPlayerIds() {
        return List.copyOf(order);
    }

    public synchronized String getCurrentPlayerId() {
    if (finished || order.isEmpty()) {
        return null;
    }
    return order.get(current);
    }
    // ------------------------------------------------------------------ luật nội bộ

    private void applyEffect(Card card) {
        int n = order.size();
        switch (card.type()) {
            case SKIP -> advance(2);
            case REVERSE -> {
                if (n == 2) {
                    advance(2);          // 2 người: Reverse như Skip
                } else {
                    direction = -direction;
                    advance(1);
                }
            }
            case DRAW_TWO -> {
                drawCards(order.get(indexAfter(1)), 2);
                advance(2);
            }
            case WILD_DRAW_FOUR -> {
                drawCards(order.get(indexAfter(1)), 4);
                advance(2);
            }
            default -> advance(1);       // NUMBER, WILD
        }
    }

    private boolean isPlayable(Card card, List<Card> hand) {
        if (card.type() == CardType.WILD_DRAW_FOUR) {
            for (Card c : hand) {
                if (c.color() == currentColor) {
                    return false;
                }
            }
            return true;
        }
        if (card.type() == CardType.WILD) {
            return true;
        }
        if (card.color() == currentColor) {
            return true;
        }
        Card top = deck.topDiscard();
        if (card.type() != CardType.NUMBER) {
            return card.type() == top.type();
        }
        return top.type() == CardType.NUMBER && Objects.equals(card.number(), top.number());
    }

    private int indexAfter(int steps) {
        return Math.floorMod(current + direction * steps, order.size());
    }

    private void advance(int steps) {
        current = indexAfter(steps);
        drewThisTurn = false;
        drawnCard = null;
    }

    private void drawCards(String playerId, int count) {
        List<Card> hand = hands.get(playerId);
        for (int i = 0; i < count; i++) {
            Card c = deck.draw();
            if (c == null) {
                break;
            }
            hand.add(c);
        }
    }

    private static Card findCard(List<Card> hand, int cardId) {
        for (Card c : hand) {
            if (c.id() == cardId) {
                return c;
            }
        }
        return null;
    }

    private void ensureRunning() {
        if (finished) {
            throw new GameRuleException("Ván bài đã kết thúc!");
        }
    }

    private void ensureTurn(String playerId) {
        if (!hands.containsKey(playerId)) {
            throw new GameRuleException("Bạn không tham gia ván này!");
        }
        if (!playerId.equals(order.get(current))) {
            throw new GameRuleException("Chưa đến lượt của bạn!");
        }
    }
}
