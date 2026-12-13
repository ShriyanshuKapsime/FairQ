package com.fairqueue.demo.domain;

import com.fairqueue.core.integration.DomainProfile;

/**
 * Compatibility delegate to {@link com.fairqueue.app.domain.GovernmentDomainAdapter}.
 */
public final class GovernmentDomainAdapter {

    public static final String DOMAIN_ID = com.fairqueue.app.domain.GovernmentDomainAdapter.DOMAIN_ID;

    private GovernmentDomainAdapter() {
    }

    public static DomainProfile createProfile() {
        return com.fairqueue.app.domain.GovernmentDomainAdapter.createProfile();
    }
}
