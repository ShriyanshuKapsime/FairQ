package com.fairqueue.demo.domain;

import com.fairqueue.core.integration.DomainProfile;

/**
 * Compatibility delegate to {@link com.fairqueue.app.domain.HospitalDomainAdapter}.
 */
public final class HospitalDomainAdapter {

    public static final String DOMAIN_ID = com.fairqueue.app.domain.HospitalDomainAdapter.DOMAIN_ID;

    private HospitalDomainAdapter() {
    }

    public static DomainProfile createProfile() {
        return com.fairqueue.app.domain.HospitalDomainAdapter.createProfile();
    }
}
