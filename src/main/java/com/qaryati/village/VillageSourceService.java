package com.qaryati.village;

import com.qaryati.audit.*;
import com.qaryati.shared.*;
import com.qaryati.source.SourceService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class VillageSourceService {
    private final VillageSourceRepository repository;
    private final VillageRepository villages;
    private final SourceService sources;
    private final AuditService audit;
    public record LinkResult(boolean created, VillageSourceResponse response) {}
    public VillageSourceService(VillageSourceRepository repository, VillageRepository villages, SourceService sources, AuditService audit) {
        this.repository = repository; this.villages = villages; this.sources = sources; this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<VillageSourceResponse> list(Long villageId) {
        if (!villages.existsById(villageId)) throw new ResourceNotFoundException();
        List<VillageSource> links = repository.findByVillageIdOrderBySourceIdAsc(villageId);
        var responses = sources.responsesFor(links.stream().map(VillageSource::getSourceId).toList());
        return links.stream().map(link -> new VillageSourceResponse(link.getId(), villageId, link.getSourceId(),
                link.getCitationDetails(), responses.get(link.getSourceId()))).toList();
    }

    @Transactional
    public LinkResult link(Long villageId, Long sourceId, VillageSourceRequest request) {
        // One lock order: village first. It serializes duplicate PUTs and concurrent village writes.
        villages.findLockedById(villageId).orElseThrow(ResourceNotFoundException::new);
        sources.requireSource(sourceId);
        Optional<VillageSource> existing = repository.findByVillageIdAndSourceId(villageId, sourceId);
        VillageSource link = existing.orElseGet(() -> new VillageSource(villageId, sourceId, request.citationDetails()));
        var before = existing.isPresent() ? link.auditValues() : null;
        link.replaceCitation(request.citationDetails());
        var after = link.auditValues();
        boolean changed = before == null || !before.equals(after);
        if (changed) {
            try { repository.saveAndFlush(link); }
            catch (DataIntegrityViolationException failure) { throw classify(failure); }
            audit.record(AuditLog.Target.VILLAGE_SOURCE, link.getId(), existing.isPresent() ? AuditLog.Action.UPDATE : AuditLog.Action.LINK,
                    before, after);
        }
        return new LinkResult(existing.isEmpty(), new VillageSourceResponse(link.getId(), villageId, sourceId,
                link.getCitationDetails(), sources.get(sourceId)));
    }

    @Transactional
    public void unlink(Long villageId, Long sourceId) {
        villages.findLockedById(villageId).orElseThrow(ResourceNotFoundException::new);
        sources.requireSource(sourceId);
        var existing = repository.findByVillageIdAndSourceId(villageId, sourceId);
        if (existing.isEmpty()) return;
        VillageSource link = existing.get();
        var before = link.auditValues();
        repository.delete(link);
        repository.flush();
        audit.record(AuditLog.Target.VILLAGE_SOURCE, link.getId(), AuditLog.Action.UNLINK, before, null);
    }

    private RuntimeException classify(DataIntegrityViolationException failure) {
        if (ConstraintFailures.matches(failure, "23503", Set.of("fk_village_sources_source", "fk_village_sources_village")))
            return new ResourceNotFoundException();
        if (ConstraintFailures.matches(failure, "23505", Set.of("uq_village_sources_pair")))
            return new DataConflictException("The source is already linked to this village; retry the PUT request.");
        return failure;
    }
}
