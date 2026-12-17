package com.jobpilot.jobsearch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Qué ha pasado con una oferta externa para un usuario (tabla {@code offer_suggestions}). {@code filterReason} solo
 * tiene valor en FILTRADA. {@code searchLocation} y {@code searchRadiusKm} son la ciudad y el radio con los que se buscó.
 * {@code jobOfferId} es la oferta creada con "Me interesa", siempre del mismo usuario (FK compuesta).
 */
@Entity
@Table(name = "offer_suggestions")
public class OfferSuggestion {

    @Id
    private UUID id;

    private UUID userId;

    private UUID externalOfferId;

    @Enumerated(EnumType.STRING)
    private SuggestionStatus status;

    @Enumerated(EnumType.STRING)
    private FilterReason filterReason;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64)
    private String dedupKey;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> matchedSkills;

    private short matchCount;

    private String searchLocation;

    private short searchRadiusKm;

    private UUID jobOfferId;

    private Instant createdAt;

    private Instant updatedAt;

    protected OfferSuggestion() {
    }

    public OfferSuggestion(UUID userId, UUID externalOfferId, SuggestionStatus status, FilterReason filterReason,
            String dedupKey, List<String> matchedSkills, String searchLocation, short searchRadiusKm,
            Instant createdAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.externalOfferId = externalOfferId;
        this.status = status;
        this.filterReason = filterReason;
        this.dedupKey = dedupKey;
        this.matchedSkills = List.copyOf(matchedSkills);
        this.matchCount = (short) matchedSkills.size();
        this.searchLocation = searchLocation;
        this.searchRadiusKm = searchRadiusKm;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getExternalOfferId() {
        return externalOfferId;
    }

    public SuggestionStatus getStatus() {
        return status;
    }

    public FilterReason getFilterReason() {
        return filterReason;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public List<String> getMatchedSkills() {
        return List.copyOf(matchedSkills);
    }

    public short getMatchCount() {
        return matchCount;
    }

    public String getSearchLocation() {
        return searchLocation;
    }

    public short getSearchRadiusKm() {
        return searchRadiusKm;
    }

    public UUID getJobOfferId() {
        return jobOfferId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
