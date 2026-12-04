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
 * From         Engineer / other staff             Customer (requester / Company Admin)
 * OPEN         IN_PROGRESS, ON_HOLD*, RESOLVED    —
 * IN_PROGRESS  ON_HOLD*, RESOLVED                 —
 * ON_HOLD      IN_PROGRESS, RESOLVED              — (a reply resumes a CUSTOMER_REPLY hold)
 * RESOLVED     — (read-only)                      CLOSED, OPEN (reopen, within 7 days)
 * CLOSED       —                                  OPEN (reopen, within 7 days)
 *
 * Admin: any of OPEN, IN_PROGRESS, RESOLVED, CLOSED from any status (On Hold* from Open or
 * In Progress), with no reopen window, and full editing of a Resolved or Closed ticket. The
 * Administrator is the override for a ticket resolved by mistake.
 * </pre>
 * * On Hold needs a reason, so it has its own endpoint ({@code putOnHold}); {@link #canMove}
 * never accepts it, but {@link #allowed} lists it so the dropdown can open the hold dialog.
 *
 * Once a ticket is Resolved, the customer decides: confirm (Close) or reopen. An Engineer can
 * still add internal notes, nothing else (see {@link #canEdit}).
 */
public final class TicketTransitions {

    /** How long after being resolved/closed a ticket can still be reopened, and when a resolved one auto-closes. */
    public static final int REOPEN_WINDOW_DAYS = 7;

    private TicketTransitions() {}

    /** Who is moving the ticket: the rules differ for each. */
    public enum Mover { ADMIN, STAFF, CUSTOMER }

    /**
     * Whether a status change through {@code setStatus} is allowed. Ignores the reopen window
     * (see {@link #reopenExpired}), which applies to everyone but the Admin.
     */
    public static boolean canMove(Mover who, TicketStatus from, TicketStatus to) {
        if (from == to || to == TicketStatus.ON_HOLD) return false;
        return targets(who, from).contains(to);
    }

    /**
     * Whether priority, requester, assignee, attachments and public replies can change. Always for
     * the Admin; for other staff only while work is open. (Customers have their own rules.)
     */
    public static boolean canEdit(Mover who, TicketStatus status) {
        return who == Mover.ADMIN || (status != TicketStatus.RESOLVED && status != TicketStatus.CLOSED);
    }

    /** True when a resolved/closed ticket has been finished for longer than the reopen window. */
    public static boolean reopenExpired(LocalDateTime finishedAt, LocalDateTime now) {
        return finishedAt != null && finishedAt.isBefore(now.minusDays(REOPEN_WINDOW_DAYS));
    }

    /**
     * What the status dropdown offers: the current status first, then every status the API would accept,
     * plus On Hold for staff when the ticket can be put on hold (it opens the reason dialog).
     */
    public static List<TicketStatus> allowed(Mover who, TicketStatus from, LocalDateTime finishedAt, LocalDateTime now) {
        Set<TicketStatus> out = EnumSet.of(from);
        out.addAll(targets(who, from));
        if (who != Mover.CUSTOMER && (from == TicketStatus.OPEN || from == TicketStatus.IN_PROGRESS)) out.add(TicketStatus.ON_HOLD);
        if (who != Mover.ADMIN && reopenExpired(finishedAt, now)) out.remove(TicketStatus.OPEN);
        out.add(from);
        return List.copyOf(out);
    }

    private static Set<TicketStatus> targets(Mover who, TicketStatus from) {
        return switch (who) {
            case ADMIN -> adminTargets(from);
            case STAFF -> staffTargets(from);
            case CUSTOMER -> customerTargets(from);
        };
    }

    private static Set<TicketStatus> adminTargets(TicketStatus from) {
        Set<TicketStatus> out = EnumSet.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, TicketStatus.CLOSED);
        out.remove(from);
        return out;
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
