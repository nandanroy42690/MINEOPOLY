package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.ownership.OwnershipManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
    private final MineopolySavedData savedData;
    private final Map<String, Integer> buildingLevels = new HashMap<>();
    private final Map<String, Integer> mortgages = new HashMap<>();

    public PropertyDevelopmentManager(
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        this(ownershipManager, economyManager, null);
    }

    public PropertyDevelopmentManager(
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            MineopolySavedData savedData
    ) {
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        this.savedData = savedData;
        if (savedData != null) restore(savedData.getDevelopmentStates());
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
        if (group.stream().anyMatch(propertyInGroup -> isMortgaged(propertyInGroup.id()))) {
            return result(Outcome.GROUP_HAS_MORTGAGE, propertyId, level(propertyId), null);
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
        persist();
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
        if (group.stream().anyMatch(propertyInGroup -> isMortgaged(propertyInGroup.id()))) {
            return result(Outcome.GROUP_HAS_MORTGAGE, propertyId, level(propertyId), null);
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
        persist();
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
        persist();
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

    /** Mortgages any owned purchasable asset for half its purchase price. */
    public synchronized DevelopmentResult mortgage(String propertyId, UUID playerId) {
        PurchasableDefinition asset = PurchasableRegistry.getById(propertyId);
        if (!ownershipManager.isOwnedBy(propertyId, playerId)) {
            return result(Outcome.NOT_OWNER, propertyId, levelOrZero(propertyId), null);
        }
        if (isMortgaged(propertyId)) {
            return result(Outcome.ALREADY_MORTGAGED, propertyId, levelOrZero(propertyId), null);
        }
        if (asset instanceof PropertyDefinition property
                && PropertyRegistry.getByGroup(property.group()).stream()
                .anyMatch(groupProperty -> level(groupProperty.id()) > 0)) {
            return result(Outcome.BUILDINGS_MUST_BE_SOLD, propertyId, level(propertyId), null);
        }
        int mortgageValue = asset.purchasePrice() / 2;
        TransactionResult payment = economyManager.deposit(playerId, mortgageValue);
        if (!payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, levelOrZero(propertyId), payment);
        }
        mortgages.put(propertyId, mortgageValue);
        persist();
        return result(Outcome.MORTGAGED, propertyId, levelOrZero(propertyId), payment);
    }

    /** Redeems a mortgage by repaying principal plus 10 percent interest. */
    public synchronized DevelopmentResult unmortgage(String propertyId, UUID playerId) {
        PurchasableRegistry.getById(propertyId);
        if (!ownershipManager.isOwnedBy(propertyId, playerId)) {
            return result(Outcome.NOT_OWNER, propertyId, levelOrZero(propertyId), null);
        }
        Integer mortgageValue = mortgages.get(propertyId);
        if (mortgageValue == null) {
            return result(Outcome.NOT_MORTGAGED, propertyId, levelOrZero(propertyId), null);
        }
        int interest = Math.addExact(mortgageValue, 9) / 10;
        int repayment = Math.addExact(mortgageValue, interest);
        TransactionResult payment = economyManager.withdraw(playerId, repayment);
        if (!payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, levelOrZero(propertyId), payment);
        }
        mortgages.remove(propertyId);
        persist();
        return result(Outcome.UNMORTGAGED, propertyId, levelOrZero(propertyId), payment);
    }

    public synchronized boolean isMortgaged(String propertyId) {
        PurchasableRegistry.getById(propertyId);
        return mortgages.containsKey(propertyId);
    }

    public synchronized int getMortgageValue(String propertyId) {
        PurchasableRegistry.getById(propertyId);
        return mortgages.getOrDefault(propertyId, 0);
    }

    public synchronized boolean hasBuildingsInGroup(String propertyId) {
        PurchasableDefinition asset = PurchasableRegistry.getById(propertyId);
        if (!(asset instanceof PropertyDefinition property)) {
            return false;
        }
        return PropertyRegistry.getByGroup(property.group()).stream()
                .anyMatch(groupProperty -> level(groupProperty.id()) > 0);
    }

    public synchronized boolean hasBuildingsOwnedBy(UUID playerId) {
        return PropertyRegistry.getAll().stream()
                .filter(property -> ownershipManager.isOwnedBy(property.id(), playerId))
                .anyMatch(property -> level(property.id()) > 0);
    }

    /** Clears local development and mortgage state after an asset returns to the bank. */
    public synchronized void clearAssetState(String propertyId) {
        PurchasableRegistry.getById(propertyId);
        buildingLevels.remove(propertyId);
        mortgages.remove(propertyId);
        persist();
    }

    public synchronized List<DevelopmentSnapshot> snapshots() {
        return PurchasableRegistry.getAll().stream()
                .map(asset -> new DevelopmentSnapshot(asset.id(),
                        buildingLevels.getOrDefault(asset.id(), 0),
                        mortgages.getOrDefault(asset.id(), 0)))
                .filter(state -> state.buildingLevel() > 0 || state.mortgageValue() > 0)
                .toList();
    }

    /** Returns the current house or hotel level for an owned property, or zero. */
    public synchronized int buildingLevel(String propertyId) {
        return levelOrZero(propertyId);
    }

    /** Restores valid owned-asset state; malformed entries are ignored. */
    public synchronized int restore(List<DevelopmentSnapshot> savedStates) {
        Objects.requireNonNull(savedStates, "Development states cannot be null");
        buildingLevels.clear();
        mortgages.clear();
        for (DevelopmentSnapshot state : savedStates) {
            try {
                PurchasableDefinition asset = PurchasableRegistry.getById(state.propertyId());
                if (!ownershipManager.isOwned(state.propertyId())
                        || state.buildingLevel() > 0 && !(asset instanceof PropertyDefinition)
                        || state.mortgageValue() > 0
                                && state.mortgageValue() != asset.purchasePrice() / 2) {
                    continue;
                }
                if (state.buildingLevel() > 0) buildingLevels.put(asset.id(), state.buildingLevel());
                if (state.mortgageValue() > 0) mortgages.put(asset.id(), state.mortgageValue());
            } catch (RuntimeException ignored) {
                // Ignore stale IDs and invalid entries so a damaged save cannot block startup.
            }
        }
        boolean valid = houseCount() <= MAX_HOUSES && hotelCount() <= MAX_HOTELS
                && PropertyRegistry.getAll().stream().collect(java.util.stream.Collectors.groupingBy(
                        PropertyDefinition::group)).values().stream().allMatch(group -> {
                    int min = group.stream().mapToInt(property -> level(property.id())).min().orElse(0);
                    int max = group.stream().mapToInt(property -> level(property.id())).max().orElse(0);
                    return max - min <= 1;
                });
        if (!valid) {
            buildingLevels.clear();
            mortgages.clear();
            return 0;
        }
        return buildingLevels.size() + mortgages.size();
    }

    private void persist() {
        if (savedData != null) savedData.setDevelopmentStates(snapshots());
    }

    /** Returns base rent, doubled for a complete unimproved color set. */
    public synchronized int getRent(String propertyId) {
        PropertyDefinition property = PropertyRegistry.getById(propertyId);
        if (isMortgaged(propertyId)) {
            return 0;
        }
        int level = level(propertyId);
        if (level == 0) {
            var owner = ownershipManager.getOwnership(propertyId);
            if (owner.isPresent() && ownsGroup(
                    PropertyRegistry.getByGroup(property.group()), owner.get().ownerId())
                    && PropertyRegistry.getByGroup(property.group()).stream()
                    .noneMatch(groupProperty -> isMortgaged(groupProperty.id()))) {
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

    private int levelOrZero(String propertyId) {
        return PropertyRegistry.getAll().stream().anyMatch(property -> property.id().equals(propertyId))
                ? level(propertyId) : 0;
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
        PAYMENT_FAILED, GROUP_HAS_MORTGAGE, BUILDINGS_MUST_BE_SOLD,
        MORTGAGED, ALREADY_MORTGAGED, UNMORTGAGED, NOT_MORTGAGED;

        /** A concise player-facing explanation for chat and command feedback. */
        public String displayMessage() {
            return switch (this) {
                case HOUSE_BUILT -> "built a house";
                case HOTEL_BUILT -> "built a hotel";
                case BUILDING_SOLD -> "sold a building";
                case NOT_OWNER -> "You do not own this property.";
                case INCOMPLETE_SET -> "You must own every property in this color group.";
                case EVEN_BUILDING_REQUIRED -> "Build and sell evenly across the color group.";
                case FOUR_HOUSES_REQUIRED -> "Build four houses before building a hotel.";
                case MAX_BUILDING_LEVEL -> "This property is already fully developed.";
                case HOUSE_SUPPLY_EXHAUSTED -> "No houses are available right now.";
                case HOTEL_SUPPLY_EXHAUSTED -> "No hotels are available right now.";
                case NO_BUILDING_TO_SELL -> "There is no building to sell on this property.";
                case PAYMENT_FAILED -> "You do not have enough coins for this action.";
                case GROUP_HAS_MORTGAGE -> "Pay off mortgages in this color group before building.";
                case BUILDINGS_MUST_BE_SOLD -> "Sell all buildings in this color group before mortgaging.";
                case MORTGAGED -> "mortgaged";
                case ALREADY_MORTGAGED -> "This property is already mortgaged.";
                case UNMORTGAGED -> "paid off the mortgage on";
                case NOT_MORTGAGED -> "This property is not mortgaged.";
            };
        }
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
                    || outcome == Outcome.BUILDING_SOLD || outcome == Outcome.MORTGAGED
                    || outcome == Outcome.UNMORTGAGED;
        }
    }

    public record DevelopmentSnapshot(String propertyId, int buildingLevel, int mortgageValue) {
        public static final Codec<DevelopmentSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(Codec.STRING.validate(propertyId -> propertyId == null || propertyId.isBlank()
                                        ? DataResult.error(() -> "Property ID cannot be blank")
                                        : DataResult.success(propertyId))
                                .fieldOf("property_id")
                                .forGetter(DevelopmentSnapshot::propertyId),
                        Codec.intRange(0, 5).optionalFieldOf("building_level", 0)
                                .forGetter(DevelopmentSnapshot::buildingLevel),
                        Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("mortgage_value", 0)
                                .forGetter(DevelopmentSnapshot::mortgageValue))
                        .apply(instance, DevelopmentSnapshot::new));
        public DevelopmentSnapshot {
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            if (propertyId.isBlank() || buildingLevel < 0 || buildingLevel > 5 || mortgageValue < 0) {
                throw new IllegalArgumentException("Invalid development snapshot");
            }
        }
    }
}
