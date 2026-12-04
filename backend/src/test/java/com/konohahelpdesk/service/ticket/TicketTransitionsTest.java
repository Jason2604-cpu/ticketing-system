package com.konohahelpdesk.service.ticket;

import com.konohahelpdesk.model.ticket.TicketStatus;
import com.konohahelpdesk.service.ticket.TicketTransitions.Mover;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.konohahelpdesk.model.ticket.TicketStatus.*;
import static com.konohahelpdesk.service.ticket.TicketTransitions.Mover.*;
import static org.junit.jupiter.api.Assertions.*;

/** Every cell of the TicketTransitions table, allowed and refused, for the Admin, other staff and customers. */
class TicketTransitionsTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 12, 0);

    private static Set<TicketStatus> movesFor(Mover who, TicketStatus from) {
        Set<TicketStatus> out = EnumSet.noneOf(TicketStatus.class);
        for (TicketStatus to : TicketStatus.values()) if (TicketTransitions.canMove(who, from, to)) out.add(to);
        return out;
    }

    @Test
    void staffMoves() {
        assertEquals(EnumSet.of(IN_PROGRESS, RESOLVED), movesFor(STAFF, OPEN));
        assertEquals(EnumSet.of(RESOLVED), movesFor(STAFF, IN_PROGRESS));
        assertEquals(EnumSet.of(IN_PROGRESS, RESOLVED), movesFor(STAFF, ON_HOLD));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(STAFF, RESOLVED));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(STAFF, CLOSED));
    }

    @Test
    void customerMoves() {
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(CUSTOMER, OPEN));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(CUSTOMER, IN_PROGRESS));
        assertEquals(EnumSet.noneOf(TicketStatus.class), movesFor(CUSTOMER, ON_HOLD));
        assertEquals(EnumSet.of(CLOSED, OPEN), movesFor(CUSTOMER, RESOLVED));
        assertEquals(EnumSet.of(OPEN), movesFor(CUSTOMER, CLOSED));
    }

    @Test
    void reportedBugsAreRefused() {
        // E2: an engineer could go In Progress -> Closed and In Progress -> Open.
        assertFalse(TicketTransitions.canMove(STAFF, IN_PROGRESS, CLOSED));
        assertFalse(TicketTransitions.canMove(STAFF, IN_PROGRESS, OPEN));
        // G4: staff could take a resolved ticket back.
        assertFalse(TicketTransitions.canMove(STAFF, RESOLVED, IN_PROGRESS));
        assertFalse(TicketTransitions.canMove(STAFF, RESOLVED, OPEN));
        assertFalse(TicketTransitions.canMove(STAFF, RESOLVED, CLOSED));
    }

    @ParameterizedTest
    @EnumSource(TicketStatus.class)
    void onHoldNeverGoesThroughSetStatus(TicketStatus from) {
        assertFalse(TicketTransitions.canMove(STAFF, from, ON_HOLD));
        assertFalse(TicketTransitions.canMove(CUSTOMER, from, ON_HOLD));
    }

    @Test
    void staffEditableOnlyWhileWorkIsOpen() {
        assertTrue(TicketTransitions.canEdit(STAFF, OPEN));
        assertTrue(TicketTransitions.canEdit(STAFF, IN_PROGRESS));
        assertTrue(TicketTransitions.canEdit(STAFF, ON_HOLD));
        assertFalse(TicketTransitions.canEdit(STAFF, RESOLVED));
        assertFalse(TicketTransitions.canEdit(STAFF, CLOSED));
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
        assertEquals(List.of(OPEN, IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(STAFF, OPEN, null, NOW));
        assertEquals(List.of(IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(STAFF, IN_PROGRESS, null, NOW));
        assertEquals(List.of(IN_PROGRESS, ON_HOLD, RESOLVED), TicketTransitions.allowed(STAFF, ON_HOLD, null, NOW));
        assertEquals(List.of(RESOLVED), TicketTransitions.allowed(STAFF, RESOLVED, NOW, NOW));
        assertEquals(List.of(CLOSED), TicketTransitions.allowed(STAFF, CLOSED, NOW, NOW));

        assertEquals(List.of(IN_PROGRESS), TicketTransitions.allowed(CUSTOMER, IN_PROGRESS, null, NOW));
        assertEquals(List.of(OPEN, RESOLVED, CLOSED), TicketTransitions.allowed(CUSTOMER, RESOLVED, NOW.minusDays(1), NOW));
        assertEquals(List.of(RESOLVED, CLOSED), TicketTransitions.allowed(CUSTOMER, RESOLVED, NOW.minusDays(8), NOW));
        assertEquals(List.of(OPEN, CLOSED), TicketTransitions.allowed(CUSTOMER, CLOSED, NOW.minusDays(1), NOW));
        assertEquals(List.of(CLOSED), TicketTransitions.allowed(CUSTOMER, CLOSED, NOW.minusDays(8), NOW));
    }

    // ── The Admin override ───────────────────────────────────────────────────

    @Test
    void adminMovesAnywhere() {
        assertEquals(EnumSet.of(IN_PROGRESS, RESOLVED, CLOSED), movesFor(ADMIN, OPEN));
        assertEquals(EnumSet.of(OPEN, IN_PROGRESS, CLOSED), movesFor(ADMIN, RESOLVED));
        assertEquals(EnumSet.of(OPEN, IN_PROGRESS, RESOLVED), movesFor(ADMIN, CLOSED));
        assertFalse(TicketTransitions.canMove(ADMIN, OPEN, ON_HOLD), "hold still needs its own endpoint");
    }

    @Test
    void adminCanEditFinishedTickets() {
        assertTrue(TicketTransitions.canEdit(ADMIN, RESOLVED));
        assertTrue(TicketTransitions.canEdit(ADMIN, CLOSED));
    }

    @Test
    void adminDropdownIgnoresTheReopenWindow() {
        assertEquals(List.of(OPEN, IN_PROGRESS, RESOLVED, CLOSED), TicketTransitions.allowed(ADMIN, RESOLVED, NOW.minusDays(30), NOW));
        assertEquals(List.of(OPEN, IN_PROGRESS, ON_HOLD, RESOLVED, CLOSED), TicketTransitions.allowed(ADMIN, IN_PROGRESS, null, NOW));
    }
}
