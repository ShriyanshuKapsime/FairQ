package com.fairqueue.demo.domain;

import com.fairqueue.core.integration.DomainProfile;

/**
 * Compatibility delegate to {@link com.fairqueue.app.domain.BankingDomainAdapter}.
 */
public final class BankingDomainAdapter {

    public static final String DOMAIN_ID = com.fairqueue.app.domain.BankingDomainAdapter.DOMAIN_ID;

    private BankingDomainAdapter() {
    }

    public static DomainProfile createProfile() {
        return com.fairqueue.app.domain.BankingDomainAdapter.createProfile();
    }
}
