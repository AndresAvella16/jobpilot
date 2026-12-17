package com.jobpilot.jobsearch.service;

import com.jobpilot.jobsearch.JobSearchProperties;
import com.jobpilot.jobsearch.domain.JobSourceType;
import com.jobpilot.jobsearch.repository.JobSourceDailyUsageRepository;
import com.jobpilot.shared.config.ClockConfig;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Cupo diario de peticiones a cada fuente, global para todos los usuarios (secciones 2.5 y 3.2). */
@Service
public class JobSourceQuota {

    private final JobSourceDailyUsageRepository usage;
    private final JobSearchProperties properties;
    private final Clock clock;

    JobSourceQuota(JobSourceDailyUsageRepository usage, JobSearchProperties properties, Clock clock) {
        this.usage = usage;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Reserva una petición del día (en Madrid) antes de hacerla. Va en su propia transacción corta: la reserva se
     * mantiene aunque después falle la petición, porque la fuente también la cuenta.
     *
     * @return false si el cupo del día está agotado; en ese caso no se puede llamar a la fuente
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tryReserve(JobSourceType source) {
        LocalDate today = LocalDate.now(clock.withZone(ClockConfig.ZONE));
        return usage.reserveRequest(source.name(), today, properties.dailyRequestLimit()) == 1;
    }
}
