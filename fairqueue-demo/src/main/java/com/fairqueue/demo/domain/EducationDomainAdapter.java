package com.fairqueue.demo.domain;

import com.fairqueue.core.integration.DomainProfile;

/**
 * Compatibility delegate to {@link com.fairqueue.app.domain.EducationDomainAdapter}.
 */
public final class EducationDomainAdapter {

    public static final String DOMAIN_ID = com.fairqueue.app.domain.EducationDomainAdapter.DOMAIN_ID;

    private EducationDomainAdapter() {
    }

    public static DomainProfile createProfile() {
        return com.fairqueue.app.domain.EducationDomainAdapter.createProfile();
    }
}
