package com.konohahelpdesk.model.asset;

/**
 * Who owns a device — not who uses it (that is {@link AssetAssignment} / {@code Asset.owner}).
 * COMPANY = the customer company; VENDOR = the service provider running this helpdesk (its name
 * comes from the Administrator settings, SystemSettings.vendorName); OTHER = free text.
 */
public enum AssetOwnership {
    COMPANY, VENDOR, OTHER
}
