package com.qaryati.village;

/** Only raised for identified village dependency foreign-key violations. */
public class VillageDependencyException extends com.qaryati.shared.DataConflictException {
    public VillageDependencyException() { super("The village has dependent records and cannot be deleted."); }
}
