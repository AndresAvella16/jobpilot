package com.jobpilot.jobsearch.domain;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.time.LocalDate;

/** Clave de {@link JobSourceDailyUsage}. {@code usageDate} es el día en Europe/Madrid. */
@Embeddable
public record JobSourceDailyUsageId(@Enumerated(EnumType.STRING) JobSourceType source, LocalDate usageDate)
        implements Serializable {
}
