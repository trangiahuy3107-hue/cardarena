package com.cardarena.cardarena.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bộ bài UNO chuẩn 108 lá:
 * - Mỗi màu 25 lá: một lá 0, hai lá mỗi số 1-9, hai lá mỗi loại Skip/Reverse/+2
 * - 4 lá Wild và 4 lá Wild +4
 */
public class Deck {

    private final List<Card> drawPile = new ArrayList<>();
    private final List<Card> discardPile = new ArrayList<>();

    public Deck() {
        drawPile.addAll(createFullDeck());
        shuffle();
    }

    private static List<Card> createFullDeck() {
        List<Card> cards = new ArrayList<>(108);
        int id = 0;

        CardColor[] colors = {CardColor.RED, CardColor.YELLOW, CardColor.GREEN, CardColor.BLUE};
        for (CardColor color : colors) {
            cards.add(new Card(id++, color, CardType.NUMBER, 0));
            for (int n = 1; n <= 9; n++) {
                cards.add(new Card(id++, color, CardType.NUMBER, n));
                cards.add(new Card(id++, color, CardType.NUMBER, n));
            }
            for (CardType special : new CardType[]{CardType.SKIP, CardType.REVERSE, CardType.DRAW_TWO}) {
                cards.add(new Card(id++, color, special, null));
                cards.add(new Card(id++, color, special, null));
            }
        }

        for (int i = 0; i < 4; i++) {
            cards.add(new Card(id++, CardColor.WILD, CardType.WILD, null));
            cards.add(new Card(id++, CardColor.WILD, CardType.WILD_DRAW_FOUR, null));
        }
        return cards;
    }

    public final void shuffle() {
        Collections.shuffle(drawPile);
    }

    /** Rút một lá. Hết bài thì xáo lại chồng bỏ (trừ lá trên cùng). Trả về null nếu không còn lá nào. */
    public Card draw() {
        if (drawPile.isEmpty()) {
            reshuffleDiscardIntoDraw();
        }
        if (drawPile.isEmpty()) {
            return null;
        }
        return drawPile.remove(drawPile.size() - 1);
    }

    /** Chia n lá cho một người chơi. */
    public List<Card> deal(int n) {
        List<Card> hand = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Card c = draw();
            if (c != null) {
                hand.add(c);
            }
        }
        return hand;
    }

    /** Trả một lá về chồng rút rồi xáo lại (dùng khi lá đầu ván là Wild +4, hoặc người chơi rời trận). */
    public void putBack(Card card) {
        drawPile.add(card);
        shuffle();
    }

    public void discard(Card card) {
        discardPile.add(card);
    }

    public Card topDiscard() {
        return discardPile.isEmpty() ? null : discardPile.get(discardPile.size() - 1);
    }

    private void reshuffleDiscardIntoDraw() {
        if (discardPile.size() <= 1) {
            return;
        }
        Card top = discardPile.remove(discardPile.size() - 1);
        drawPile.addAll(discardPile);
        discardPile.clear();
        discardPile.add(top);
        shuffle();
    }

    public int drawPileSize() {
        return drawPile.size();
    }
}
