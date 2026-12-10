package com.mineopoly.game;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

/**
 * Rolls two six-sided dice for a MINEOPOLY turn.
 */
public final class DiceManager {

    private static final int DIE_MIN = 1;
    private static final int DIE_MAX = 6;

    private final IntSupplier dieRoller;

    /** Creates a manager that uses random six-sided dice. */
    public DiceManager() {
        this(() -> ThreadLocalRandom.current().nextInt(DIE_MIN, DIE_MAX + 1));
    }

    /**
     * Creates a manager with an injectable source for individual die values.
     * The source must return values from 1 through 6 inclusive.
     */
    public DiceManager(IntSupplier dieRoller) {
        this.dieRoller = Objects.requireNonNull(dieRoller, "Die roller cannot be null");
    }

    /** Rolls both dice and returns their values and combined result. */
    public DiceRoll roll() {
        int firstDie = nextDieValue();
        int secondDie = nextDieValue();
        return new DiceRoll(firstDie, secondDie);
    }

    private int nextDieValue() {
        int value = dieRoller.getAsInt();
        if (value < DIE_MIN || value > DIE_MAX) {
            throw new IllegalStateException("Die roller must return a value from 1 through 6");
        }
        return value;
    }

    /** Immutable result of rolling two dice. */
    public record DiceRoll(int firstDie, int secondDie) {
        public DiceRoll {
            validateDie(firstDie);
            validateDie(secondDie);
        }

        public int total() {
            return firstDie + secondDie;
        }

        public boolean isDoubles() {
            return firstDie == secondDie;
        }

        private static void validateDie(int value) {
            if (value < DIE_MIN || value > DIE_MAX) {
                throw new IllegalArgumentException("Die value must be between 1 and 6: " + value);
            }
        }
    }
}
