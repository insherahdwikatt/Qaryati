package com.qaryati.governorate;

import com.qaryati.config.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import com.qaryati.shared.ResourceNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.text.Normalizer;
import com.qaryati.audit.AuditLog;
import com.qaryati.audit.AuditService;
import com.qaryati.shared.DataConflictException;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;

@Service
@Validated
public class GovernorateService {

    private final GovernorateRepository governorateRepository;
    private final AuditService audit;
    private final EntityManager entityManager;

    public GovernorateService(GovernorateRepository governorateRepository, AuditService audit, EntityManager entityManager) {
        this.governorateRepository = governorateRepository;
        this.audit = audit;
        this.entityManager = entityManager;
    }

    /** Public cache; the administrator creation operation evicts it after commit. */
    @Cacheable(CacheConfig.GOVERNORATES)
    public List<Governorate> getAllGovernorates() {
        return List.copyOf(governorateRepository.findAll());
    }

    /** Module entry point for resolving an optional village affiliation. */
    public Governorate getRequiredGovernorate(Long id) {
        return governorateRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
    }

    public record Creation(GovernorateResponse response, boolean created) {}

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    @CacheEvict(cacheNames = CacheConfig.GOVERNORATES, allEntries = true)
    public Creation create(@Valid GovernorateRequest request) {
        // V1 has no name uniqueness constraint. Coordinate matching/creation with
        // concurrent API and starter writers; business inserts still use JPA.
        entityManager.createNativeQuery("SET LOCAL lock_timeout = '5s'").executeUpdate();
        entityManager.createNativeQuery("LOCK TABLE governorates IN SHARE ROW EXCLUSIVE MODE").executeUpdate();
        var matches = governorateRepository.findAll().stream().filter(row ->
                normalized(row.getNameAr()).equals(normalized(request.nameAr()))
                || (request.nameEn() != null && normalized(row.getNameEn()).equals(normalized(request.nameEn())))).toList();
        if (matches.size() > 1) throw new DataConflictException("Governorate identity is ambiguous.");
        if (!matches.isEmpty()) {
            var existing = matches.getFirst();
            if (!normalized(existing.getNameAr()).equals(normalized(request.nameAr()))
                    || (request.nameEn() != null && existing.getNameEn() != null
                    && !normalized(existing.getNameEn()).equals(normalized(request.nameEn()))))
                throw new DataConflictException("Governorate names conflict with an existing record.");
            return new Creation(GovernorateResponse.from(existing), false);
        }
        var saved = governorateRepository.saveAndFlush(new Governorate(request.nameAr(), request.nameEn()));
        Map<String, String> values = new LinkedHashMap<>();
        values.put("nameAr", saved.getNameAr()); values.put("nameEn", saved.getNameEn());
        audit.record(AuditLog.Target.GOVERNORATE, saved.getId(), AuditLog.Action.CREATE, null, values);
        return new Creation(GovernorateResponse.from(saved), true);
    }

    private static String normalized(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\p{Z}\\s\\u0640\\u064b-\\u065f]", "");
    }
}
