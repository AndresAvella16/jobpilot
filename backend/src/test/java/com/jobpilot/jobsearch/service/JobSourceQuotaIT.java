package com.jobpilot.jobsearch.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.jobsearch.domain.JobSourceType;
import com.jobpilot.support.PostgresTestcontainer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** JP-BE-09: el cupo diario (20 peticiones por fuente) es atómico y cambia de día a las 0:00 de Madrid. */
@SpringBootTest
@Import({PostgresTestcontainer.class, JobSourceQuotaIT.ClockTestConfig.class})
class JobSourceQuotaIT {

    private static final int LIMIT = 20;
    private static final AtomicReference<Instant> NOW = new AtomicReference<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockTestConfig {

        /** En UTC a propósito: el día del cupo es el de Madrid, no el de la zona del reloj. */
        @Bean
        @Primary
        Clock testClock() {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return Clock.fixed(instant(), zone);
                }

                @Override
                public Instant instant() {
                    return NOW.get();
                }
            };
        }
    }

    @Autowired
    private JobSourceQuota quota;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() {
        NOW.set(Instant.parse("2026-12-17T09:00:00Z"));
        jdbc.update("DELETE FROM job_source_daily_usage");
    }

    private int used(JobSourceType source, LocalDate day) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(requests_count), 0) FROM job_source_daily_usage
                WHERE source = ? AND usage_date = ?""", Integer.class, source.name(), day);
    }

    private void reserve(JobSourceType source, int times) {
        for (int i = 1; i <= times; i++) {
            assertThat(quota.tryReserve(source)).as("petición %d", i).isTrue();
        }
    }

    @Test
    void laPeticion21DelDiaNoTieneCupo() {
        reserve(JobSourceType.JOOBLE, LIMIT);

        assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isFalse();
        assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isFalse();
        assertThat(used(JobSourceType.JOOBLE, LocalDate.of(2026, 12, 17))).isEqualTo(LIMIT);
    }

    @Test
    void cadaFuenteTieneSuCupo() {
        reserve(JobSourceType.FAKE, LIMIT);

        assertThat(quota.tryReserve(JobSourceType.FAKE)).isFalse();
        assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isTrue();
    }

    @Test
    void conUnSoloHuecoDosPeticionesSimultaneasNoPasanLasDos() throws Exception {
        reserve(JobSourceType.JOOBLE, LIMIT - 1);

        assertThat(reserveAtOnce(2)).isEqualTo(1);
    }

    @Test
    void conMuchasPeticionesSimultaneasDesdeCeroSoloPasan20() throws Exception {
        assertThat(reserveAtOnce(60)).isEqualTo(LIMIT);
        assertThat(used(JobSourceType.JOOBLE, LocalDate.of(2026, 12, 17))).isEqualTo(LIMIT);
    }

    private long reserveAtOnce(int requests) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return quota.tryReserve(JobSourceType.JOOBLE);
                }));
            }
            start.countDown();
            long reserved = 0;
            for (Future<Boolean> result : results) {
                reserved += result.get() ? 1 : 0;
            }
            return reserved;
        }
    }

    /** En invierno, las 0:00 de Madrid son las 23:00 UTC del día anterior. */
    @Test
    void elContadorEmpiezaDeCeroALas0DeMadrid() {
        NOW.set(Instant.parse("2026-12-17T22:59:59Z"));
        reserve(JobSourceType.JOOBLE, LIMIT);
        assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isFalse();

        NOW.set(Instant.parse("2026-12-17T23:00:00Z"));

        assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isTrue();
        assertThat(used(JobSourceType.JOOBLE, LocalDate.of(2026, 12, 17))).isEqualTo(LIMIT);
        assertThat(used(JobSourceType.JOOBLE, LocalDate.of(2026, 12, 18))).isEqualTo(1);
    }

    /** La fuente cuenta la petición aunque después falle algo en JobPilot. */
    @Test
    void laReservaSeConservaAunqueSeReviertaLaTransaccionDeQuienLlama() {
        transaction.executeWithoutResult(status -> {
            assertThat(quota.tryReserve(JobSourceType.JOOBLE)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(used(JobSourceType.JOOBLE, LocalDate.of(2026, 12, 17))).isEqualTo(1);
    }
}
