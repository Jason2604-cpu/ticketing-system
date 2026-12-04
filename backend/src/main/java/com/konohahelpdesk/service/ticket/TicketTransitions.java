package com.konohahelpdesk.service.ticket;

import com.konohahelpdesk.model.ticket.TicketStatus;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The ticket status rules, in one place, for both the API ({@code TicketService.setStatus}) and the
 * status dropdown ({@code TicketResponse.allowedStatuses}), so the two can't drift apart.
 *
 * <pre>
 * From         Staff (Admin / Engineer)          Customer (requester / Company Admin)
 * OPEN         IN_PROGRESS, ON_HOLD*, RESOLVED    —
 * IN_PROGRESS  ON_HOLD*, RESOLVED                 —
 * ON_HOLD      IN_PROGRESS, RESOLVED              — (a reply resumes a CUSTOMER_REPLY hold)
 * RESOLVED     — (read-only for staff)            CLOSED, OPEN (reopen, within 7 days)
 * CLOSED       —                                  OPEN (reopen, within 7 days)
 * </pre>
 * * On Hold needs a reason, so it has its own endpoint ({@code putOnHold}); {@link #canMove}
 * never accepts it, but {@link #allowed} lists it so the dropdown can open the hold dialog.
 *
 * Once a ticket is Resolved, the customer decides: confirm (Close) or reopen. Staff can still add
 * internal notes, nothing else (see {@link #staffCanEdit}).
 */
public final class TicketTransitions {

    /** How long after being resolved/closed a ticket can still be reopened, and when a resolved one auto-closes. */
    public static final int REOPEN_WINDOW_DAYS = 7;

    private TicketTransitions() {}

    /** Whether a status change through {@code setStatus} is allowed (ignores the reopen window; see {@link #reopenExpired}). */
    public static boolean canMove(boolean staff, TicketStatus from, TicketStatus to) {
        if (from == to || to == TicketStatus.ON_HOLD) return false;
        return (staff ? staffTargets(from) : customerTargets(from)).contains(to);
    }

    /** Staff can change priority, requester, assignee, attachments and post public replies only while work is open. */
    public static boolean staffCanEdit(TicketStatus status) {
        return status != TicketStatus.RESOLVED && status != TicketStatus.CLOSED;
    }

    /** True when a resolved/closed ticket has been finished for longer than the reopen window. */
    public static boolean reopenExpired(LocalDateTime finishedAt, LocalDateTime now) {
        return finishedAt != null && finishedAt.isBefore(now.minusDays(REOPEN_WINDOW_DAYS));
    }

    /**
     * What the status dropdown offers: the current status first, then every status the API would accept,
     * plus On Hold for staff when the ticket can be put on hold (it opens the reason dialog).
     */
    public static List<TicketStatus> allowed(boolean staff, TicketStatus from, LocalDateTime finishedAt, LocalDateTime now) {
        Set<TicketStatus> out = EnumSet.of(from);
        out.addAll(staff ? staffTargets(from) : customerTargets(from));
        if (staff && (from == TicketStatus.OPEN || from == TicketStatus.IN_PROGRESS)) out.add(TicketStatus.ON_HOLD);
        if (reopenExpired(finishedAt, now)) out.remove(TicketStatus.OPEN);
        out.add(from);
        return List.copyOf(out);
    }

    private static Set<TicketStatus> staffTargets(TicketStatus from) {
        return switch (from) {
            case OPEN -> EnumSet.of(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED);
            case IN_PROGRESS -> EnumSet.of(TicketStatus.RESOLVED);
            case ON_HOLD -> EnumSet.of(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED);
            case RESOLVED, CLOSED -> EnumSet.noneOf(TicketStatus.class);
        };
    }

    private static Set<TicketStatus> customerTargets(TicketStatus from) {
        return switch (from) {
            case RESOLVED -> EnumSet.of(TicketStatus.CLOSED, TicketStatus.OPEN);
            case CLOSED -> EnumSet.of(TicketStatus.OPEN);
            case OPEN, IN_PROGRESS, ON_HOLD -> EnumSet.noneOf(TicketStatus.class);
        };
    }
}
