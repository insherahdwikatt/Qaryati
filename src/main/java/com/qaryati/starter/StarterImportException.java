package com.qaryati.starter;

/** Only selected safe messages cross the command boundary; no SQL or credential-bearing causes. */
public class StarterImportException extends RuntimeException {
    public StarterImportException(String message) { super(message); }
}
