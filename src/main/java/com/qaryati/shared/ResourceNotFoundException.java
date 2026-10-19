package com.qaryati.shared;

/** Missing domain resource, translated by shared HTTP infrastructure. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException() { super("The requested resource was not found."); }
}
