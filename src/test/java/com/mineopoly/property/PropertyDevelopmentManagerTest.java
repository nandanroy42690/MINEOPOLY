package com.mineopoly.property;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.board.BoardManager;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mojang.serialization.JsonOps;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PropertyDevelopmentManagerTest {

    @Test
    void outcomeMessagesAreReadableForPlayers() {
        assertEquals("built a house", PropertyDevelopmentManager.Outcome.HOUSE_BUILT.displayMessage());
        assertEquals("You must own every property in this color group.",
                PropertyDevelopmentManager.Outcome.INCOMPLETE_SET.displayMessage());
        assertEquals("You do not have enough coins for this action.",
                PropertyDevelopmentManager.Outcome.PAYMENT_FAILED.displayMessage());
    }
    private MineopolyPlayerManager players;
    private EconomyManager economy;
    private OwnershipManager ownership;
    private PropertyDevelopmentManager development;
    private UUID owner;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        MineopolySavedData saved = new MineopolySavedData();
        economy = new EconomyManager(players, saved);
        ownership = new OwnershipManager(players, saved);
        development = new PropertyDevelopmentManager(ownership, economy);
        owner = UUID.randomUUID();
        players.registerPlayer(owner, "Owner");
    }

    @Test
    void buildingRequiresCompleteColorSet() {
        ownership.purchaseProperty("plains_1", owner);
        var result = development.buildHouse("plains_1", owner);
        assertEquals(PropertyDevelopmentManager.Outcome.INCOMPLETE_SET, result.outcome());
        assertEquals(0, development.getBuildingLevel("plains_1"));
    }

    @Test
    void buildingsAndMortgagesSurviveSavedDataRoundTrip() {
        MineopolySavedData saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        EconomyManager persistentEconomy = new EconomyManager(players, saved);
        OwnershipManager persistentOwnership = new OwnershipManager(players, saved);
        persistentOwnership.purchaseProperty("plains_1", owner);
        persistentOwnership.purchaseProperty("plains_2", owner);
        persistentOwnership.purchaseProperty("transport_1", owner);
        PropertyDevelopmentManager beforeRestart = new PropertyDevelopmentManager(
                persistentOwnership, persistentEconomy, saved);
        assertTrue(beforeRestart.buildHouse("plains_1", owner).successful());
        assertTrue(beforeRestart.buildHouse("plains_2", owner).successful());
        assertTrue(beforeRestart.mortgage("transport_1", owner).successful());

        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        MineopolySavedData restoredData = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        OwnershipManager restoredOwnership = new OwnershipManager(players, restoredData);
        restoredData.getOwnerships().forEach(restoredOwnership::restoreOwnership);
        PropertyDevelopmentManager afterRestart = new PropertyDevelopmentManager(
                restoredOwnership, new EconomyManager(players, restoredData), restoredData);

        assertEquals(1, afterRestart.getBuildingLevel("plains_1"));
        assertEquals(1, afterRestart.getBuildingLevel("plains_2"));
        assertTrue(afterRestart.isMortgaged("transport_1"));
        assertEquals(2, afterRestart.getHousesOnBoard());
    }

    @Test
    void malformedDevelopmentEntriesAreSkippedDuringRestore() {
        MineopolySavedData saved = new MineopolySavedData();
        saved.setDevelopmentStates(java.util.List.of(
                new PropertyDevelopmentManager.DevelopmentSnapshot("missing_asset", 1, 0)));
        PropertyDevelopmentManager restored = new PropertyDevelopmentManager(ownership, economy, saved);
        assertEquals(0, restored.getBuildingLevel("plains_1"));
    }

    @Test
    void buildsEvenlyAndChargesHouseCost() {
        ownPlainsSet();
        int startingBalance = economy.getBalance(owner).orElseThrow();

        var first = development.buildHouse("plains_1", owner);
        var unevenAttempt = development.buildHouse("plains_1", owner);
        var second = development.buildHouse("plains_2", owner);

        assertEquals(PropertyDevelopmentManager.Outcome.HOUSE_BUILT, first.outcome());
        assertEquals(PropertyDevelopmentManager.Outcome.EVEN_BUILDING_REQUIRED, unevenAttempt.outcome());
        assertEquals(PropertyDevelopmentManager.Outcome.HOUSE_BUILT, second.outcome());
        assertEquals(1, development.getBuildingLevel("plains_1"));
        assertEquals(1, development.getBuildingLevel("plains_2"));
        assertEquals(startingBalance - 100, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void buildsFourHousesThenUpgradesToHotel() {
        ownPlainsSet();
        assertEquals(PropertyDevelopmentManager.Outcome.FOUR_HOUSES_REQUIRED,
                development.buildHotel("plains_1", owner).outcome());
        for (int level = 0; level < 4; level++) {
            assertTrue(development.buildHouse("plains_1", owner).successful());
            assertTrue(development.buildHouse("plains_2", owner).successful());
        }

        assertEquals(PropertyDevelopmentManager.Outcome.HOTEL_BUILT,
                development.buildHotel("plains_1", owner).outcome());
        assertEquals(5, development.getBuildingLevel("plains_1"));
        assertEquals(4, development.getBuildingLevel("plains_2"));
        assertEquals(4, development.getHousesOnBoard());
        assertEquals(1, development.getHotelsOnBoard());
        assertEquals(PropertyDevelopmentManager.Outcome.HOTEL_BUILT,
                development.buildHotel("plains_2", owner).outcome());
        assertEquals(5, development.getBuildingLevel("plains_2"));
        assertEquals(0, development.getHousesOnBoard());
        assertEquals(2, development.getHotelsOnBoard());
    }

    @Test
    void rentUsesColorSetAndBuildingMultipliers() {
        ownPlainsSet();
        assertEquals(20, development.getRent("plains_1"));
        assertTrue(development.buildHouse("plains_1", owner).successful());
        assertTrue(development.buildHouse("plains_2", owner).successful());
        assertEquals(50, development.getRent("plains_1"));
        assertTrue(development.buildHouse("plains_1", owner).successful());
        assertTrue(development.buildHouse("plains_2", owner).successful());
        assertEquals(150, development.getRent("plains_1"));
    }

    @Test
    void rentScheduleIncludesThreeFourAndHotelLevels() {
        ownPlainsSet();
        for (int level = 0; level < 4; level++) {
            development.buildHouse("plains_1", owner);
            development.buildHouse("plains_2", owner);
            assertEquals(new int[]{50, 150, 450, 800}[level],
                    development.getRent("plains_1"));
        }
        assertTrue(development.buildHotel("plains_1", owner).successful());
        assertEquals(1250, development.getRent("plains_1"));
    }

    @Test
    void insufficientFundsDoesNotCreateBuilding() {
        ownPlainsSet();
        players.updateBalance(owner, 0);

        var result = development.buildHouse("plains_1", owner);

        assertEquals(PropertyDevelopmentManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertEquals(0, development.getBuildingLevel("plains_1"));
        assertEquals(0, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void sellingReturnsHalfCostAndMustPreserveEvenBuilding() {
        ownPlainsSet();
        development.buildHouse("plains_1", owner);
        development.buildHouse("plains_2", owner);
        development.buildHouse("plains_1", owner);
        int balance = economy.getBalance(owner).orElseThrow();

        assertEquals(PropertyDevelopmentManager.Outcome.EVEN_BUILDING_REQUIRED,
                development.sellBuilding("plains_2", owner).outcome());
        var result = development.sellBuilding("plains_1", owner);
        assertEquals(PropertyDevelopmentManager.Outcome.BUILDING_SOLD, result.outcome());
        assertEquals(balance + 25, economy.getBalance(owner).orElseThrow());
        assertEquals(1, development.getBuildingLevel("plains_1"));
    }

    @Test
    void hotelCanBeSoldBackToFourHousesForHalfHotelCost() {
        ownPlainsSet();
        for (int level = 0; level < 4; level++) {
            development.buildHouse("plains_1", owner);
            development.buildHouse("plains_2", owner);
        }
        development.buildHotel("plains_1", owner);
        int balance = economy.getBalance(owner).orElseThrow();

        var result = development.sellBuilding("plains_1", owner);

        assertEquals(PropertyDevelopmentManager.Outcome.BUILDING_SOLD, result.outcome());
        assertEquals(4, development.getBuildingLevel("plains_1"));
        assertEquals(balance + 25, economy.getBalance(owner).orElseThrow());
        assertEquals(8, development.getHousesOnBoard());
        assertEquals(0, development.getHotelsOnBoard());
    }

    @Test
    void propertyLandingChargesTheDevelopedRent() {
        UUID visitor = UUID.randomUUID();
        players.registerPlayer(visitor, "Visitor");
        ownership.purchaseProperty("desert_1", owner);
        ownership.purchaseProperty("desert_2", owner);
        ownership.purchaseProperty("desert_3", owner);
        development.buildHouse("desert_1", owner);
        development.buildHouse("desert_2", owner);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        int tileIndex = mapping.getAllMappings().entrySet().stream()
                .filter(entry -> entry.getValue().id().equals("desert_1"))
                .findFirst().orElseThrow().getKey();
        PlayerPosition position = new PlayerPosition(visitor);
        position.setPositionIndex(tileIndex);
        int visitorBalance = economy.getBalance(visitor).orElseThrow();
        int ownerBalance = economy.getBalance(owner).orElseThrow();

        var result = new com.mineopoly.game.PropertyLandingManager(
                board, mapping, ownership, economy, development).resolve(position);

        assertEquals(75, result.transaction().amount());
        assertEquals(visitorBalance - 75, economy.getBalance(visitor).orElseThrow());
        assertEquals(ownerBalance + 75, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void mortgagePaysHalfPriceAndUnmortgageAddsTenPercentInterest() {
        ownership.purchaseProperty("plains_1", owner);
        int startingBalance = economy.getBalance(owner).orElseThrow();

        var mortgage = development.mortgage("plains_1", owner);
        assertEquals(PropertyDevelopmentManager.Outcome.MORTGAGED, mortgage.outcome());
        assertEquals(30, mortgage.transaction().amount());
        assertEquals(30, development.getMortgageValue("plains_1"));
        assertEquals(0, development.getRent("plains_1"));

        var redemption = development.unmortgage("plains_1", owner);
        assertEquals(PropertyDevelopmentManager.Outcome.UNMORTGAGED, redemption.outcome());
        assertEquals(33, redemption.transaction().amount());
        assertFalse(development.isMortgaged("plains_1"));
        assertEquals(startingBalance - 3, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void mortgageDisablesRentAndMonopolyBonusForTheWholeSet() {
        ownPlainsSet();
        development.mortgage("plains_1", owner);

        assertEquals(0, development.getRent("plains_1"));
        assertEquals(12, development.getRent("plains_2"));
    }

    @Test
    void mortgageRequiresBuildingsToBeSoldAndBlocksFurtherBuilding() {
        ownPlainsSet();
        development.buildHouse("plains_1", owner);
        development.buildHouse("plains_2", owner);

        assertEquals(PropertyDevelopmentManager.Outcome.BUILDINGS_MUST_BE_SOLD,
                development.mortgage("plains_1", owner).outcome());
        development.sellBuilding("plains_1", owner);
        development.sellBuilding("plains_2", owner);
        assertEquals(PropertyDevelopmentManager.Outcome.MORTGAGED,
                development.mortgage("plains_1", owner).outcome());
        assertEquals(PropertyDevelopmentManager.Outcome.GROUP_HAS_MORTGAGE,
                development.buildHouse("plains_2", owner).outcome());
    }

    @Test
    void insufficientUnmortgagePaymentLeavesMortgageInPlace() {
        ownership.purchaseProperty("plains_1", owner);
        development.mortgage("plains_1", owner);
        players.updateBalance(owner, 0);

        var result = development.unmortgage("plains_1", owner);

        assertEquals(PropertyDevelopmentManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertTrue(development.isMortgaged("plains_1"));
        assertEquals(0, economy.getBalance(owner).orElseThrow());
    }

    private void ownPlainsSet() {
        ownership.purchaseProperty("plains_1", owner);
        ownership.purchaseProperty("plains_2", owner);
    }
}
