package com.jobpilot.jobsearch.domain;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Peticiones hechas a una fuente en un día (tabla {@code job_source_daily_usage}). Es un contador, así que su clave es
 * natural (fuente + día) en lugar de un UUID.
 */
@Entity
@Table(name = "job_source_daily_usage")
public class JobSourceDailyUsage {

    @EmbeddedId
    private JobSourceDailyUsageId id;

    private short requestsCount;

    protected JobSourceDailyUsage() {
    }

    public JobSourceDailyUsage(JobSourceDailyUsageId id, short requestsCount) {
        this.id = id;
        this.requestsCount = requestsCount;
    }

    public JobSourceDailyUsageId getId() {
        return id;
    }

    public short getRequestsCount() {
        return requestsCount;
    }
}
