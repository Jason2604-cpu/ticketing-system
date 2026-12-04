-- M2 (30 Nov review): a company-scoped audit log for Company Admins.
-- company_id says which customer company an event concerns. It is set when the event is written
-- (AuditCompanyResolver) for the actions in CompanyAuditCatalog only, and NULL for everything else:
-- staff-only events (plans, roles, templates, KB, contracts) never get a company.
ALTER TABLE audit_events ADD COLUMN company_id bigint;
CREATE INDEX ix_audit_company_created ON audit_events (company_id, created_at);

-- Best-effort backfill of the rows written before this column existed, by the same rules as
-- AuditCompanyResolver. Unmatched rows stay NULL and are simply not shown to the company.

-- Ticket events name the ticket: "#12 · ..." (current) or "ticketId=12" (older rows).
UPDATE audit_events a SET company_id = t.company_id
  FROM tickets t
 WHERE a.company_id IS NULL
   AND a.action IN ('TICKET_CREATED','TICKET_CREATED_FROM_CONTRACT','TICKET_STATUS','TICKET_ASSIGNED',
                    'TICKET_PRIORITY','TICKET_ON_HOLD','TICKET_RESUMED','TICKET_REQUESTER_CHANGED',
                    'TICKET_AUTO_CLOSED','TICKET_COMMENT_ADDED')
   AND t.id = COALESCE(substring(a.details from '^#(\d{1,18})'), substring(a.details from 'ticketId=(\d{1,18})'))::bigint
   -- An event can't be about a ticket created after it (guards against a reset id sequence).
   AND a.created_at >= t.created_at - interval '1 minute';

-- Asset, asset-group and automation events carry the company id.
UPDATE audit_events a SET company_id = c.id
  FROM companies c
 WHERE a.company_id IS NULL
   AND a.action IN ('ASSET_CREATED','ASSET_UPDATED','ASSET_DELETED',
                    'ASSET_GROUP_CREATED','ASSET_GROUP_UPDATED','ASSET_GROUP_DELETED',
                    'AUTOMATION_SETTINGS_UPDATED')
   AND c.id = COALESCE(substring(a.details from 'companyId=(\d{1,18})'), substring(a.details from 'company=(\d{1,18})'))::bigint;

-- Older group edits named only the group ("groupId=3"): take the group's company, if it still exists.
UPDATE audit_events a SET company_id = g.company_id
  FROM asset_groups g
 WHERE a.company_id IS NULL
   AND a.action IN ('ASSET_GROUP_CREATED','ASSET_GROUP_UPDATED','ASSET_GROUP_DELETED')
   AND g.id = substring(a.details from 'groupId=(\d{1,18})')::bigint;

-- A group deleted since: its own created/deleted rows recorded the company (group ids are never reused).
UPDATE audit_events a SET company_id = sib.company_id
  FROM audit_events sib
 WHERE a.company_id IS NULL
   AND a.action = 'ASSET_GROUP_UPDATED'
   AND sib.action IN ('ASSET_GROUP_CREATED','ASSET_GROUP_DELETED')
   AND sib.company_id IS NOT NULL
   AND substring(sib.details from 'groupId=(\d{1,18})') = substring(a.details from 'groupId=(\d{1,18})');

-- Team and sign-in events: a customer-side actor's own company...
UPDATE audit_events a SET company_id = u.company_id
  FROM users u
 WHERE a.company_id IS NULL
   AND a.action IN ('USER_CREATED','USER_STATUS_CHANGED','USER_DELETED','USER_ROLE_CHANGED',
                    'TEAM_MEMBER_INVITED','TEAM_MEMBER_STATUS','TEAM_MEMBER_ADMIN_TOGGLED',
                    'ACCOUNT_ACTIVATED','PROFILE_UPDATED','LOGIN_SUCCESS','LOGIN_FAILED','LOGIN_LOCKED',
                    'LOGIN_REFUSED','LOGOUT','PASSWORD_CHANGED','PASSWORD_CHANGE_FAILED',
                    'PASSWORD_RESET_SENT','PASSWORD_RESET_COMPLETED','PASSWORD_RESET_REQUESTED_INACTIVE')
   AND a.actor_role IN ('CUSTOMER','CUSTOMER_ADMIN')
   AND u.id = a.actor_id;

-- ...otherwise the customer user the details name ("Jane <jane@acme.com>"), or the address a
-- failed sign-in tried.
UPDATE audit_events a SET company_id = u.company_id
  FROM users u
 WHERE a.company_id IS NULL
   AND a.action IN ('USER_CREATED','USER_STATUS_CHANGED','USER_DELETED','USER_ROLE_CHANGED',
                    'TEAM_MEMBER_INVITED','TEAM_MEMBER_STATUS','TEAM_MEMBER_ADMIN_TOGGLED',
                    'ACCOUNT_ACTIVATED','PROFILE_UPDATED','LOGIN_SUCCESS','LOGIN_FAILED','LOGIN_LOCKED',
                    'LOGIN_REFUSED','LOGOUT','PASSWORD_CHANGED','PASSWORD_CHANGE_FAILED',
                    'PASSWORD_RESET_SENT','PASSWORD_RESET_COMPLETED','PASSWORD_RESET_REQUESTED_INACTIVE')
   AND u.role IN ('CUSTOMER','CUSTOMER_ADMIN')
   AND u.company_id IS NOT NULL
   AND lower(u.email) = lower(COALESCE(substring(a.details from '<([^<> ]+@[^<> ]+)>'),
                                       CASE WHEN a.actor_id IS NULL THEN a.actor_email END));
