package com.konohahelpdesk.repository.company;

import com.konohahelpdesk.model.company.CompanySubscriptionFeatureOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface CompanySubscriptionFeatureOverrideRepository extends JpaRepository<CompanySubscriptionFeatureOverride, Long> {

    List<CompanySubscriptionFeatureOverride> findByCompanyId(Long companyId);

    void deleteByCompanyId(Long companyId);
}
