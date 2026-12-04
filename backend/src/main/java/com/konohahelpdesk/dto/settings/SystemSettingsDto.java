package com.konohahelpdesk.dto.settings;

import jakarta.validation.constraints.Size;

/** Request + response for the Administrator settings. */
public class SystemSettingsDto {
    @Size(max = 120, message = "Vendor name can be at most 120 characters")
    private String vendorName;

    public SystemSettingsDto() {}
    public SystemSettingsDto(String vendorName) { this.vendorName = vendorName; }

    public String getVendorName() { return vendorName; }
    public void setVendorName(String vendorName) { this.vendorName = vendorName; }
}
