package com.konohahelpdesk.service.audit;

import com.konohahelpdesk.model.user.User;
import com.konohahelpdesk.repository.ticket.TicketRepository;
import com.konohahelpdesk.repository.user.UserRepository;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out which customer company an audit event concerns, so it can appear in that company's
 * log. Same rules as the V16 backfill:
 *
 *  1. Only actions in {@link CompanyAuditCatalog}; anything else gets no company.
 *  2. Ticket events: the ticket's company ("#12 · ..." or "ticketId=12").
 *  3. Asset and automation events: the company id they carry.
 *  4. Otherwise a customer-side actor's own company, or the customer user the event names
 *     ("Jane &lt;jane@acme.com&gt;"), or the address a failed sign-in tried.
 *
 * A staff member's own sign-ins, password changes and profile edits never match rule 4, because
 * staff have no company: that is what keeps failed STAFF logins out of every customer's log.
 */
@Component
public class AuditCompanyResolver {

    private static final Pattern TICKET = Pattern.compile("^#(\\d{1,18})|\\bticketId=(\\d{1,18})");
    private static final Pattern COMPANY = Pattern.compile("\\bcompany(?:Id)?=(\\d{1,18})");
    private static final Pattern EMAIL = Pattern.compile("<([^<>\\s]+@[^<>\\s]+)>");

    private final TicketRepository tickets;
    private final UserRepository users;

    public AuditCompanyResolver(TicketRepository tickets, UserRepository users) {
        this.tickets = tickets;
        this.users = users;
    }

    public Long resolve(String action, String details, User actor, String attemptedEmail) {
        CompanyAuditCatalog.Category category = CompanyAuditCatalog.categoryOf(action);
        if (category == null) return null;
        String d = details == null ? "" : details;

        switch (category) {
            case TICKETS -> {
                Matcher m = TICKET.matcher(d);
                if (!m.find()) return null;
                return tickets.findCompanyIdById(Long.valueOf(m.group(1) != null ? m.group(1) : m.group(2))).orElse(null);
            }
            case ASSETS, AUTOMATION -> {
                Matcher m = COMPANY.matcher(d);
                return m.find() ? Long.valueOf(m.group(1)) : null;
            }
            default -> {
                if (actor != null && actor.getRole() != null && actor.getRole().isCustomerSide()) {
                    return actor.getCompany() == null ? null : actor.getCompany().getId();
                }
                Matcher m = EMAIL.matcher(d);
                String email = m.find() ? m.group(1) : attemptedEmail;
                return customerCompanyOf(email);
            }
        }
    }

    private Long customerCompanyOf(String email) {
        if (email == null || email.isBlank()) return null;
        // Deleted accounts included: "USER_DELETED" is about one.
        return users.findFirstByEmailIgnoreCaseOrderByIdDesc(email.trim())
            .filter(u -> u.getRole() != null && u.getRole().isCustomerSide() && u.getCompany() != null)
            .map(u -> u.getCompany().getId())
            .orElse(null);
    }
}
