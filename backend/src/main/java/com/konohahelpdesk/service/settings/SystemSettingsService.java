package com.konohahelpdesk.service.settings;

import com.konohahelpdesk.dto.settings.SystemSettingsDto;
import com.konohahelpdesk.model.settings.SystemSettings;
import com.konohahelpdesk.repository.settings.SystemSettingsRepository;
import com.konohahelpdesk.security.AuditLogger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The single SystemSettings row (created by V14; recreated here if someone deleted it). */
@Service
public class SystemSettingsService {

    private final SystemSettingsRepository repo;
    private final AuditLogger audit;

    public SystemSettingsService(SystemSettingsRepository repo, AuditLogger audit) {
        this.repo = repo;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public String vendorName() {
        return repo.findById(SystemSettings.ID).map(SystemSettings::getVendorName).orElse(null);
    }

    @Transactional(readOnly = true)
    public SystemSettingsDto get() {
        return new SystemSettingsDto(vendorName());
    }

    @Transactional
    public SystemSettingsDto update(SystemSettingsDto req) {
        SystemSettings s = repo.findById(SystemSettings.ID).orElseGet(SystemSettings::new);
        String name = req.getVendorName() == null || req.getVendorName().isBlank() ? null : req.getVendorName().trim();
        s.setVendorName(name);
        repo.save(s);
        audit.event("SETTINGS_UPDATED", "vendorName=" + (name == null ? "(none)" : name));
        return new SystemSettingsDto(name);
    }
}
