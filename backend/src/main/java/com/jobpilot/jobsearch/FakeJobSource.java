package com.jobpilot.jobsearch;

import com.jobpilot.jobsearch.domain.JobSourceType;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fuente simulada ({@code JOB_SOURCE_MODE} vacío o {@code fake}): siempre las mismas ofertas ficticias de Sevilla, sea
 * cual sea la búsqueda, sin llamar a nadie. Las fechas son relativas a hoy para que el filtro de antigüedad dé siempre
 * el mismo resultado.
 */
class FakeJobSource implements JobSource {

    private static final String RESOURCE = "fake-job-source/sevilla.json";

    private final Clock clock;
    private final List<FakeJob> jobs;

    FakeJobSource(Clock clock) {
        this.clock = clock;
        this.jobs = load();
    }

    private static List<FakeJob> load() {
        JsonMapper mapper = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return List.of(mapper.readValue(in, FakeJob[].class));
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("No se pueden leer las ofertas de ejemplo classpath:" + RESOURCE, e);
        }
    }

    @Override
    public JobSourceType type() {
        return JobSourceType.FAKE;
    }

    @Override
    public List<ExternalJob> search(JobQuery query) {
        LocalDate today = LocalDate.now(clock);
        return jobs.stream().map(job -> job.toExternalJob(today)).toList();
    }

    /** Forma de cada oferta de {@code sevilla.json}: como {@link ExternalJob}, con la antigüedad en días. */
    private record FakeJob(String externalId, String title, String company, String location, String snippet,
            String salaryText, String publisher, String link, int daysAgo) {

        ExternalJob toExternalJob(LocalDate today) {
            return new ExternalJob(externalId, title, company, location, snippet, salaryText, publisher, link,
                    today.minusDays(daysAgo));
        }
    }
}
