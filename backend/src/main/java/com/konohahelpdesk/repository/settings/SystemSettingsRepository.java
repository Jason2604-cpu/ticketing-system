package com.konohahelpdesk.repository.settings;

import com.konohahelpdesk.model.settings.SystemSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SystemSettingsRepository extends JpaRepository<SystemSettings, Short> {
}
