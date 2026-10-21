package com.qaryati.source;

import java.time.LocalDate;

/** Deliberately excludes URL, author, source-wide citation and internal metadata. */
public record SourceReference(Long id, String title, String sourceType, LocalDate publicationDate) {
    static SourceReference from(Source source) {
        return new SourceReference(source.getId(), source.getTitle(), source.getSourceType(), source.getPublicationDate());
    }
}
