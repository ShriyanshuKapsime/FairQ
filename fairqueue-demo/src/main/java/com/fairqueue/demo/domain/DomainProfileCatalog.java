package com.fairqueue.demo.domain;

import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRegistry;

import java.util.List;

/**
 * Compatibility facade delegating to {@link com.fairqueue.app.domain.DomainProfileCatalog}.
 */
public final class DomainProfileCatalog {

    private DomainProfileCatalog() {
    }

    public static DomainRegistry createDefaultRegistry() {
        return com.fairqueue.app.domain.DomainProfileCatalog.createDefaultRegistry();
    }

    public static List<DomainProfile> listDefaultProfiles() {
        return com.fairqueue.app.domain.DomainProfileCatalog.listDefaultProfiles();
    }
}
