package com.qaryati.source;

import com.qaryati.audit.AuditService;
import com.qaryati.shared.DataConflictException;
import java.sql.SQLException;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SourceConflictClassificationTest {
    SourceRepository repository = mock(SourceRepository.class);
    AuditService audit = mock(AuditService.class);
    SourceService service = new SourceService(repository, audit);
    DataIntegrityViolationException failure(String state, String key) {
        return new DataIntegrityViolationException("Synthetic internal detail",
                new ConstraintViolationException("Synthetic", new SQLException("Synthetic", state), key));
    }
    @ParameterizedTest
    @ValueSource(strings = {"fk_population_records_source", "fk_history_entries_source", "fk_heritage_items_source", "fk_village_sources_source"})
    void onlyIdentifiedReferenceViolationsAreConflicts(String key) {
        when(repository.findLockedById(1L)).thenReturn(Optional.of(new Source(new SourceRequest("Synthetic", null, null, null, null, null))));
        doThrow(failure("23503", key)).when(repository).flush();
        assertThrows(DataConflictException.class, () -> service.delete(1L));
        verifyNoInteractions(audit);
    }
    @ParameterizedTest
    @ValueSource(strings = {"23505", "23514"})
    void matchingNameWithDifferentFailureTypeIsNot409(String state) {
        when(repository.findLockedById(1L)).thenReturn(Optional.of(new Source(new SourceRequest("Synthetic", null, null, null, null, null))));
        var failure = failure(state, "fk_village_sources_source");
        doThrow(failure).when(repository).flush();
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.delete(1L)));
        verifyNoInteractions(audit);
    }
    @Test
    void unknownForeignKeyIsNot409() {
        when(repository.findLockedById(1L)).thenReturn(Optional.of(new Source(new SourceRequest("Synthetic", null, null, null, null, null))));
        var failure = failure("23503", "unrelated_fk");
        doThrow(failure).when(repository).flush();
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.delete(1L)));
    }
}
