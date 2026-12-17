package com.jobpilot.jobsearch;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.jobsearch.domain.DedupKey;
import com.jobpilot.jobsearch.domain.JobSourceType;
import com.jobpilot.shared.config.ClockConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * JP-BE-09: las ofertas de ejemplo cubren los 5 motivos de filtrado que pueden darse al recibir una oferta, para un
 * perfil como el del LLM fake (Java, Spring Boot, PostgreSQL, Git y React; 2 años de experiencia). OTRA_UBICACION
 * depende de cambiar las preferencias y se prueba en JP-BE-10.
 */
class FakeJobSourceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
    private static final List<String> SKILLS = List.of("java", "spring boot", "postgresql", "git", "react");

    private final FakeJobSource source =
            new FakeJobSource(Clock.fixed(Instant.parse("2026-12-17T09:00:00Z"), ClockConfig.ZONE));

    private final List<ExternalJob> jobs = source.search(new JobQuery("Desarrollador Java", "Sevilla", 26));

    private static final Predicate<ExternalJob> OLD = job -> job.postedOn().isBefore(TODAY.minusDays(30));
    private static final Predicate<ExternalJob> REMOTE = ExternalJob::remote;
    private static final Predicate<ExternalJob> SENIOR = job -> job.title().toLowerCase(Locale.ROOT).contains("senior");
    private static final Predicate<ExternalJob> NO_SKILLS = job -> {
        String text = (job.title() + " " + job.snippet()).toLowerCase(Locale.ROOT);
        return SKILLS.stream().noneMatch(text::contains);
    };

    @SafeVarargs
    private static Predicate<ExternalJob> only(Predicate<ExternalJob> reason, Predicate<ExternalJob>... others) {
        return List.of(others).stream().map(Predicate::not).reduce(reason, Predicate::and);
    }

    @Test
    void esLaFuenteFake() {
        assertThat(source.type()).isEqualTo(JobSourceType.FAKE);
    }

    @Test
    void cubreCadaMotivoConUnaOfertaQueSoloFallaPorEse() {
        assertThat(jobs).as("ANTIGUA").anyMatch(only(OLD, REMOTE, SENIOR, NO_SKILLS));
        assertThat(jobs).as("REMOTA").anyMatch(only(REMOTE, OLD, SENIOR, NO_SKILLS));
        assertThat(jobs).as("NIVEL_SENIOR").anyMatch(only(SENIOR, OLD, REMOTE, NO_SKILLS));
        assertThat(jobs).as("SIN_COINCIDENCIAS").anyMatch(only(NO_SKILLS, OLD, REMOTE, SENIOR));
    }

    @Test
    void cubreElMotivoDuplicadaConDosOfertasIgualesDeDistintoId() {
        List<ExternalJob> valid = jobs.stream().filter(OLD.or(REMOTE).or(SENIOR).or(NO_SKILLS).negate()).toList();

        assertThat(valid.stream().collect(Collectors.groupingBy(
                job -> DedupKey.of(job.title(), job.company(), job.location()), Collectors.counting())).values())
                .as("una repetida y al menos otras dos que pasan el filtro").contains(2L).hasSizeGreaterThanOrEqualTo(3);
        assertThat(jobs).extracting(ExternalJob::externalId).doesNotHaveDuplicates();
    }

    @Test
    void lasFechasSonRelativasAHoy() {
        FakeJobSource nextMonth =
                new FakeJobSource(Clock.fixed(Instant.parse("2027-01-17T09:00:00Z"), ClockConfig.ZONE));

        List<ExternalJob> later = nextMonth.search(new JobQuery("Desarrollador Java", "Sevilla", 26));

        assertThat(later).hasSameSizeAs(jobs);
        for (int i = 0; i < jobs.size(); i++) {
            assertThat(later.get(i).postedOn()).isEqualTo(jobs.get(i).postedOn().plusDays(31));
        }
    }

    /** Los enlaces usan un dominio reservado para ejemplos: no llevan a ningún portal real. */
    @Test
    void losEnlacesSonDeEjemplo() {
        assertThat(jobs).allSatisfy(job -> assertThat(job.link()).startsWith("https://example.com/"));
    }
}
