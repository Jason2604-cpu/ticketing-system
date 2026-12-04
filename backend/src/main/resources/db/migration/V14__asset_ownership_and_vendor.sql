-- =============================================================================
--  V14 - Asset ownership, "last edited by", and the provider's Vendor Name (C1)
-- =============================================================================
--
-- Company Admins can now maintain their own equipment register, so each asset records:
--   ownership        who owns the device: COMPANY (the customer), VENDOR (the service provider
--                    running this helpdesk, named in system_settings.vendor_name) or OTHER
--   ownership_other  free-text owner when ownership = OTHER (e.g. "Leased from Dell")
--   updated_by_id    who last created/edited it, so staff can see a customer's changes
-- Existing assets become COMPANY.
--
-- system_settings is a single-row table (id = 1) for provider-wide settings edited by an Admin.

ALTER TABLE assets
    ADD COLUMN IF NOT EXISTS ownership varchar(20) NOT NULL DEFAULT 'COMPANY',
    ADD COLUMN IF NOT EXISTS ownership_other varchar(120),
    ADD COLUMN IF NOT EXISTS updated_by_id bigint;

ALTER TABLE assets DROP CONSTRAINT IF EXISTS ck_assets_ownership;
ALTER TABLE assets
    ADD CONSTRAINT ck_assets_ownership CHECK (ownership IN ('COMPANY', 'VENDOR', 'OTHER'));

ALTER TABLE assets DROP CONSTRAINT IF EXISTS fk_assets_updated_by;
ALTER TABLE assets
    ADD CONSTRAINT fk_assets_updated_by FOREIGN KEY (updated_by_id) REFERENCES users (id) ON DELETE SET NULL;

CREATE TABLE IF NOT EXISTS system_settings (
    id          smallint     PRIMARY KEY CHECK (id = 1),
    vendor_name varchar(120),
    updated_at  timestamp    NOT NULL DEFAULT now()
);

INSERT INTO system_settings (id, vendor_name) VALUES (1, NULL) ON CONFLICT (id) DO NOTHING;
