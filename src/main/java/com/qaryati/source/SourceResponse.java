package com.qaryati.source;

import java.time.LocalDate;
import java.util.*;

public record SourceResponse(Long id, String title, String sourceType, String authorOrOrganization,
        String url, LocalDate publicationDate, String citationDetails) {
    public static SourceResponse from(Source source) {
        return new SourceResponse(source.getId(), source.getTitle(), source.getSourceType(), source.getAuthorOrOrganization(),
                source.getUrl(), source.getPublicationDate(), source.getCitationDetails());
    }
    public Map<String, String> auditValues(boolean redactUrl) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("title", title);
        values.put("sourceType", sourceType);
        values.put("authorOrOrganization", authorOrOrganization);
        // URLs may contain signed query tokens. Changes are identified, but raw URLs never enter the audit log.
        values.put("url", redactUrl && url != null ? "[metadata URL omitted]" : url);
        values.put("publicationDate", publicationDate == null ? null : publicationDate.toString());
        values.put("citationDetails", citationDetails);
        return values;
    }
}
