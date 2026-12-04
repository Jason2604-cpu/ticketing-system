package com.konohahelpdesk.controller.audit;

import com.konohahelpdesk.dto.audit.CompanyAuditPageResponse;
import com.konohahelpdesk.security.CurrentUser;
import com.konohahelpdesk.service.audit.CompanyAuditCatalog;
import com.konohahelpdesk.service.audit.CompanyAuditService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The Company Admin's own audit log. Read-only; the service pins it to their company. */
@RestController
@RequestMapping("/api/company-audit")
@PreAuthorize("hasRole('CUSTOMER_ADMIN')")
public class CompanyAuditController {

    private final CompanyAuditService audit;
    private final CurrentUser currentUser;

    public CompanyAuditController(CompanyAuditService audit, CurrentUser currentUser) {
        this.audit = audit;
        this.currentUser = currentUser;
    }

    @GetMapping
    public ResponseEntity<CompanyAuditPageResponse> list(
            @RequestParam(required = false) CompanyAuditCatalog.Category category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(audit.page(currentUser.get(),
            new CompanyAuditService.Filters(category, from, to, q), page, size));
    }
}
