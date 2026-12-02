package com.mineopoly.economy;

/**
 * Represents the result of an economy transaction.
 */
public record TransactionResult(
        boolean successful,
        TransactionType type,
        int amount,
        String message
) {

    public static TransactionResult success(
            TransactionType type,
            int amount,
            String message
    ) {
        return new TransactionResult(true, type, amount, message);
    }

    public static TransactionResult failure(
            TransactionType type,
            int amount,
            String message
    ) {
        return new TransactionResult(false, type, amount, message);
    }
}
