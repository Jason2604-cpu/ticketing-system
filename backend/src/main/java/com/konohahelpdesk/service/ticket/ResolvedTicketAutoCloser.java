package com.konohahelpdesk.service.ticket;

import com.konohahelpdesk.repository.ticket.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Closes tickets that have sat Resolved for the whole reopen window (7 days) without the customer
 * closing or reopening them. Staff can't close a resolved ticket themselves (TicketTransitions), so
 * without this a customer who never answers would leave it Resolved for ever.
 *
 * Runs only where scheduling is on (SchedulingConfig: one replica). Each ticket closes in its own
 * transaction (TicketService.autoClose), which re-checks eligibility, so a customer reopening it at
 * the same moment wins and one bad row can't stop the rest.
 */
@Component
public class ResolvedTicketAutoCloser {

    private static final Logger log = LoggerFactory.getLogger(ResolvedTicketAutoCloser.class);
    private static final int BATCH = 200;

    private final TicketRepository tickets;
    private final TicketService ticketService;

    public ResolvedTicketAutoCloser(TicketRepository tickets, TicketService ticketService) {
        this.tickets = tickets;
        this.ticketService = ticketService;
    }

    @Scheduled(fixedDelayString = "${app.tickets.auto-close-interval-ms:3600000}",
               initialDelayString = "${app.tickets.auto-close-initial-delay-ms:120000}")
    public void sweep() {
        try {
            int closed = runOnce(LocalDateTime.now());
            if (closed > 0) log.info("Auto-closed {} resolved ticket(s)", closed);
        } catch (RuntimeException e) {
            log.error("Resolved-ticket auto-close failed: {}", e.getMessage(), e);
        }
    }

    /** One pass; returns how many tickets were closed. */
    public int runOnce(LocalDateTime now) {
        LocalDateTime cutoff = now.minusDays(TicketTransitions.REOPEN_WINDOW_DAYS);
        List<Long> ids = tickets.findResolvedBefore(cutoff, PageRequest.of(0, BATCH));
        int closed = 0;
        for (Long id : ids) {
            try {
                if (ticketService.autoClose(id, now)) closed++;
            } catch (RuntimeException e) {
                log.warn("Could not auto-close ticket #{}: {}", id, e.getMessage());
            }
        }
        return closed;
    }
}
