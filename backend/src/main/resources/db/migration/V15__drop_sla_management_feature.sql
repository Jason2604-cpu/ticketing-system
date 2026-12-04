-- G5 (30 Nov review): SLA Management is no longer a plan feature. Every customer sees their SLA
-- deadlines; plans differ by how fast their targets are (plan_sla_configurations), not by a switch.
-- The feature row and every plan/company reference to it go, so no plan editor offers it again.
DELETE FROM plan_features
 WHERE feature_id IN (SELECT id FROM features WHERE feature_code = 'SLA_MANAGEMENT');
DELETE FROM company_subscription_feature_overrides
 WHERE feature_id IN (SELECT id FROM features WHERE feature_code = 'SLA_MANAGEMENT');
DELETE FROM features WHERE feature_code = 'SLA_MANAGEMENT';
