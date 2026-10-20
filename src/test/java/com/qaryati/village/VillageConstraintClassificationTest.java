package com.qaryati.village;

import com.qaryati.governorate.GovernorateService;
import com.qaryati.shared.ResourceNotFoundException;
import java.sql.SQLException;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Classifies only known database failures; transaction/FK behavior is covered in PostgreSQL tests. */
class VillageConstraintClassificationTest {
    VillageRepository repository = mock(VillageRepository.class);
    GovernorateService governorates = mock(GovernorateService.class);
    VillageService service = new VillageService(repository, governorates, mock(com.qaryati.audit.AuditService.class));
    VillageRequest request = new VillageRequest(null, "Synthetic test", null, null, null, null, null, null, null, null);

    DataIntegrityViolationException failure(String state, String constraint) {
        return new DataIntegrityViolationException("Internal test detail", new ConstraintViolationException(
                "Internal test detail", new SQLException("Internal test detail", state), constraint));
    }

    @Test
    void disappearingGovernorateForeignKeyIsAMissingReference() {
        when(repository.saveAndFlush(any())).thenThrow(failure("23503", "fk_villages_governorate"));
        assertThrows(ResourceNotFoundException.class, () -> service.create(request));
    }

    @Test
    void otherPersistenceFailuresAreNotInventedConflicts() {
        DataIntegrityViolationException failure = failure("23514", "unrelated_check");
        when(repository.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.create(request)));
    }

    @Test
    void constraintNameAloneIsNotEnoughToClassifyAFailure() {
        DataIntegrityViolationException failure = failure("23505", "fk_villages_governorate");
        when(repository.saveAndFlush(any())).thenThrow(failure);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.create(request)));
    }

    @Test
    void unrelatedDeleteFailureIsNot409() {
        when(repository.findLockedById(1L)).thenReturn(Optional.of(new Village("Synthetic test")));
        DataIntegrityViolationException failure = failure("23503", "unrelated_fk");
        doThrow(failure).when(repository).flush();
        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> service.delete(1L)));
    }
}
