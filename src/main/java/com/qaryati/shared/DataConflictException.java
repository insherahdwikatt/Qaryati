package com.qaryati.shared;

/** Only known, accurately classified conflicts with a constant client-safe description. */
public class DataConflictException extends RuntimeException {
    public DataConflictException(String safeDetail) { super(safeDetail); }
}
