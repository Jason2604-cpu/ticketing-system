package com.konohahelpdesk.dto.audit;

import com.konohahelpdesk.model.audit.AuditLevel;

import java.time.LocalDateTime;

/**
 * One row of a Company Admin's audit log. Narrower than {@link AuditEventResponse} on purpose:
 * support-team members appear by name only (no email, no IP address), and details have any
 * address that isn't one of the company's own users taken out.
 *
 * @param actorType SUPPORT, COMPANY_ADMIN, MEMBER or SYSTEM; UNKNOWN for a sign-in attempt with
 *                  no account behind it at the time
 */
public record CompanyAuditEventResponse(
    Long id,
    String action,
    String category,
    AuditLevel level,
    String actorName,
    String actorEmail,
    String actorType,
    String details,
    String ipAddress,
    LocalDateTime createdAt
) {}
