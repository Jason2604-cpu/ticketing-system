package com.konohahelpdesk.dto.audit;

import java.time.LocalDateTime;
import java.util.List;

/** A page of a company's audit log, and the date it starts from (the company's creation). */
public record CompanyAuditPageResponse(
    List<CompanyAuditEventResponse> events,
    long totalElements,
    int totalPages,
    int page,
    int size,
    LocalDateTime since
) {}
