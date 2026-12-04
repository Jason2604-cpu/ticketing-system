package com.konohahelpdesk.service.audit;

import com.konohahelpdesk.config.AppProperties;
import com.konohahelpdesk.dto.audit.CompanyAuditEventResponse;
import com.konohahelpdesk.exception.FeatureNotEnabledException;
import com.konohahelpdesk.model.audit.AuditEvent;
import com.konohahelpdesk.model.company.Company;
import com.konohahelpdesk.model.user.Roles;
import com.konohahelpdesk.model.user.User;
import com.konohahelpdesk.repository.audit.AuditEventRepository;
import com.konohahelpdesk.repository.company.CompanyRepository;
import com.konohahelpdesk.repository.ticket.TicketRepository;
import com.konohahelpdesk.repository.user.UserRepository;
import com.konohahelpdesk.service.subscription.CompanySubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** M2: which events reach a company's log, and what a Company Admin is shown of them. */
class CompanyAuditTest {

    private final TicketRepository tickets = mock(TicketRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CompanySubscriptionService subscriptions = mock(CompanySubscriptionService.class);
    private AuditCompanyResolver resolver;
    private CompanyAuditService service;
    private Company kenji;
    private User companyAdmin, member, engineer;

    private static long ids = 1;

    private static User user(Roles role, Company c, String email) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", ids++);
        u.setRole(role);
        u.setCompany(c);
        u.setEmail(email);
        u.setFirstName("F");
        u.setLastName("L");
        return u;
    }

    @BeforeEach
    void setUp() {
        resolver = new AuditCompanyResolver(tickets, users);
        CompanyRepository companies = mock(CompanyRepository.class);
        service = new CompanyAuditService(mock(AuditEventRepository.class), companies, users, subscriptions, new AppProperties());
        kenji = new Company();
        ReflectionTestUtils.setField(kenji, "id", 10L);
        when(companies.findById(10L)).thenReturn(Optional.of(kenji));
        companyAdmin = user(Roles.CUSTOMER_ADMIN, kenji, "lee@kenji.test");
        member = user(Roles.CUSTOMER, kenji, "sa@kenji.test");
        engineer = user(Roles.ENGINEER, null, "eng@konoha.test");
        when(tickets.findCompanyIdById(5L)).thenReturn(Optional.of(10L));
        when(users.findFirstByEmailIgnoreCaseOrderByIdDesc("sa@kenji.test")).thenReturn(Optional.of(member));
        when(users.findFirstByEmailIgnoreCaseOrderByIdDesc("eng@konoha.test")).thenReturn(Optional.of(engineer));
    }

    // ── Tagging ──────────────────────────────────────────────────────────────

    @Test
    void ticketEventsTakeTheTicketsCompany() {
        assertEquals(10L, resolver.resolve("TICKET_STATUS", "#5 · OPEN -> RESOLVED", engineer, null));
        assertEquals(10L, resolver.resolve("TICKET_COMMENT_ADDED", "#5 · internal note", engineer, null));
        assertEquals(10L, resolver.resolve("TICKET_ASSIGNED", "ticketId=5 assignee=3", engineer, null));
        assertNull(resolver.resolve("TICKET_STATUS", "#99999999999999999999999 · x", engineer, null));
    }

    @Test
    void assetAndAutomationEventsCarryTheirCompany() {
        assertEquals(10L, resolver.resolve("ASSET_UPDATED", "assetId=4 companyId=10", companyAdmin, null));
        assertEquals(10L, resolver.resolve("AUTOMATION_SETTINGS_UPDATED", "company=10 autoAssign=true", engineer, null));
    }

    @Test
    void signInsBelongToTheCustomersCompanyNeverToStaff() {
        assertEquals(10L, resolver.resolve("LOGIN_SUCCESS", "Lee <lee@kenji.test>", companyAdmin, null));
        assertEquals(10L, resolver.resolve("LOGIN_FAILED", "email=sa@kenji.test", null, "sa@kenji.test"));
        assertNull(resolver.resolve("LOGIN_FAILED", "email=eng@konoha.test", null, "eng@konoha.test"), "staff failed login");
        assertNull(resolver.resolve("LOGIN_SUCCESS", "Eng <eng@konoha.test>", engineer, null), "staff login");
        assertNull(resolver.resolve("LOGIN_FAILED", "email=nobody@x.test", null, "nobody@x.test"));
    }

    @Test
    void teamEventsByStaffFollowTheCustomerTheyAreAbout() {
        assertEquals(10L, resolver.resolve("USER_STATUS_CHANGED", "Staff A <sa@kenji.test> · ACTIVE -> INACTIVE", engineer, null));
        assertNull(resolver.resolve("USER_CREATED", "Eng <eng@konoha.test> · role=ENGINEER", engineer, null));
    }

    @Test
    void staffOnlyActionsAreNeverTagged() {
        for (String a : new String[] { "PLAN_UPDATED", "ROLE_CREATED", "CONTRACT_UPDATED", "KB_ARTICLE_CREATED",
                                       "SUBSCRIPTION_ASSIGNED", "COMPANY_UPDATED", "SETTINGS_UPDATED", "USER_CUSTOM_ROLES_CHANGED" }) {
            assertNull(resolver.resolve(a, "companyId=10 #5 <sa@kenji.test>", companyAdmin, null), a);
        }
    }

    // ── What the Company Admin sees ──────────────────────────────────────────

    private static AuditEvent event(String action, String role, String name, String email, String details, String ip) {
        AuditEvent e = new AuditEvent();
        ReflectionTestUtils.setField(e, "id", ids++);
        e.setAction(action);
        e.setActorRole(role);
        e.setActorName(name);
        e.setActorEmail(email);
        if (role != null) e.setActorId(1L);
        e.setDetails(details);
        e.setIpAddress(ip);
        ReflectionTestUtils.setField(e, "createdAt", LocalDateTime.now());
        return e;
    }

    @Test
    void staffAppearByNameOnly() {
        CompanyAuditEventResponse r = service.toResponse(
            event("TICKET_ASSIGNED", "ENGINEER", "Eng One", "eng@konoha.test", "#5 · to Eng One <eng@konoha.test>", "10.0.0.7"),
            Set.of("lee@kenji.test"));
        assertNull(r.ipAddress());
        assertNull(r.actorEmail());
        assertEquals("SUPPORT", r.actorType());
        assertEquals("#5 · to Eng One", r.details());
    }

    @Test
    void ownUsersKeepTheirIpAndEmail() {
        CompanyAuditEventResponse r = service.toResponse(
            event("LOGIN_SUCCESS", "CUSTOMER", "Staff A", "sa@kenji.test", "Staff A <sa@kenji.test> · Customer", "203.0.113.4"),
            Set.of("sa@kenji.test"));
        assertEquals("203.0.113.4", r.ipAddress());
        assertEquals("sa@kenji.test", r.actorEmail());
        assertEquals("Staff A <sa@kenji.test> · Customer", r.details());
    }

    @Test
    void failedAttemptOnOwnUserShowsTheAttackersIp() {
        CompanyAuditEventResponse r = service.toResponse(
            event("LOGIN_FAILED", null, null, "sa@kenji.test", "email=sa@kenji.test", "198.51.100.9"),
            Set.of("sa@kenji.test"));
        assertEquals("198.51.100.9", r.ipAddress());
        assertEquals("UNKNOWN", r.actorType());
    }

    // ── Who may read it ──────────────────────────────────────────────────────

    @Test
    void onlyACompanyAdminOnAnAuditPlan() {
        var f = new CompanyAuditService.Filters(null, null, null, null);
        assertThrows(AccessDeniedException.class, () -> service.page(member, f, 0, 50));
        assertThrows(AccessDeniedException.class, () -> service.page(engineer, f, 0, 50));
        doThrow(new FeatureNotEnabledException("AUDIT_LOGS")).when(subscriptions).requireFeature(10L, "AUDIT_LOGS");
        assertThrows(FeatureNotEnabledException.class, () -> service.page(companyAdmin, f, 0, 50));
    }
}
