package com.konohahelpdesk.service.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The audit actions a Company Admin may see about their own company, by category.
 *
 * AN ALLOW-LIST ON PURPOSE. Everything not named here (plans, subscriptions, roles, templates, the
 * knowledge base, contracts, media, the vendor settings) is the support team's business and never
 * gets a company tag, so a new action added somewhere in the app stays staff-only until someone
 * decides here that customers should see it.
 */
public final class CompanyAuditCatalog {

    public enum Category { TICKETS, TEAM, ASSETS, AUTOMATION, SECURITY }

    private static final Map<String, Category> ACTIONS = new LinkedHashMap<>();

    static {
        for (String a : new String[] {
            "TICKET_CREATED", "TICKET_CREATED_FROM_CONTRACT", "TICKET_STATUS", "TICKET_ASSIGNED",
            "TICKET_PRIORITY", "TICKET_ON_HOLD", "TICKET_RESUMED", "TICKET_REQUESTER_CHANGED",
            "TICKET_AUTO_CLOSED", "TICKET_COMMENT_ADDED" }) ACTIONS.put(a, Category.TICKETS);
        for (String a : new String[] {
            "USER_CREATED", "USER_STATUS_CHANGED", "USER_DELETED", "USER_ROLE_CHANGED",
            "TEAM_MEMBER_INVITED", "TEAM_MEMBER_STATUS", "TEAM_MEMBER_ADMIN_TOGGLED",
            "ACCOUNT_ACTIVATED", "PROFILE_UPDATED" }) ACTIONS.put(a, Category.TEAM);
        for (String a : new String[] {
            "ASSET_CREATED", "ASSET_UPDATED", "ASSET_DELETED",
            "ASSET_GROUP_CREATED", "ASSET_GROUP_UPDATED", "ASSET_GROUP_DELETED" }) ACTIONS.put(a, Category.ASSETS);
        ACTIONS.put("AUTOMATION_SETTINGS_UPDATED", Category.AUTOMATION);
        for (String a : new String[] {
            "LOGIN_SUCCESS", "LOGIN_FAILED", "LOGIN_LOCKED", "LOGIN_REFUSED", "LOGOUT",
            "PASSWORD_CHANGED", "PASSWORD_CHANGE_FAILED", "PASSWORD_RESET_SENT",
            "PASSWORD_RESET_COMPLETED", "PASSWORD_RESET_REQUESTED_INACTIVE" }) ACTIONS.put(a, Category.SECURITY);
    }

    private CompanyAuditCatalog() {}

    public static boolean includes(String action) {
        return action != null && ACTIONS.containsKey(action);
    }

    public static Category categoryOf(String action) {
        return ACTIONS.get(action);
    }

    public static Set<String> actions() {
        return ACTIONS.keySet();
    }

    public static Set<String> actionsIn(Category c) {
        return ACTIONS.entrySet().stream().filter(e -> e.getValue() == c).map(Map.Entry::getKey)
            .collect(Collectors.toUnmodifiableSet());
    }
}
