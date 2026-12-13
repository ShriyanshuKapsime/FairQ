package com.fairqueue.app.domain;

import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRegistry;

import java.util.List;

/**
 * Canonical catalog providing the four built-in illustrative domain profiles and adapters.
 */
public final class DomainProfileCatalog {

    private DomainProfileCatalog() {
    }

    public static DomainRegistry createDefaultRegistry() {
        DomainRegistry registry = new DomainRegistry();
        registry.register(HospitalDomainAdapter.createProfile());
        registry.register(BankingDomainAdapter.createProfile());
        registry.register(EducationDomainAdapter.createProfile());
        registry.register(GovernmentDomainAdapter.createProfile());
        return registry;
    }

    public static List<DomainProfile> listDefaultProfiles() {
        return createDefaultRegistry().listAll();
    }
}
