package com.mineopoly.property;

/** Shared purchase information for properties, transport links, and utilities. */
public interface PurchasableDefinition {
    String id();
    String displayName();
    int purchasePrice();
}
