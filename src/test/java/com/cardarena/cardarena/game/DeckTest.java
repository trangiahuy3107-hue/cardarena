package com.cardarena.cardarena.game;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

public class DeckTest {
    @Test 
    void deckHas108cards() {
        assertEquals(108, new Deck().drawPileSize());
    }

    @Test
    void dealsevencards() {
        Deck deck = new Deck();
        List<Card> hand = deck.deal(7);
        assertEquals(7, hand.size());
        assertEquals(101, deck.drawPileSize());
    }
}