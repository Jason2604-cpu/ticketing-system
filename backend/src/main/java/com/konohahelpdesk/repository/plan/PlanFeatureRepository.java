package com.konohahelpdesk.repository.plan;

import com.konohahelpdesk.model.plan.PlanFeature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface PlanFeatureRepository extends JpaRepository<PlanFeature, Long> {

    // All feature toggles configured for a predefined plan
    List<PlanFeature> findByPlanId(Long planId);

    void deleteByPlanId(Long planId);
}
