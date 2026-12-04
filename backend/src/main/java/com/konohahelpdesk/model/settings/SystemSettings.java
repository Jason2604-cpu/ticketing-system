package com.konohahelpdesk.model.settings;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Provider-wide settings edited by an Admin. A single row, id = 1 (V14). */
@Entity
@Table(name = "system_settings")
public class SystemSettings {

    public static final short ID = 1;

    @Id
    private Short id = ID;

    /** The service provider's name, shown as the "Vendor" owner of assets. */
    @Column(name = "vendor_name", length = 120)
    private String vendorName;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate @PrePersist
    protected void touch() { updatedAt = LocalDateTime.now(); }

    public Short getId() { return id; }
    public String getVendorName() { return vendorName; }
    public void setVendorName(String vendorName) { this.vendorName = vendorName; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
