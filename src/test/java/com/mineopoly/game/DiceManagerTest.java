package com.mineopoly.game;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DiceManagerTest {

    @Test
    void shouldRollEachDieWithinSixSidedRange() {
        DiceManager manager = new DiceManager(() -> 1 + (int) (Math.random() * 6));

        for (int i = 0; i < 100; i++) {
            DiceManager.DiceRoll roll = manager.roll();
            assertTrue(roll.firstDie() >= 1 && roll.firstDie() <= 6);
            assertTrue(roll.secondDie() >= 1 && roll.secondDie() <= 6);
        }
    }

    @Test
    void shouldCalculateTotalFromBothDice() {
        DiceManager manager = managerReturning(2, 5);

        assertEquals(7, manager.roll().total());
    }

    @Test
    void shouldDetectDoublesAndNonDoubles() {
        assertTrue(managerReturning(4, 4).roll().isDoubles());
        assertFalse(managerReturning(4, 5).roll().isDoubles());
    }

    @Test
    void shouldReturnBothInjectedDieValues() {
        DiceManager.DiceRoll roll = managerReturning(1, 6).roll();

        assertEquals(1, roll.firstDie());
        assertEquals(6, roll.secondDie());
    }

    @Test
    void shouldRejectInvalidInjectedDieValue() {
        assertThrows(IllegalStateException.class,
                () -> new DiceManager(() -> 0).roll());
    }

    private DiceManager managerReturning(int first, int second) {
        AtomicInteger callCount = new AtomicInteger();
        return new DiceManager(() -> callCount.getAndIncrement() == 0 ? first : second);
    }
}
