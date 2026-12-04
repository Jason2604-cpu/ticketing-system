package com.konohahelpdesk.repository.company;

import com.konohahelpdesk.model.company.CompanySlaConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface CompanySlaConfigurationRepository extends JpaRepository<CompanySlaConfiguration, Long> {

    List<CompanySlaConfiguration> findByCompanyId(Long companyId);
    void deleteByCompanyId(Long companyId);
}
