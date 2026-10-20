package com.qaryati.shared;

import java.util.Set;
import org.hibernate.exception.ConstraintViolationException;

public final class ConstraintFailures {
    private ConstraintFailures() {}
    public static boolean matches(Throwable failure, String sqlState, Set<String> names) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint
                    && sqlState.equals(constraint.getSQLState()) && names.contains(constraint.getConstraintName())) return true;
        }
        return false;
    }
}
