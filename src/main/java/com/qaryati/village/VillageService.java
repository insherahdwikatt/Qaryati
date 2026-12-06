package com.qaryati.village;

import com.qaryati.audit.AuditLog;
import com.qaryati.audit.AuditService;
import com.qaryati.governorate.GovernorateService;
import com.qaryati.shared.ConstraintFailures;
import com.qaryati.shared.ResourceNotFoundException;
import com.qaryati.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

@Service
public class VillageService {

    private final VillageRepository villageRepository;
    private final GovernorateService governorates;
    private final AuditService audit;

    private static final Set<String> DEPENDENCY_KEYS = Set.of(
            "fk_village_names_village",
            "fk_village_neighbors_village",
            "fk_village_neighbors_neighbor_village",
            "fk_population_records_village",
            "fk_history_entries_village",
            "fk_heritage_items_village",
            "fk_economic_activities_village",
            "fk_facilities_village",
            "fk_village_sources_village"
    );

    public VillageService(
            VillageRepository villageRepository,
            GovernorateService governorates,
            AuditService audit
    ) {
        this.villageRepository = villageRepository;
        this.governorates = governorates;
        this.audit = audit;
    }

    /** Paginated, sorted collection without filters; delegates to the same database paging as search. */
    @Transactional(readOnly = true)
    public VillagePageResponse list(VillageListRequest request) {
        return search(request.unfiltered());
    }

    // Cached public read; a missing village throws and is therefore never cached.
    @Cacheable(cacheNames = CacheConfig.VILLAGE_DETAILS, key = "#id")
    @Transactional(readOnly = true)
    public VillageResponse getVillage(Long id) {
        return VillageResponse.from(requireVillage(id));
    }

    /** Existence-only port for dependent content modules. */
    @Transactional(readOnly = true)
    public void requireExisting(Long id) {
        requireVillage(id);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageResponse create(VillageRequest request) {
        Village village = new Village(request.nameAr());
        replaceValues(village, request);

        VillageResponse response = persist(village);

        audit.record(
                AuditLog.Target.VILLAGE,
                response.id(),
                AuditLog.Action.CREATE,
                null,
                response.auditValues()
        );

        return response;
    }

    @CacheEvict(cacheNames = CacheConfig.VILLAGE_DETAILS, key = "#id")
    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageResponse replace(Long id, VillageRequest request) {
        Village village = villageRepository.findLockedById(id)
                .orElseThrow(ResourceNotFoundException::new);

        var before = VillageResponse.from(village).auditValues();

        replaceValues(village, request);

        var after = VillageResponse.from(village).auditValues();

        if (before.equals(after)) {
            return VillageResponse.from(village);
        }

        village.markUpdated();
        VillageResponse response = persist(village);

        audit.record(
                AuditLog.Target.VILLAGE,
                id,
                AuditLog.Action.UPDATE,
                before,
                after
        );

        return response;
    }

    /**
     * Port for the geography module: sets only the coordinates, recording where they came from
     * (e.g. "nominatim:12345") in the same-transaction audit record. Unchanged coordinates are a
     * no-op without an audit entry.
     */
    @CacheEvict(cacheNames = CacheConfig.VILLAGE_DETAILS, key = "#id")
    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageResponse applyCoordinates(Long id, java.math.BigDecimal latitude, java.math.BigDecimal longitude,
            String coordinateSource) {
        Village village = villageRepository.findLockedById(id)
                .orElseThrow(ResourceNotFoundException::new);
        var before = VillageResponse.from(village).auditValues();
        village.setLatitude(latitude);
        village.setLongitude(longitude);
        var after = new java.util.LinkedHashMap<>(VillageResponse.from(village).auditValues());
        if (before.equals(after)) {
            return VillageResponse.from(village);
        }
        after.put("coordinateSource", coordinateSource);
        village.markUpdated();
        VillageResponse response = persist(village);
        audit.record(AuditLog.Target.VILLAGE, id, AuditLog.Action.UPDATE, before, after);
        return response;
    }

    @CacheEvict(cacheNames = CacheConfig.VILLAGE_DETAILS, key = "#id")
    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public void delete(Long id) {
        Village village = villageRepository.findLockedById(id)
                .orElseThrow(ResourceNotFoundException::new);

        var before = VillageResponse.from(village).auditValues();

        try {
            villageRepository.delete(village);
            villageRepository.flush();
        } catch (DataIntegrityViolationException failure) {
            if (foreignKeyIs(failure, DEPENDENCY_KEYS)) {
                throw new VillageDependencyException();
            }

            throw failure;
        }

        audit.record(
                AuditLog.Target.VILLAGE,
                id,
                AuditLog.Action.DELETE,
                before,
                null
        );
    }

    @Transactional(readOnly = true)
    public VillagePageResponse search(VillageSearchRequest request) {
        Specification<Village> filters = (root, query, cb) -> {
            var predicates =
                    new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();

            if (request.q() != null && !request.q().isBlank()) {
                String text = request.q().strip().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");

                String pattern = "%" + text + "%";

                var aliases = query.subquery(Long.class);
                var alias = aliases.from(VillageName.class);

                aliases.select(alias.get("id")).where(
                        cb.equal(
                                alias.get("village").get("id"),
                                root.get("id")
                        ),
                        cb.like(
                                cb.lower(alias.get("name")),
                                pattern,
                                '\\'
                        )
                );

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("nameAr")), pattern, '\\'),
                        cb.like(cb.lower(root.get("nameEn")), pattern, '\\'),
                        cb.exists(aliases)
                ));
            }

            if (request.governorateId() != null) {
                predicates.add(cb.equal(
                        root.get("governorate").get("id"),
                        request.governorateId()
                ));
            }

            return cb.and(
                    predicates.toArray(
                            jakarta.persistence.criteria.Predicate[]::new
                    )
            );
        };

        Sort sort = Sort.by(
                Sort.Direction.fromString(request.direction()),
                request.sort()
        );

        if (!request.sort().equals("id")) {
            sort = sort.and(Sort.by("id").ascending());
        }

        var page = villageRepository.findAll(
                filters.and(PublicVillageVisibility.visible()),
                PageRequest.of(request.page(), request.size(), sort)
        );

        return new VillagePageResponse(
                page.getContent().stream().map(VillageResponse::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                request.sort(),
                request.direction()
        );
    }

    /** Autocomplete over primary and alternative names using the native ILIKE query. */
    @Transactional(readOnly = true)
    public java.util.List<VillageSuggestionResponse> suggest(VillageSuggestRequest request) {
        String text = likeEscape(request.q().strip());
        return villageRepository.suggestByAnyName("%" + text + "%", text + "%", request.limit())
                .stream().map(VillageSuggestionResponse::from).toList();
    }

    /** User text is matched literally: LIKE wildcards and the escape character are escaped. */
    static String likeEscape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private Village requireVillage(Long id) {
        return villageRepository.findById(id)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void replaceValues(Village village, VillageRequest request) {
        village.setGovernorate(
                request.governorateId() == null
                        ? null
                        : governorates.getRequiredGovernorate(
                                request.governorateId()
                        )
        );

        village.setNameAr(request.nameAr());
        village.setNameEn(request.nameEn());
        village.setNameOrigin(request.nameOrigin());
        village.setLocalAffiliation(request.localAffiliation());
        village.setLocationDescription(request.locationDescription());
        village.setLatitude(request.latitude());
        village.setLongitude(request.longitude());
        village.setElevationM(request.elevationM());
        village.setLandAreaKm2(request.landAreaKm2());
    }

    private VillageResponse persist(Village village) {
        try {
            return VillageResponse.from(
                    villageRepository.saveAndFlush(village)
            );
        } catch (DataIntegrityViolationException failure) {
            if (foreignKeyIs(
                    failure,
                    Set.of("fk_villages_governorate")
            )) {
                throw new ResourceNotFoundException();
            }

            throw failure;
        }
    }

    private boolean foreignKeyIs(Throwable failure, Set<String> names) {
        return ConstraintFailures.matches(failure, "23503", names);
    }
}
