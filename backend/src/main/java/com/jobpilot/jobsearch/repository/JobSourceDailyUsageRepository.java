package com.jobpilot.jobsearch.repository;

import com.jobpilot.jobsearch.domain.JobSourceDailyUsage;
import com.jobpilot.jobsearch.domain.JobSourceDailyUsageId;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobSourceDailyUsageRepository extends JpaRepository<JobSourceDailyUsage, JobSourceDailyUsageId> {

    /**
     * Suma una petición al contador del día si no ha llegado al límite. Es una sola sentencia, así que dos reservas
     * simultáneas no pueden pasar las dos con un solo hueco. {@code limit} tiene que ser al menos 1.
     *
     * @return 1 si se ha reservado, 0 si el cupo está agotado
     */
    @Modifying
    @Query(value = """
            INSERT INTO job_source_daily_usage AS u (source, usage_date, requests_count)
            VALUES (:source, :day, 1)
            ON CONFLICT (source, usage_date) DO UPDATE SET requests_count = u.requests_count + 1
            WHERE u.requests_count < :limit""", nativeQuery = true)
    int reserveRequest(@Param("source") String source, @Param("day") LocalDate day, @Param("limit") int limit);
}
