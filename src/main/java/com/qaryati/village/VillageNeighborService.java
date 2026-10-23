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
public class VillageNeighborService {

    private final VillageNeighborRepository neighbors;
    private final VillageRepository villages;
    private final AuditService audit;

    public record LinkResult(
            boolean created,
            VillageNeighborResponse response
    ) {
    }

    private record VillagePair(
            Village village,
            Village neighbor
    ) {
    }

    public VillageNeighborService(
            VillageNeighborRepository neighbors,
            VillageRepository villages,
            AuditService audit
    ) {
        this.neighbors = neighbors;
        this.villages = villages;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<VillageNeighborResponse> list(
            @Positive Long villageId
    ) {
        if (!villages.existsById(villageId)) {
            throw new ResourceNotFoundException();
        }

        return neighbors
                .findByVillageIdOrderByNeighborVillageIdAsc(villageId)
                .stream()
                .map(VillageNeighborResponse::from)
                .toList();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public LinkResult link(
            @Positive Long villageId,
            @Positive Long neighborVillageId,
            @Valid VillageNeighborRequest request
    ) {
        VillagePair pair = lockVillages(villageId, neighborVillageId);

        var existing = neighbors.findByVillageIdAndNeighborVillageId(
                villageId,
                neighborVillageId
        );

        VillageNeighbor neighbor = existing.orElseGet(
                () -> new VillageNeighbor(
                        pair.village(),
                        pair.neighbor(),
                        request.relationshipDescription()
                )
        );

        Map<String, String> before =
                existing.isPresent() ? auditValues(neighbor) : null;

        neighbor.setRelationshipDescription(
                request.relationshipDescription()
        );

        Map<String, String> after = auditValues(neighbor);

        if (before == null || !before.equals(after)) {
            neighbors.saveAndFlush(neighbor);

            audit.record(
                    AuditLog.Target.VILLAGE_NEIGHBOR,
                    neighbor.getId(),
                    existing.isEmpty()
                            ? AuditLog.Action.LINK
                            : AuditLog.Action.UPDATE,
                    before,
                    after
            );
        }

        return new LinkResult(
                existing.isEmpty(),
                VillageNeighborResponse.from(neighbor)
        );
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public void unlink(
            @Positive Long villageId,
            @Positive Long neighborVillageId
    ) {
        lockVillages(villageId, neighborVillageId);

        var existing = neighbors.findByVillageIdAndNeighborVillageId(
                villageId,
                neighborVillageId
        );

        if (existing.isEmpty()) {
            return;
        }

        VillageNeighbor neighbor = existing.get();
        Map<String, String> before = auditValues(neighbor);

        neighbors.delete(neighbor);
        neighbors.flush();

        audit.record(
                AuditLog.Target.VILLAGE_NEIGHBOR,
                neighbor.getId(),
                AuditLog.Action.UNLINK,
                before,
                null
        );
    }

    private VillagePair lockVillages(
            Long villageId,
            Long neighborVillageId
    ) {
        if (villageId.equals(neighborVillageId)) {
            throw new DataConflictException(
                    "A village cannot be its own neighbor."
            );
        }

        Long firstId = Math.min(villageId, neighborVillageId);
        Long secondId = Math.max(villageId, neighborVillageId);

        Village first = villages.findLockedById(firstId)
                .orElseThrow(ResourceNotFoundException::new);

        Village second = villages.findLockedById(secondId)
                .orElseThrow(ResourceNotFoundException::new);

        return villageId.equals(firstId)
                ? new VillagePair(first, second)
                : new VillagePair(second, first);
    }

    private Map<String, String> auditValues(
            VillageNeighbor neighbor
    ) {
        Map<String, String> values = new LinkedHashMap<>();

        values.put(
                "villageId",
                neighbor.getVillage().getId().toString()
        );

        values.put(
                "neighborVillageId",
                neighbor.getNeighborVillage().getId().toString()
        );

        values.put(
                "relationshipDescription",
                neighbor.getRelationshipDescription()
        );

        return values;
    }
}