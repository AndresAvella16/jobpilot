package com.jobpilot.jobsearch.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Preferencias de la búsqueda automática (tabla {@code job_search_preferences}). Una fila por usuario, con su id como
 * clave; si no existe, la búsqueda está desactivada. {@code lastSearchAt} es el fin de la última búsqueda completa.
 */
@Entity
@Table(name = "job_search_preferences")
public class JobSearchPreferences {

    @Id
    private UUID userId;

    private boolean enabled;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> keywords;

    private String city;

    private short radiusKm;

    private boolean acceptsRemote;

    private Instant lastSearchAt;

    private Instant createdAt;

    private Instant updatedAt;

    protected JobSearchPreferences() {
    }

    public JobSearchPreferences(UUID userId, boolean enabled, List<String> keywords, String city, short radiusKm,
            boolean acceptsRemote, Instant createdAt) {
        this.userId = userId;
        this.enabled = enabled;
        this.keywords = List.copyOf(keywords);
        this.city = city;
        this.radiusKm = radiusKm;
        this.acceptsRemote = acceptsRemote;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public List<String> getKeywords() {
        return List.copyOf(keywords);
    }

    public String getCity() {
        return city;
    }

    public short getRadiusKm() {
        return radiusKm;
    }

    public boolean isAcceptsRemote() {
        return acceptsRemote;
    }

    public Instant getLastSearchAt() {
        return lastSearchAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
