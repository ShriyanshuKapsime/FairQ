package com.fairqueue.core.integration;

import com.fairqueue.core.exception.InvalidProfileException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Validated registry holding configured {@link DomainProfile}s for domain-independent lookup.
 */
public final class DomainRegistry {

    private final Map<String, DomainProfile> profilesById = new LinkedHashMap<>();

    public void register(DomainProfile profile) {
        if (profile == null) {
            throw new InvalidProfileException("DomainProfile must not be null");
        }
        if (profilesById.containsKey(profile.getDomainId())) {
            throw new InvalidProfileException("Duplicate domainId: '" + profile.getDomainId() + "'");
        }
        profilesById.put(profile.getDomainId(), profile);
    }

    public Optional<DomainProfile> findById(String domainId) {
        return Optional.ofNullable(profilesById.get(domainId));
    }

    public DomainProfile requireById(String domainId) {
        return findById(domainId)
                .orElseThrow(() -> new InvalidProfileException("Unknown domain profile: '" + domainId + "'"));
    }

    public List<DomainProfile> listAll() {
        return List.copyOf(new ArrayList<>(profilesById.values()));
    }
}
