package com.konohahelpdesk.service.asset;

import com.konohahelpdesk.config.AppProperties;
import com.konohahelpdesk.dto.asset.AssetGroupRequest;
import com.konohahelpdesk.dto.asset.AssetRequest;
import com.konohahelpdesk.dto.asset.AssetResponse;
import com.konohahelpdesk.exception.BusinessRuleException;
import com.konohahelpdesk.exception.FeatureNotEnabledException;
import com.konohahelpdesk.model.asset.Asset;
import com.konohahelpdesk.model.asset.AssetGroup;
import com.konohahelpdesk.model.asset.AssetOwnership;
import com.konohahelpdesk.model.company.Company;
import com.konohahelpdesk.model.user.Roles;
import com.konohahelpdesk.model.user.User;
import com.konohahelpdesk.model.user.UserStatus;
import com.konohahelpdesk.repository.asset.AssetGroupRepository;
import com.konohahelpdesk.repository.asset.AssetRepository;
import com.konohahelpdesk.repository.company.CompanyRepository;
import com.konohahelpdesk.repository.contract.ServiceContractRepository;
import com.konohahelpdesk.repository.user.UserRepository;
import com.konohahelpdesk.security.AuditLogger;
import com.konohahelpdesk.security.CurrentUser;
import com.konohahelpdesk.service.company.CompanyScope;
import com.konohahelpdesk.service.company.EngineerAssignmentService;
import com.konohahelpdesk.service.settings.SystemSettingsService;
import com.konohahelpdesk.service.subscription.CompanySubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * C1 from the 30 Nov review: a Company Admin maintains their own company's equipment and asset
 * groups (when the plan has Asset Management), members never do, and each save records who made it
 * and who owns the kit.
 */
class AssetWriteRulesTest {

    private final AssetRepository assets = mock(AssetRepository.class);
    private final AssetGroupRepository groupRepo = mock(AssetGroupRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final CompanySubscriptionService subscriptions = mock(CompanySubscriptionService.class);
    private final EngineerAssignmentService assignments = mock(EngineerAssignmentService.class);
    private final SystemSettingsService settings = mock(SystemSettingsService.class);
    private AssetService service;
    private AssetGroupService groupService;

    private Company kenji, other;
    private User admin, engineer, companyAdmin, member, outsider;
    private static long ids = 1;

    private static <T> T withId(T e) {
        ReflectionTestUtils.setField(e, "id", ids++);
        return e;
    }

    private static User user(Roles role, Company company) {
        User u = withId(new User());
        u.setRole(role);
        u.setCompany(company);
        u.setStatus(UserStatus.ACTIVE);
        u.setFirstName("F" + u.getId());
        u.setLastName("L");
        return u;
    }

    @BeforeEach
    void setUp() {
        CompanyScope scope = new CompanyScope(companies, assignments, mock(CurrentUser.class));
        ServiceContractRepository contracts = mock(ServiceContractRepository.class);
        service = new AssetService(assets, groupRepo, contracts, companies, mock(UserRepository.class),
            scope, subscriptions, mock(AuditLogger.class), new AppProperties(), settings);
        groupService = new AssetGroupService(groupRepo, assets, companies, contracts, service, mock(AuditLogger.class));

        kenji = withId(new Company());
        kenji.setName("Kenji Corp");
        other = withId(new Company());
        other.setName("AA Company");
        when(companies.findById(kenji.getId())).thenReturn(Optional.of(kenji));
        when(companies.findById(other.getId())).thenReturn(Optional.of(other));
        when(assignments.companyIdsForEngineer(anyLong())).thenReturn(List.of());

        admin = user(Roles.ADMIN, null);
        engineer = user(Roles.ENGINEER, null);
        companyAdmin = user(Roles.CUSTOMER_ADMIN, kenji);
        member = user(Roles.CUSTOMER, kenji);
        outsider = user(Roles.CUSTOMER_ADMIN, other);

        when(assets.save(any(Asset.class))).thenAnswer(inv -> {
            Asset a = inv.getArgument(0);
            if (a.getId() == null) withId(a);
            when(assets.findDetailById(a.getId())).thenReturn(Optional.of(a));
            return a;
        });
        when(groupRepo.save(any(AssetGroup.class))).thenAnswer(inv -> {
            AssetGroup g = inv.getArgument(0);
            if (g.getId() == null) withId(g);
            when(groupRepo.findById(g.getId())).thenReturn(Optional.of(g));
            when(groupRepo.findDetailById(g.getId())).thenReturn(Optional.of(g));
            return g;
        });
        when(settings.vendorName()).thenReturn("Konoha IT Services");
    }

    private AssetRequest request(Company c) {
        AssetRequest r = new AssetRequest();
        r.setCompanyId(c.getId());
        r.setName("Reception PC");
        return r;
    }

    private AssetGroupRequest groupRequest(Company c) {
        AssetGroupRequest r = new AssetGroupRequest();
        r.setCompanyId(c.getId());
        r.setName("Front desk");
        return r;
    }

    // ── Who may write ────────────────────────────────────────────────────────

    @Test
    void companyAdminCanCreateAndEditOwnCompanyAssets() {
        AssetResponse created = service.create(request(kenji), companyAdmin);
        assertEquals(kenji.getId(), created.getCompanyId());
        verify(subscriptions).requireFeature(kenji.getId(), "ASSET_MANAGEMENT");

        AssetRequest edit = request(kenji);
        edit.setName("Reception PC 2");
        assertEquals("Reception PC 2", service.update(created.getId(), edit, companyAdmin).getName());
    }

    @Test
    void companyAdminCannotTouchAnotherCompany() {
        assertThrows(AccessDeniedException.class, () -> service.create(request(other), companyAdmin));
        AssetResponse theirs = service.create(request(other), outsider);
        assertThrows(AccessDeniedException.class, () -> service.update(theirs.getId(), request(kenji), companyAdmin));
        assertThrows(AccessDeniedException.class, () -> service.delete(theirs.getId(), companyAdmin));
        // Nor move their own kit into another company.
        AssetResponse mine = service.create(request(kenji), companyAdmin);
        assertThrows(AccessDeniedException.class, () -> service.update(mine.getId(), request(other), companyAdmin));
    }

    @Test
    void memberCannotWriteAssetsOrGroups() {
        assertThrows(AccessDeniedException.class, () -> service.create(request(kenji), member));
        AssetResponse a = service.create(request(kenji), companyAdmin);
        assertThrows(AccessDeniedException.class, () -> service.update(a.getId(), request(kenji), member));
        assertThrows(AccessDeniedException.class, () -> service.delete(a.getId(), member));
        assertThrows(AccessDeniedException.class, () -> groupService.create(groupRequest(kenji), member));
    }

    @Test
    void companyAdminWithoutAssetManagementIsRefused() {
        doThrow(new FeatureNotEnabledException("ASSET_MANAGEMENT"))
            .when(subscriptions).requireFeature(eq(kenji.getId()), eq("ASSET_MANAGEMENT"));
        assertThrows(FeatureNotEnabledException.class, () -> service.create(request(kenji), companyAdmin));
        assertThrows(FeatureNotEnabledException.class, () -> groupService.create(groupRequest(kenji), companyAdmin));
    }

    @Test
    void staffAreNotPlanGated() {
        doThrow(new FeatureNotEnabledException("ASSET_MANAGEMENT"))
            .when(subscriptions).requireFeature(anyLong(), any());
        assertNotNull(service.create(request(kenji), admin).getId());
        assertNotNull(service.create(request(kenji), engineer).getId());
    }

    @Test
    void companyAdminManagesOwnGroupsOnly() {
        var g = groupService.create(groupRequest(kenji), companyAdmin);
        AssetGroupRequest rename = groupRequest(kenji);
        rename.setName("Reception");
        assertEquals("Reception", groupService.update(g.id(), rename, companyAdmin).name());
        assertThrows(AccessDeniedException.class, () -> groupService.create(groupRequest(other), companyAdmin));
        assertThrows(AccessDeniedException.class, () -> groupService.delete(g.id(), outsider));
        groupService.delete(g.id(), companyAdmin);
    }

    // ── Owned by / last edited by ────────────────────────────────────────────

    @Test
    void ownershipLabelsAndLastEditor() {
        AssetResponse byCompany = service.create(request(kenji), companyAdmin);
        assertEquals(AssetOwnership.COMPANY, byCompany.getOwnership());
        assertEquals("Kenji Corp", byCompany.getOwnershipLabel());
        assertEquals(companyAdmin.getFirstName() + " L", byCompany.getLastEditedBy());
        assertTrue(byCompany.isLastEditedByCustomer());

        AssetRequest vendor = request(kenji);
        vendor.setOwnership(AssetOwnership.VENDOR);
        vendor.setOwnershipOther("ignored");
        AssetResponse byVendor = service.update(byCompany.getId(), vendor, engineer);
        assertEquals("Konoha IT Services", byVendor.getOwnershipLabel());
        assertNull(byVendor.getOwnershipOther());
        assertFalse(byVendor.isLastEditedByCustomer());

        AssetRequest leased = request(kenji);
        leased.setOwnership(AssetOwnership.OTHER);
        leased.setOwnershipOther("  Leasing Co  ");
        assertEquals("Leasing Co", service.update(byCompany.getId(), leased, companyAdmin).getOwnershipLabel());
    }

    @Test
    void otherOwnershipNeedsAName() {
        AssetRequest r = request(kenji);
        r.setOwnership(AssetOwnership.OTHER);
        r.setOwnershipOther("   ");
        assertThrows(BusinessRuleException.class, () -> service.create(r, companyAdmin));
    }

    @Test
    void vendorFallsBackWhenNoNameIsSet() {
        when(settings.vendorName()).thenReturn(null);
        AssetRequest r = request(kenji);
        r.setOwnership(AssetOwnership.VENDOR);
        assertEquals("Vendor", service.create(r, admin).getOwnershipLabel());
    }
}
