package com.qaryati.source;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "sources")
public class Source {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String title;
    @Column(name = "source_type") private String sourceType;
    @Column(name = "author_or_organization") private String authorOrOrganization;
    @Column(columnDefinition = "text") private String url;
    @Column(name = "publication_date") private LocalDate publicationDate;
    @Column(name = "citation_details", columnDefinition = "text") private String citationDetails;
    protected Source() {}
    Source(SourceRequest request) { replace(request); }
    void replace(SourceRequest request) {
        title = request.title();
        sourceType = request.sourceType();
        authorOrOrganization = request.authorOrOrganization();
        url = request.url();
        publicationDate = request.publicationDate();
        citationDetails = request.citationDetails();
    }
    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getSourceType() { return sourceType; }
    public String getAuthorOrOrganization() { return authorOrOrganization; }
    public String getUrl() { return url; }
    public LocalDate getPublicationDate() { return publicationDate; }
    public String getCitationDetails() { return citationDetails; }
}
