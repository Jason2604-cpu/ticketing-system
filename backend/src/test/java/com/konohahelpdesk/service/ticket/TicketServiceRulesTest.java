package com.konohahelpdesk.service.ticket;

import com.konohahelpdesk.config.AppProperties;
import com.konohahelpdesk.dto.ticket.CommentRequest;
import com.konohahelpdesk.exception.BusinessRuleException;
import com.konohahelpdesk.mail.MailService;
import com.konohahelpdesk.model.company.Company;
import com.konohahelpdesk.model.ticket.Ticket;
import com.konohahelpdesk.model.ticket.TicketComment;
import com.konohahelpdesk.model.ticket.TicketPriority;
import com.konohahelpdesk.model.ticket.TicketStatus;
import com.konohahelpdesk.model.user.Roles;
import com.konohahelpdesk.model.user.User;
import com.konohahelpdesk.model.user.UserStatus;
import com.konohahelpdesk.repository.company.CompanyRepository;
import com.konohahelpdesk.repository.ticket.TicketCommentRepository;
import com.konohahelpdesk.repository.ticket.TicketRepository;
import com.konohahelpdesk.repository.user.UserRepository;
import com.konohahelpdesk.security.AuditLogger;
import com.konohahelpdesk.service.company.BusinessCalendar;
import com.konohahelpdesk.service.company.EngineerAssignmentService;
import com.konohahelpdesk.service.media.MediaStorageService;
import com.konohahelpdesk.service.notification.NotificationService;
import com.konohahelpdesk.service.subscription.CompanySubscriptionService;
import com.konohahelpdesk.service.subscription.QuotaAlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * TicketService access and lifecycle rules from the 30 Nov review, without a database:
 * M1 (members see only their own tickets), E2 (staff transitions), G4 (resolved is read-only for
 * staff, a customer reply reopens, auto-close after 7 days).
 */
class TicketServiceRulesTest {

    private final TicketRepository tickets = mock(TicketRepository.class);
    private final TicketCommentRepository comments = mock(TicketCommentRepository.class);
    private final EngineerAssignmentService assignments = mock(EngineerAssignmentService.class);
    private final MailService mail = mock(MailService.class);
    private TicketService service;

    private Company kenji, other;
    private User admin, engineer, companyAdmin, member, colleague, outsider, defaultStaff;

    private static long ids = 1;

    private static <T> T withId(T entity) {
        ReflectionTestUtils.setField(entity, "id", ids++);
        return entity;
    }

    private static User user(Roles role, Company company) {
        User u = withId(new User());
        u.setRole(role);
        u.setCompany(company);
        u.setStatus(UserStatus.ACTIVE);
        u.setFirstName("F" + u.getId());
        u.setLastName("L");
        u.setEmail("u" + u.getId() + "@example.test");
        return u;
    }

    @BeforeEach
    void setUp() {
        service = new TicketService(tickets, comments, mock(CompanyRepository.class), mock(UserRepository.class),
            mock(CompanySubscriptionService.class), mock(QuotaAlertService.class), mock(SlaCalculator.class),
            mock(BusinessCalendar.class), mock(MediaStorageService.class), assignments,
            mock(NotificationService.class), mail, mock(AuditLogger.class), new AppProperties());
        kenji = withId(new Company());
        kenji.setName("Kenji Corp");
        other = withId(new Company());
        other.setName("AA Company");
        admin = user(Roles.ADMIN, null);
        engineer = user(Roles.ENGINEER, null);
        companyAdmin = user(Roles.CUSTOMER_ADMIN, kenji);
        member = user(Roles.CUSTOMER, kenji);
        colleague = user(Roles.CUSTOMER, kenji);
        outsider = user(Roles.CUSTOMER_ADMIN, other);
        defaultStaff = user(Roles.STAFF, null);
        when(tickets.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
        when(comments.save(any(TicketComment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Ticket ticket(User createdBy, User requester, TicketStatus status) {
        Ticket t = withId(new Ticket());
        t.setTitle("Printer");
        t.setDescription("Broken");
        t.setCompany(kenji);
        t.setCreatedBy(createdBy);
        t.setRequester(requester);
        t.setStatus(status);
        t.setPriority(TicketPriority.MEDIUM);
        if (status == TicketStatus.RESOLVED) t.setResolvedAt(LocalDateTime.now().minusDays(1));
        when(tickets.findById(t.getId())).thenReturn(Optional.of(t));
        return t;
    }

    private static CommentRequest comment(String body, boolean internal) {
        CommentRequest r = new CommentRequest();
        r.setBody(body);
        r.setInternal(internal);
        return r;
    }

    // ── M1: who can see a ticket ─────────────────────────────────────────────

    @Test
    void memberSeesOnlyTicketsTheyRaisedOrAreRequesterOf() {
        Ticket own = ticket(member, member, TicketStatus.OPEN);
        Ticket forMe = ticket(engineer, member, TicketStatus.OPEN);
        Ticket colleagues = ticket(colleague, colleague, TicketStatus.OPEN);
        Ticket companyLevel = ticket(engineer, null, TicketStatus.OPEN);

        assertTrue(service.canAccess(member, own.getId()));
        assertTrue(service.canAccess(member, forMe.getId()));
        assertFalse(service.canAccess(member, colleagues.getId()));
        assertFalse(service.canAccess(member, companyLevel.getId()));
    }

    @Test
    void companyAdminSeesEveryTicketOfTheirCompanyOnly() {
        Ticket colleagues = ticket(colleague, colleague, TicketStatus.OPEN);
        Ticket companyLevel = ticket(engineer, null, TicketStatus.OPEN);
        assertTrue(service.canAccess(companyAdmin, colleagues.getId()));
        assertTrue(service.canAccess(companyAdmin, companyLevel.getId()));
        assertFalse(service.canAccess(outsider, colleagues.getId()));
    }

    @Test
    void staffScope() {
        Ticket t = ticket(member, member, TicketStatus.OPEN);
        assertTrue(service.canAccess(admin, t.getId()));
        when(assignments.companyIdsForEngineer(engineer.getId())).thenReturn(List.of(other.getId()));
        assertFalse(service.canAccess(engineer, t.getId()));
        when(assignments.companyIdsForEngineer(engineer.getId())).thenReturn(List.of(kenji.getId()));
        assertTrue(service.canAccess(engineer, t.getId()));
        assertFalse(service.canAccess(defaultStaff, t.getId()));
    }

    @Test
    void memberOpeningAColleaguesTicketGetsNotFound() {
        Ticket colleagues = ticket(colleague, colleague, TicketStatus.OPEN);
        assertThrows(com.konohahelpdesk.exception.ResourceNotFoundException.class, () -> service.get(member, colleagues.getId()));
        assertThrows(com.konohahelpdesk.exception.ResourceNotFoundException.class,
            () -> service.comment(member, colleagues.getId(), comment("hi", false)));
    }

    // ── E2: staff transitions ────────────────────────────────────────────────

    @Test
    void engineerCannotCloseOrReopenAnInProgressTicket() {
        when(assignments.companyIdsForEngineer(any())).thenReturn(List.of());
        Ticket t = ticket(member, member, TicketStatus.IN_PROGRESS);
        assertThrows(BusinessRuleException.class, () -> service.setStatus(engineer, t.getId(), TicketStatus.CLOSED));
        assertThrows(BusinessRuleException.class, () -> service.setStatus(engineer, t.getId(), TicketStatus.OPEN));
        assertEquals(TicketStatus.IN_PROGRESS, t.getStatus());
    }

    @Test
    void engineerResolvesAndCustomerCloses() {
        Ticket t = ticket(member, member, TicketStatus.IN_PROGRESS);
        service.setStatus(engineer, t.getId(), TicketStatus.RESOLVED);
        assertEquals(TicketStatus.RESOLVED, t.getStatus());
        assertNotNull(t.getResolvedAt());
        // The requester gets the "resolved" email (E6a), on by default.
        verify(mail).send(eq(member.getEmail()), any(), any());

        service.setStatus(member, t.getId(), TicketStatus.CLOSED);
        assertEquals(TicketStatus.CLOSED, t.getStatus());
    }

    @Test
    void customerCannotResolveTheirOwnOpenTicket() {
        Ticket t = ticket(member, member, TicketStatus.IN_PROGRESS);
        assertThrows(AccessDeniedException.class, () -> service.setStatus(member, t.getId(), TicketStatus.RESOLVED));
    }

    // ── G4: resolved is read-only for engineers (the Admin can override) ──────────────────────────────────

    @Test
    void engineerCannotChangeAResolvedTicket() {
        Ticket t = ticket(member, member, TicketStatus.RESOLVED);
        assertThrows(BusinessRuleException.class, () -> service.setStatus(engineer, t.getId(), TicketStatus.IN_PROGRESS));
        assertThrows(BusinessRuleException.class, () -> service.setStatus(engineer, t.getId(), TicketStatus.CLOSED));
        assertThrows(BusinessRuleException.class, () -> service.setPriority(engineer, t.getId(), TicketPriority.CRITICAL));
        assertThrows(BusinessRuleException.class, () -> service.assign(engineer, t.getId(), null));
        assertThrows(BusinessRuleException.class, () -> service.changeRequester(engineer, t.getId(), null));
        assertThrows(BusinessRuleException.class, () -> service.comment(engineer, t.getId(), comment("public", false)));
        assertThrows(BusinessRuleException.class, () -> service.removeAttachment(engineer, t.getId(), "x"));
        assertEquals(TicketStatus.RESOLVED, t.getStatus());
        assertEquals(TicketPriority.MEDIUM, t.getPriority());
    }

    @Test
    void adminCanStillChangeAResolvedTicket() {
        Ticket t = ticket(member, member, TicketStatus.RESOLVED);
        t.setResolvedAt(LocalDateTime.now().minusDays(30));   // past the customer's reopen window
        service.setPriority(admin, t.getId(), TicketPriority.CRITICAL);
        assertEquals(TicketPriority.CRITICAL, t.getPriority());
        service.setStatus(admin, t.getId(), TicketStatus.OPEN);
        assertEquals(TicketStatus.OPEN, t.getStatus());
        assertNull(t.getResolvedAt());

        Ticket closed = ticket(member, member, TicketStatus.CLOSED);
        closed.setClosedAt(LocalDateTime.now());
        service.setStatus(admin, closed.getId(), TicketStatus.IN_PROGRESS);
        assertEquals(TicketStatus.IN_PROGRESS, closed.getStatus());
        assertNull(closed.getClosedAt());
    }

    @Test
    void staffCanStillAddAnInternalNoteToAResolvedTicket() {
        Ticket t = ticket(member, member, TicketStatus.RESOLVED);
        service.comment(admin, t.getId(), comment("follow up next week", true));
        verify(comments).save(argThat(c -> c.isInternal() && "follow up next week".equals(c.getBody())));
        assertEquals(TicketStatus.RESOLVED, t.getStatus());
    }

    @Test
    void customerReplyReopensAResolvedTicket() {
        Ticket t = ticket(member, member, TicketStatus.RESOLVED);
        t.setAssignee(engineer);
        service.comment(member, t.getId(), comment("Still broken", false));
        assertEquals(TicketStatus.IN_PROGRESS, t.getStatus());
        assertNull(t.getResolvedAt());

        Ticket unassigned = ticket(member, member, TicketStatus.RESOLVED);
        service.comment(member, unassigned.getId(), comment("Still broken", false));
        assertEquals(TicketStatus.OPEN, unassigned.getStatus());
    }

    @Test
    void customerReplyAfterTheReopenWindowIsRefused() {
        Ticket t = ticket(member, member, TicketStatus.RESOLVED);
        t.setResolvedAt(LocalDateTime.now().minusDays(8));
        assertThrows(BusinessRuleException.class, () -> service.comment(member, t.getId(), comment("Still broken", false)));
        assertThrows(BusinessRuleException.class, () -> service.setStatus(member, t.getId(), TicketStatus.OPEN));
    }

    @Test
    void autoCloseOnlyAfterSevenDaysResolved() {
        LocalDateTime now = LocalDateTime.now();
        Ticket old = ticket(member, member, TicketStatus.RESOLVED);
        old.setResolvedAt(now.minusDays(8));
        Ticket recent = ticket(member, member, TicketStatus.RESOLVED);
        recent.setResolvedAt(now.minusDays(6));
        Ticket reopened = ticket(member, member, TicketStatus.IN_PROGRESS);

        assertTrue(service.autoClose(old.getId(), now));
        assertEquals(TicketStatus.CLOSED, old.getStatus());
        assertEquals(now, old.getClosedAt());
        assertFalse(service.autoClose(recent.getId(), now));
        assertEquals(TicketStatus.RESOLVED, recent.getStatus());
        assertFalse(service.autoClose(reopened.getId(), now));
    }

    @Test
    void detailResponseCarriesTheAllowedStatuses() {
        Ticket t = ticket(member, member, TicketStatus.IN_PROGRESS);
        assertEquals(List.of(TicketStatus.IN_PROGRESS, TicketStatus.ON_HOLD, TicketStatus.RESOLVED),
            service.get(engineer, t.getId()).getAllowedStatuses());
        assertEquals(List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS, TicketStatus.ON_HOLD, TicketStatus.RESOLVED, TicketStatus.CLOSED),
            service.get(admin, t.getId()).getAllowedStatuses());
        assertEquals(List.of(TicketStatus.IN_PROGRESS), service.get(member, t.getId()).getAllowedStatuses());
    }
}
