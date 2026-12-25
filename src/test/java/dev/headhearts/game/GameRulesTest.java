package dev.headhearts.game;

import dev.headhearts.data.HeadType;
import dev.headhearts.data.PlayerData;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameRulesTest {
    private static PlayerData player(int hearts) {
        return new PlayerData(UUID.randomUUID(), "Alex", hearts);
    }

    @Test
    void pvpDeathCostsOneHeartAndCreatesNormalHead() {
        PlayerData data = player(10);

        GameRules.DeathOutcome outcome = GameRules.applyPvpDeath(data);

        assertNotNull(outcome);
        assertEquals(9, outcome.heartsLeft());
        assertEquals(HeadType.NORMAL, outcome.headType());
        assertFalse(outcome.finalDeath());
        assertEquals(9, data.getHearts());
        assertEquals(PlayerData.State.ELIMINATED, data.getState());
        assertNotNull(data.getActiveDeathId());
    }

    @Test
    void deathAtOneHeartIsFinalAndDropsOnlyFinalHead() {
        PlayerData data = player(1);

        GameRules.DeathOutcome outcome = GameRules.applyPvpDeath(data);

        assertNotNull(outcome);
        assertEquals(0, outcome.heartsLeft());
        assertEquals(HeadType.FINAL, outcome.headType());
        assertTrue(outcome.finalDeath());
        assertEquals(0, data.getHearts());
        assertEquals(PlayerData.State.FINAL_ELIMINATED, data.getState());
    }

    @Test
    void alreadyEliminatedPlayerCannotLoseAnotherHeart() {
        PlayerData data = player(5);
        GameRules.applyPvpDeath(data);
        int hearts = data.getHearts();
        UUID deathId = data.getActiveDeathId();

        assertNull(GameRules.applyPvpDeath(data));
        assertEquals(hearts, data.getHearts());
        assertEquals(deathId, data.getActiveDeathId());
        assertEquals(PlayerData.State.ELIMINATED, data.getState());
    }

    @Test
    void eachDeathGetsANewId() {
        PlayerData data = player(5);
        GameRules.applyPvpDeath(data);
        UUID first = data.getActiveDeathId();
        GameRules.useHead(data, first, HeadType.NORMAL, 1);

        GameRules.applyPvpDeath(data);
        UUID second = data.getActiveDeathId();

        assertNotNull(first);
        assertNotNull(second);
        assertNotEquals(first, second);
    }

    @Test
    void normalHeadRevivesWithRemainingHeartsAndCannotBeReused() {
        PlayerData data = player(10);
        GameRules.applyPvpDeath(data);
        UUID deathId = data.getActiveDeathId();

        assertEquals(GameRules.HeadUseResult.REVIVED_NORMAL,
                GameRules.useHead(data, deathId, HeadType.NORMAL, 1));
        assertEquals(9, data.getHearts());
        assertEquals(PlayerData.State.ALIVE, data.getState());
        assertNull(data.getActiveDeathId());

        assertEquals(GameRules.HeadUseResult.INVALID_STALE,
                GameRules.useHead(data, deathId, HeadType.NORMAL, 1));
        assertEquals(PlayerData.State.ALIVE, data.getState());
        assertEquals(9, data.getHearts());
    }

    @Test
    void oldHeadStalesAfterALaterDeath() {
        PlayerData data = player(5);
        GameRules.applyPvpDeath(data);
        UUID oldDeath = data.getActiveDeathId();
        GameRules.useHead(data, oldDeath, HeadType.NORMAL, 1);
        GameRules.applyPvpDeath(data);
        UUID newDeath = data.getActiveDeathId();

        assertEquals(GameRules.HeadUseResult.INVALID_STALE,
                GameRules.useHead(data, oldDeath, HeadType.NORMAL, 1));
        assertEquals(PlayerData.State.ELIMINATED, data.getState());
        assertEquals(3, data.getHearts());
        assertEquals(newDeath, data.getActiveDeathId());
    }

    @Test
    void normalHeadCannotReviveAPlayerWhoHasNoHeartsLeft() {
        PlayerData data = player(1);
        GameRules.applyPvpDeath(data);
        UUID deathId = data.getActiveDeathId();

        assertEquals(GameRules.HeadUseResult.FINAL_REQUIRED, GameRules.useHead(data, deathId, HeadType.NORMAL, 1));
        assertEquals(PlayerData.State.FINAL_ELIMINATED, data.getState());
        assertEquals(0, data.getHearts());
        assertEquals(deathId, data.getActiveDeathId());
    }

    @Test
    void finalHeadRevivesOnlyTheMatchingFinalDeathAndRestoresConfiguredHearts() {
        PlayerData data = player(1);
        GameRules.applyPvpDeath(data);
        UUID deathId = data.getActiveDeathId();

        assertEquals(GameRules.HeadUseResult.INVALID_STALE,
                GameRules.useHead(data, UUID.randomUUID(), HeadType.FINAL, 1));
        assertEquals(PlayerData.State.FINAL_ELIMINATED, data.getState());

        assertEquals(GameRules.HeadUseResult.REVIVED_FINAL,
                GameRules.useHead(data, deathId, HeadType.FINAL, 3));
        assertEquals(3, data.getHearts());
        assertEquals(PlayerData.State.ALIVE, data.getState());
        assertNull(data.getActiveDeathId());

        assertEquals(GameRules.HeadUseResult.INVALID_STALE,
                GameRules.useHead(data, deathId, HeadType.FINAL, 3));
        assertEquals(PlayerData.State.ALIVE, data.getState());
    }

    @Test
    void finalHeadDoesNotReviveANormalElimination() {
        PlayerData data = player(4);
        GameRules.applyPvpDeath(data);
        UUID deathId = data.getActiveDeathId();

        assertEquals(GameRules.HeadUseResult.INVALID_STALE, GameRules.useHead(data, deathId, HeadType.FINAL, 1));
        assertEquals(PlayerData.State.ELIMINATED, data.getState());
        assertEquals(3, data.getHearts());
    }

    @Test
    void useHeadRejectsMissingData() {
        assertEquals(GameRules.HeadUseResult.INVALID_STALE,
                GameRules.useHead(null, UUID.randomUUID(), HeadType.NORMAL, 1));
    }

    @Test
    void adminReviveKeepsNormalRemainingHearts() {
        PlayerData data = player(7);
        GameRules.applyPvpDeath(data);

        assertEquals(GameRules.AdminReviveResult.REVIVED, GameRules.adminRevive(data, 1));
        assertEquals(6, data.getHearts());
        assertEquals(PlayerData.State.ALIVE, data.getState());
        assertNull(data.getActiveDeathId());
    }

    @Test
    void adminReviveOfFinalDeathRestoresConfiguredHearts() {
        PlayerData data = player(1);
        GameRules.applyPvpDeath(data);

        assertEquals(GameRules.AdminReviveResult.REVIVED_FINAL, GameRules.adminRevive(data, 2));
        assertEquals(2, data.getHearts());
        assertEquals(PlayerData.State.ALIVE, data.getState());
        assertEquals(GameRules.AdminReviveResult.NOT_ELIMINATED, GameRules.adminRevive(data, 2));
        assertEquals(2, data.getHearts());
    }

    @Test
    void heartItemAddsOneHeartUpToMaximum() {
        PlayerData data = player(5);

        assertEquals(GameRules.HeartUseResult.ABSORBED, GameRules.absorbHeart(data, 6));
        assertEquals(6, data.getHearts());
        assertEquals(GameRules.HeartUseResult.AT_MAX, GameRules.absorbHeart(data, 6));
        assertEquals(6, data.getHearts());
    }

    @Test
    void heartItemCannotBeUsedWhileEliminated() {
        PlayerData data = player(3);
        GameRules.applyPvpDeath(data);
        assertEquals(GameRules.HeartUseResult.NOT_ALIVE, GameRules.absorbHeart(data, 20));
        assertEquals(2, data.getHearts());

        PlayerData finalData = player(1);
        GameRules.applyPvpDeath(finalData);
        assertEquals(GameRules.HeartUseResult.NOT_ALIVE, GameRules.absorbHeart(finalData, 20));
        assertEquals(0, finalData.getHearts());
    }

    @Test
    void sanitizeRepairsInconsistentLoadedData() {
        PlayerData finalDead = player(8);
        finalDead.setState(PlayerData.State.FINAL_ELIMINATED);
        GameRules.sanitize(finalDead, 20, 10);
        assertEquals(0, finalDead.getHearts());
        assertNotNull(finalDead.getActiveDeathId());

        PlayerData emptyEliminated = player(0);
        emptyEliminated.setState(PlayerData.State.ELIMINATED);
        GameRules.sanitize(emptyEliminated, 20, 10);
        assertEquals(PlayerData.State.FINAL_ELIMINATED, emptyEliminated.getState());
        assertEquals(0, emptyEliminated.getHearts());
        assertNotNull(emptyEliminated.getActiveDeathId());

        PlayerData overCap = player(50);
        overCap.setState(PlayerData.State.ELIMINATED);
        GameRules.sanitize(overCap, 20, 10);
        assertEquals(20, overCap.getHearts());
        assertEquals(PlayerData.State.ELIMINATED, overCap.getState());

        PlayerData aliveAtZero = player(0);
        aliveAtZero.setActiveDeathId(UUID.randomUUID());
        GameRules.sanitize(aliveAtZero, 20, 10);
        assertEquals(10, aliveAtZero.getHearts());
        assertEquals(PlayerData.State.ALIVE, aliveAtZero.getState());
        assertNull(aliveAtZero.getActiveDeathId());
    }
}
