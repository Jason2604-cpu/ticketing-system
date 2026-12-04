package com.konohahelpdesk.service.audit;

import com.konohahelpdesk.config.AppProperties;
import com.konohahelpdesk.dto.audit.CompanyAuditEventResponse;
import com.konohahelpdesk.dto.audit.CompanyAuditPageResponse;
import com.konohahelpdesk.exception.ResourceNotFoundException;
import com.konohahelpdesk.model.audit.AuditEvent;
import com.konohahelpdesk.model.company.Company;
import com.konohahelpdesk.model.user.Roles;
import com.konohahelpdesk.model.user.User;
import com.konohahelpdesk.repository.audit.AuditEventRepository;
import com.konohahelpdesk.repository.company.CompanyRepository;
import com.konohahelpdesk.repository.user.UserRepository;
import com.konohahelpdesk.service.subscription.CompanySubscriptionService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The Company Admin's audit log (M2): what happened to their company's tickets, team, assets and
 * automation, and their own users' sign-in and security events. Enterprise plans only
 * (AUDIT_LOGS); company members never.
 *
 * What a Company Admin does NOT get, whatever the row says:
 *  - another company's rows, or any action outside {@link CompanyAuditCatalog};
 *  - a support-team member's email or IP address (they appear as "Support team");
 *  - addresses in the details that aren't their own users';
 *  - the text of an internal note (the event says one was added, never what it says);
 *  - anything from before the company was created.
 *
 * Search covers who and what only, not the stored details or IPs: matching hidden text would
 * let a search reveal what the screen leaves out.
 */
@Service
public class CompanyAuditService {

    public static final String FEATURE = "AUDIT_LOGS";
    private static final Pattern EMAIL_IN_ANGLES = Pattern.compile("\\s*<([^<>\\s]+@[^<>\\s]+)>");
    private static final Set<String> STAFF_ROLES = Set.of(Roles.ADMIN.name(), Roles.ENGINEER.name(), Roles.STAFF.name());

    private final AuditEventRepository repository;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final CompanySubscriptionService subscriptions;
    private final AppProperties.Audit cfg;

    public CompanyAuditService(AuditEventRepository repository, CompanyRepository companies, UserRepository users,
                               CompanySubscriptionService subscriptions, AppProperties props) {
        this.repository = repository;
        this.companies = companies;
        this.users = users;
        this.subscriptions = subscriptions;
        this.cfg = props.getAudit();
    }

    public record Filters(CompanyAuditCatalog.Category category, LocalDate from, LocalDate to, String q) {}

    @Transactional(readOnly = true)
    public CompanyAuditPageResponse page(User actor, Filters f, int page, int size) {
        Company company = requireCompanyAdmin(actor);
        subscriptions.requireFeature(company.getId(), FEATURE);

        int safeSize = Math.min(Math.max(size, 1), cfg.getMaxPageSize());
        Page<AuditEvent> result = repository.findAll(
            spec(company, f),
            PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

        Set<String> ownEmails = users.findByCompanyId(company.getId()).stream()
            .map(User::getEmail).filter(e -> e != null).map(e -> e.toLowerCase(Locale.ROOT))
            .collect(Collectors.toSet());

        return new CompanyAuditPageResponse(
            result.getContent().stream().map(e -> toResponse(e, ownEmails)).toList(),
            result.getTotalElements(), result.getTotalPages(), result.getNumber(), result.getSize(),
            company.getCreatedAt());
    }

    private Company requireCompanyAdmin(User actor) {
        if (actor == null || actor.getRole() != Roles.CUSTOMER_ADMIN || actor.getCompany() == null) {
            throw new AccessDeniedException("The audit log is available to your Company Admin");
        }
        return companies.findById(actor.getCompany().getId())
            .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    }

    private Specification<AuditEvent> spec(Company company, Filters f) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            and.add(cb.equal(root.get("companyId"), company.getId()));
            Set<String> actions = f.category() == null ? CompanyAuditCatalog.actions() : CompanyAuditCatalog.actionsIn(f.category());
            and.add(root.get("action").in(actions));
            if (company.getCreatedAt() != null) {
                and.add(cb.greaterThanOrEqualTo(root.get("createdAt"), company.getCreatedAt()));
            }
            if (f.from() != null) {
                and.add(cb.greaterThanOrEqualTo(root.get("createdAt"), f.from().atStartOfDay()));
            }
            if (f.to() != null) {
                and.add(cb.lessThan(root.get("createdAt"), f.to().plusDays(1).atStartOfDay()));
            }
            if (f.q() != null && !f.q().isBlank()) {
                String like = "%" + f.q().trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                and.add(cb.or(
                    cb.like(cb.lower(root.get("actorName")), like, '\\'),
                    cb.like(cb.lower(root.get("action")), like, '\\')));
            }
            return cb.and(and.toArray(new Predicate[0]));
        };
    }

    CompanyAuditEventResponse toResponse(AuditEvent e, Set<String> ownEmails) {
        String role = e.getActorRole();
        boolean staff = role != null && STAFF_ROLES.contains(role);
        String type;
        if (staff) type = "SUPPORT";
        else if (Roles.CUSTOMER_ADMIN.name().equals(role)) type = "COMPANY_ADMIN";
        else if (Roles.CUSTOMER.name().equals(role)) type = "MEMBER";
        else if (e.getActorId() == null && e.getActorEmail() != null) type = "UNKNOWN";
        else type = "SYSTEM";

        String email = e.getActorEmail();
        boolean ownEmail = email != null && ownEmails.contains(email.toLowerCase(Locale.ROOT));
        return new CompanyAuditEventResponse(
            e.getId(),
            e.getAction(),
            CompanyAuditCatalog.categoryOf(e.getAction()).name(),
            e.getLevel(),
            staff ? e.getActorName() + " (Support team)" : e.getActorName(),
            staff ? null : (ownEmail || "UNKNOWN".equals(type) ? email : null),
            type,
            scrub(e.getDetails(), ownEmails),
            staff ? null : e.getIpAddress(),
            e.getCreatedAt());
    }

    /** Removes "&lt;address&gt;" for anyone who isn't one of the company's own users. */
    static String scrub(String details, Set<String> ownEmails) {
        if (details == null || details.isBlank()) return details;
        Matcher m = EMAIL_IN_ANGLES.matcher(details);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            boolean own = ownEmails.contains(m.group(1).toLowerCase(Locale.ROOT));
            m.appendReplacement(out, Matcher.quoteReplacement(own ? m.group(0) : ""));
        }
        m.appendTail(out);
        return out.toString();
    }
}
