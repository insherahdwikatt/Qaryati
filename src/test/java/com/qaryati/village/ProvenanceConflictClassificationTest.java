package com.qaryati.village;

import com.qaryati.audit.AuditService;
import com.qaryati.shared.*;
import com.qaryati.source.SourceService;
import java.sql.SQLException;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProvenanceConflictClassificationTest {
    VillageSourceRepository repository = mock(VillageSourceRepository.class);
    VillageRepository villages = mock(VillageRepository.class);
    SourceService sources = mock(SourceService.class);
    AuditService audit = mock(AuditService.class);
    VillageSourceService service = new VillageSourceService(repository, villages, sources, audit);
    DataIntegrityViolationException fail(String state, String key) {
        when(villages.findLockedById(1L)).thenReturn(Optional.of(new Village("Synthetic")));
        when(repository.findByVillageIdAndSourceId(1L, 2L)).thenReturn(Optional.empty());
        var failure = new DataIntegrityViolationException("Synthetic internal detail",
                new ConstraintViolationException("Synthetic", new SQLException("Synthetic", state), key));
        when(repository.saveAndFlush(any())).thenThrow(failure);
        return failure;
    }
    @Test void duplicateKeyConflictIsRetryableWithoutAnAudit() {
        fail("23505", "uq_village_sources_pair");
        assertThrows(DataConflictException.class, () -> service.link(1L, 2L, new VillageSourceRequest(null)));
        verifyNoInteractions(audit);
    }
    @Test void disappearedReferenceIs404WithoutAnAudit() {
        fail("23503", "fk_village_sources_source");
        assertThrows(ResourceNotFoundException.class, () -> service.link(1L, 2L, new VillageSourceRequest(null)));
        verifyNoInteractions(audit);
    }
    @Test void unrelatedFailureIsNotMisclassified() {
        var failure = fail("23514", "unrelated_check");
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.link(1L, 2L, new VillageSourceRequest(null))));
    }
}
