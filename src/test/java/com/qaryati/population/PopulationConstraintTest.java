package com.qaryati.population;

import com.qaryati.shared.*;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;

class PopulationConstraintTest {
    @ParameterizedTest
    @CsvSource({"uq_population_records_claim,23505,conflict", "uq_population_records_successor,23505,conflict",
            "fk_population_records_source,23503,missing", "fk_population_records_village,23503,missing",
            "uq_population_records_claim,23503,original", "unrelated,23505,original", "fk_population_records_created_by,23503,original"})
    void onlyKnownConstraintsWithMatchingSqlStatesAreClassified(String key, String state, String kind) {
        var failure = new DataIntegrityViolationException("internal", new ConstraintViolationException("internal", new SQLException("internal", state), key));
        var actual = PopulationService.classify(failure);
        switch (kind) {
            case "conflict" -> assertInstanceOf(DataConflictException.class, actual);
            case "missing" -> assertInstanceOf(ResourceNotFoundException.class, actual);
            default -> assertSame(failure, actual);
        }
    }
}
