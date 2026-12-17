package com.jobpilot.jobsearch.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Oferta recibida de una fuente (tabla {@code external_offers}). Es un catálogo común a todos los usuarios, sin datos
 * personales: no se borra con ninguno. Los textos llegan sin HTML y {@code link} nunca se descarga.
 */
@Entity
@Table(name = "external_offers")
public class ExternalOffer {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private JobSourceType source;

    private String externalId;

    private String title;

    private String company;

    private String location;

    private String snippet;

    private String salaryText;

    private String publisher;

    private String link;

    private LocalDate postedOn;

    private boolean remoteDetected;

    private Instant firstSeenAt;

    protected ExternalOffer() {
    }

    public ExternalOffer(JobSourceType source, String externalId, String title, String company, String location,
            String snippet, String salaryText, String publisher, String link, LocalDate postedOn,
            boolean remoteDetected, Instant firstSeenAt) {
        this.id = UUID.randomUUID();
        this.source = source;
        this.externalId = externalId;
        this.title = title;
        this.company = company;
        this.location = location;
        this.snippet = snippet;
        this.salaryText = salaryText;
        this.publisher = publisher;
        this.link = link;
        this.postedOn = postedOn;
        this.remoteDetected = remoteDetected;
        this.firstSeenAt = firstSeenAt;
    }

    public UUID getId() {
        return id;
    }

    public JobSourceType getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getTitle() {
        return title;
    }

    public String getCompany() {
        return company;
    }

    public String getLocation() {
        return location;
    }

    public String getSnippet() {
        return snippet;
    }

    public String getSalaryText() {
        return salaryText;
    }

    public String getPublisher() {
        return publisher;
    }

    public String getLink() {
        return link;
    }

    public LocalDate getPostedOn() {
        return postedOn;
    }

    public boolean isRemoteDetected() {
        return remoteDetected;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }
}
