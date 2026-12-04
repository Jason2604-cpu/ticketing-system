-- =============================================================================
--  V13 - Email preference for SLA breach alerts (staff)
-- =============================================================================
--
-- Engineers and admins can turn off the "[SLA BREACH]" emails (the noisiest ones) without turning
-- off all email. The in-app bell is unaffected. Existing users keep getting them (default true).
-- Read in SlaBreachRecorder together with the master notify_email switch.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS notify_on_sla_breach boolean NOT NULL DEFAULT true;
