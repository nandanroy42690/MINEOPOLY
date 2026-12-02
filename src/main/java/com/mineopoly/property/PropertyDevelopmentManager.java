package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Manages houses, hotels, and developed-property rent during a game. */
public final class PropertyDevelopmentManager {
    private static final int MAX_HOUSES = 32;
    private static final int MAX_HOTELS = 12;
    private static final int[] RENT_MULTIPLIERS = {1, 5, 15, 45, 80, 125};

    private final OwnershipManager ownershipManager;
    private final EconomyManager economyManager;
    private final Map<String, Integer> buildingLevels = new HashMap<>();

    public PropertyDevelopmentManager(
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
    }

    /** Builds one house, subject to complete-set, inventory, and even-building rules. */
    public synchronized DevelopmentResult buildHouse(String propertyId, UUID playerId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        if (!ownershipManager.isOwnedBy(propertyId, playerId)) {
            return result(Outcome.NOT_OWNER, propertyId, level(propertyId), null);
        }
        List<PropertyDefinition> group = PropertyRegistry.getByGroup(property.group());
        if (!ownsGroup(group, playerId)) {
            return result(Outcome.INCOMPLETE_SET, propertyId, level(propertyId), null);
        }
        int level = level(propertyId);
        if (level >= 4) {
            return result(Outcome.MAX_BUILDING_LEVEL, propertyId, level, null);
        }
        if (houseCount() >= MAX_HOUSES) {
            return result(Outcome.HOUSE_SUPPLY_EXHAUSTED, propertyId, level, null);
        }
        if (!keepsEvenBuilding(group, propertyId, level + 1)) {
            return result(Outcome.EVEN_BUILDING_REQUIRED, propertyId, level, null);
        }
        TransactionResult payment = economyManager.withdraw(playerId, property.houseCost());
        if (!payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, level, payment);
        }
        buildingLevels.put(propertyId, level + 1);
        return result(Outcome.HOUSE_BUILT, propertyId, level + 1, payment);
    }

    /** Upgrades four houses to a hotel on a complete set. */
    public synchronized DevelopmentResult buildHotel(String propertyId, UUID playerId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        if (!ownershipManager.isOwnedBy(propertyId, playerId)) {
            return result(Outcome.NOT_OWNER, propertyId, level(propertyId), null);
        }
        List<PropertyDefinition> group = PropertyRegistry.getByGroup(property.group());
        if (!ownsGroup(group, playerId)) {
            return result(Outcome.INCOMPLETE_SET, propertyId, level(propertyId), null);
        }
        int level = level(propertyId);
        if (level != 4) {
            return result(Outcome.FOUR_HOUSES_REQUIRED, propertyId, level, null);
        }
        if (hotelCount() >= MAX_HOTELS) {
            return result(Outcome.HOTEL_SUPPLY_EXHAUSTED, propertyId, level, null);
        }
        if (!keepsEvenBuilding(group, propertyId, 5)) {
            return result(Outcome.EVEN_BUILDING_REQUIRED, propertyId, level, null);
        }
        TransactionResult payment = economyManager.withdraw(playerId, property.hotelCost());
        if (!payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, level, payment);
        }
        buildingLevels.put(propertyId, 5);
        return result(Outcome.HOTEL_BUILT, propertyId, 5, payment);
    }

    /** Sells one building level for half its purchase cost, preserving even development. */
    public synchronized DevelopmentResult sellBuilding(String propertyId, UUID playerId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        if (!ownershipManager.isOwnedBy(propertyId, playerId)) {
            return result(Outcome.NOT_OWNER, propertyId, level(propertyId), null);
        }
        int level = level(propertyId);
        if (level == 0) {
            return result(Outcome.NO_BUILDING_TO_SELL, propertyId, level, null);
        }
        List<PropertyDefinition> group = PropertyRegistry.getByGroup(property.group());
        if (!keepsEvenBuilding(group, propertyId, level - 1)) {
            return result(Outcome.EVEN_BUILDING_REQUIRED, propertyId, level, null);
        }
        if (level == 5 && houseCount() + 4 > MAX_HOUSES) {
            return result(Outcome.HOUSE_SUPPLY_EXHAUSTED, propertyId, level, null);
        }
        int saleValue = (level == 5 ? property.hotelCost() : property.houseCost()) / 2;
        TransactionResult payment = economyManager.deposit(playerId, saleValue);
        if (!payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, level, payment);
        }
        if (level == 1) {
            buildingLevels.remove(propertyId);
        } else {
            buildingLevels.put(propertyId, level - 1);
        }
        return result(Outcome.BUILDING_SOLD, propertyId, level - 1, payment);
    }

    public synchronized int getBuildingLevel(String propertyId) {
        PropertyRegistry.getById(propertyId);
        return level(propertyId);
    }

    public synchronized int getHousesOnBoard() {
        return houseCount();
    }

    public synchronized int getHotelsOnBoard() {
        return Math.toIntExact(hotelCount());
    }

    /** Returns base rent, doubled for a complete unimproved color set. */
    public synchronized int getRent(String propertyId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        int level = level(propertyId);
        if (level == 0) {
            var owner = ownershipManager.getOwnership(propertyId);
            if (owner.isPresent() && ownsGroup(
                    PropertyRegistry.getByGroup(property.group()), owner.get().ownerId())) {
                return Math.multiplyExact(property.baseRent(), 2);
            }
            return property.baseRent();
        }
        return Math.multiplyExact(property.baseRent(), RENT_MULTIPLIERS[level]);
    }

    public synchronized boolean ownsCompleteSet(String propertyId, UUID playerId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        return ownsGroup(PropertyRegistry.getByGroup(property.group()), playerId);
    }

    private boolean ownsGroup(List<PropertyDefinition> group, UUID playerId) {
        return group.stream().allMatch(property ->
                ownershipManager.isOwnedBy(property.id(), playerId));
    }

    private boolean keepsEvenBuilding(List<PropertyDefinition> group, String changedId, int changedLevel) {
        int minimum = Integer.MAX_VALUE;
        int maximum = Integer.MIN_VALUE;
        for (PropertyDefinition property : group) {
            int candidateLevel = property.id().equals(changedId)
                    ? changedLevel : level(property.id());
            minimum = Math.min(minimum, candidateLevel);
            maximum = Math.max(maximum, candidateLevel);
        }
        return maximum - minimum <= 1;
    }

    private int houseCount() {
        return buildingLevels.values().stream().mapToInt(level -> level == 5 ? 0 : level).sum();
    }

    private long hotelCount() {
        return buildingLevels.values().stream().filter(level -> level == 5).count();
    }

    private int level(String propertyId) {
        return buildingLevels.getOrDefault(propertyId, 0);
    }

    private static DevelopmentResult result(
            Outcome outcome,
            String propertyId,
            int level,
            TransactionResult transaction
    ) {
        return new DevelopmentResult(outcome, propertyId, level, transaction);
    }

    public enum Outcome {
        HOUSE_BUILT, HOTEL_BUILT, BUILDING_SOLD, NOT_OWNER, INCOMPLETE_SET,
        EVEN_BUILDING_REQUIRED, FOUR_HOUSES_REQUIRED, MAX_BUILDING_LEVEL,
        HOUSE_SUPPLY_EXHAUSTED, HOTEL_SUPPLY_EXHAUSTED, NO_BUILDING_TO_SELL,
        PAYMENT_FAILED
    }

    public record DevelopmentResult(
            Outcome outcome,
            String propertyId,
            int buildingLevel,
            TransactionResult transaction
    ) {
        public DevelopmentResult {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
        }

        public boolean successful() {
            return outcome == Outcome.HOUSE_BUILT || outcome == Outcome.HOTEL_BUILT
                    || outcome == Outcome.BUILDING_SOLD;
        }
    }
}
