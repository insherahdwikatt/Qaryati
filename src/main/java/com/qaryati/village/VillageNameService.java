package com.qaryati.village;

import com.qaryati.audit.AuditLog;
import com.qaryati.audit.AuditService;
import com.qaryati.shared.DataConflictException;
import com.qaryati.shared.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Validated
public class VillageNameService {

    private final VillageNameRepository names;
    private final VillageRepository villages;
    private final AuditService audit;

    public VillageNameService(
            VillageNameRepository names,
            VillageRepository villages,
            AuditService audit
    ) {
        this.names = names;
        this.villages = villages;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<VillageNameResponse> list(@Positive Long villageId) {
        if (!villages.existsById(villageId)) {
            throw new ResourceNotFoundException();
        }

        return names.findByVillageIdOrderByIdAsc(villageId)
                .stream()
                .map(VillageNameResponse::from)
                .toList();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageNameResponse create(
            @Positive Long villageId,
            @Valid VillageNameRequest request
    ) {
        Village village = lockVillage(villageId);

        checkDuplicate(villageId, request, 0L);

        VillageName name = new VillageName(village, request.name());
        replaceValues(name, request);
        names.saveAndFlush(name);

        audit.record(
                AuditLog.Target.VILLAGE_NAME,
                name.getId(),
                AuditLog.Action.CREATE,
                null,
                auditValues(name)
        );

        return VillageNameResponse.from(name);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageNameResponse replace(
            @Positive Long villageId,
            @Positive Long id,
            @Valid VillageNameRequest request
    ) {
        lockVillage(villageId);

        VillageName name = names.findByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);

        checkDuplicate(villageId, request, id);

        Map<String, String> before = auditValues(name);
        replaceValues(name, request);
        Map<String, String> after = auditValues(name);

        if (!before.equals(after)) {
            names.flush();

            audit.record(
                    AuditLog.Target.VILLAGE_NAME,
                    id,
                    AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return VillageNameResponse.from(name);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public void delete(
            @Positive Long villageId,
            @Positive Long id
    ) {
        lockVillage(villageId);

        VillageName name = names.findByIdAndVillageId(id, villageId)
                .orElseThrow(ResourceNotFoundException::new);

        Map<String, String> before = auditValues(name);

        names.delete(name);
        names.flush();

        audit.record(
                AuditLog.Target.VILLAGE_NAME,
                id,
                AuditLog.Action.DELETE,
                before,
                null
        );
    }

    private Village lockVillage(Long villageId) {
        return villages.findLockedById(villageId)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void checkDuplicate(
            Long villageId,
            VillageNameRequest request,
            Long excludedId
    ) {
        boolean duplicate =
                names.existsByVillageIdAndNameAndNameTypeAndIdNot(
                        villageId,
                        request.name(),
                        request.nameType(),
                        excludedId
                );

        if (duplicate) {
            throw new DataConflictException(
                    "This name and type already exist for the village."
            );
        }
    }

    private void replaceValues(
            VillageName name,
            VillageNameRequest request
    ) {
        name.setName(request.name());
        name.setLanguageCode(request.languageCode());
        name.setNameType(request.nameType());
        name.setNotes(request.notes());
    }

    private Map<String, String> auditValues(VillageName name) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put("villageId", name.getVillage().getId().toString());
        values.put("name", name.getName());
        values.put("languageCode", name.getLanguageCode());
        values.put("nameType", name.getNameType());
        values.put("notes", name.getNotes());

        return values;
    }
}