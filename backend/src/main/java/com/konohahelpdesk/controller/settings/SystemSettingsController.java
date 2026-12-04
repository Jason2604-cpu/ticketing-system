package com.konohahelpdesk.controller.settings;

import com.konohahelpdesk.dto.settings.SystemSettingsDto;
import com.konohahelpdesk.service.settings.SystemSettingsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Administrator settings. Reading is open to any signed-in user (the asset form shows the vendor's
 * name as an "Owned by" choice); only an Admin can change them.
 */
@RestController
@RequestMapping("/api/settings")
public class SystemSettingsController {

    private final SystemSettingsService settings;

    public SystemSettingsController(SystemSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SystemSettingsDto> get() {
        return ResponseEntity.ok(settings.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SystemSettingsDto> update(@Valid @RequestBody SystemSettingsDto req) {
        return ResponseEntity.ok(settings.update(req));
    }
}
