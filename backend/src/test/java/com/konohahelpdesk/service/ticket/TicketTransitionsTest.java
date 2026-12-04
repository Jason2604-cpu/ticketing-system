package com.konohahelpdesk.service.ticket;

import com.konohahelpdesk.model.ticket.TicketStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.konohahelpdesk.model.ticket.TicketStatus.*;
import static org.junit.jupiter.api.Assertions.*;

/** Every cell of the TicketTransitions table, allowed and refused, for staff and customers. */
class TicketTransitionsTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 12, 0);

    private static Set<TicketStatus> movesFor(boolean staff, TicketStatus from) {
        Set<TicketStatus> out = EnumSet.noneOf(TicketStatus.class);
        for (TicketStatus to : TicketStatus.values()) if (TicketTransitions.canMove(staff, from, to)) out.add(to);
        return out;
    }

    @Test
    void staffMoves() {
        assertEquals(EnumSet.of(IN_PROGRESS, RESOLVED), movesFor(true, OPEN));
        assertEquals(EnumSet.of(RESOLVED), movesFor(true, IN_PROGRESS));
        assertEquals(EnumSet.of(IN_PROGRESS, RESOLVED), movesFor(true, ON_HOLD));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(true, RESOLVED));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(true, CLOSED));
    }

    @Test
    void customerMoves() {
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(false, OPEN));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(false, IN_PROGRESS));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(false, ON_HOLD));
        assertEquals(EnumSet.of(CLOSED, OPEN), movesFor(false, RESOLVED));
        assertEquals(EnumSet.of(OPEN), movesFor(false, CLOSED));
    }

    @Test
    void reportedBugsAreRefused() {
        // E2: an engineer could go In Progress -> Closed and In Progress -> Open.
        assertFalse(TicketTransitions.canMove(true, IN_PROGRESS, CLOSED));
        assertFalse(TicketTransitions.canMove(true, IN_PROGRESS, OPEN));
        // G4: staff could take a resolved ticket back.
        assertFalse(TicketTransitions.canMove(true, RESOLVED, IN_PROGRESS));
        assertFalse(TicketTransitions.canMove(true, RESOLVED, OPEN));
        assertFalse(TicketTransitions.canMove(true, RESOLVED, CLOSED));
    }

    @ParameterizedTest
    @EnumSource(TicketStatus.class)
    void onHoldNeverGoesThroughSetStatus(TicketStatus from) {
        assertFalse(TicketTransitions.canMove(true, from, ON_HOLD));
        assertFalse(TicketTransitions.canMove(false, from, ON_HOLD));
    }

    @Test
    void staffEditableOnlyWhileWorkIsOpen() {
        assertTrue(TicketTransitions.staffCanEdit(OPEN));
        assertTrue(TicketTransitions.staffCanEdit(IN_PROGRESS));
        assertTrue(TicketTransitions.staffCanEdit(ON_HOLD));
        assertFalse(TicketTransitions.staffCanEdit(RESOLVED));
        assertFalse(TicketTransitions.staffCanEdit(CLOSED));
    }

    @Test
    void reopenWindowIsSevenDays() {
        assertFalse(TicketTransitions.reopenExpired(null, NOW));
        assertFalse(TicketTransitions.reopenExpired(NOW.minusDays(6), NOW));
        assertFalse(TicketTransitions.reopenExpired(NOW.minusDays(7), NOW));
        assertTrue(TicketTransitions.reopenExpired(NOW.minusDays(7).minusMinutes(1), NOW));
    }

    @Test
    void dropdownOptions() {
        assertEquals(List.of(OPEN, IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(true, OPEN, null, NOW));
        assertEquals(List.of(IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(true, IN_PROGRESS, null, NOW));
        assertEquals(List.of(IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(true, ON_HOLD, null, NOW));
        assertEquals(List.of(RESOLVED), TicketTransitions.allowed(true, RESOLVED, NOW, NOW));
        assertEquals(List.of(CLOSED), TicketTransitions.allowed(true, CLOSED, NOW, NOW));

        assertEquals(List.of(IN_PROGRESS), TicketTransitions.allowed(false, IN_PROGRESS, null, NOW));
        assertEquals(List.of(OPEN, RESOLVED, CLOSED), TicketTransitions.allowed(false, RESOLVED, NOW.minusDays(1), NOW));
        assertEquals(List.of(RESOLVED, CLOSED), TicketTransitions.allowed(false, RESOLVED, NOW.minusDays(8), NOW));
        assertEquals(List.of(OPEN, CLOSED), TicketTransitions.allowed(false, CLOSED, NOW.minusDays(1), NOW));
        assertEquals(List.of(CLOSED), TicketTransitions.allowed(false, CLOSED, NOW.minusDays(8), NOW));
    }
}
