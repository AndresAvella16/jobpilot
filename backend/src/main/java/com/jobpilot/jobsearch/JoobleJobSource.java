package com.jobpilot.jobsearch;

import com.jobpilot.jobsearch.domain.JobSourceType;
import com.jobpilot.shared.error.JobSourceUnavailableException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de la API oficial de Jooble ({@code JOB_SOURCE_MODE=jooble}).
 *
 * <p><b>La URL lleva la API key en la ruta</b> (sección 2.5), y las excepciones de {@link RestClient} llevan la URL en
 * su mensaje. Por eso ninguna sale de aquí, ni como causa, y solo se registra el estado HTTP o el tipo de error.
 */
class JoobleJobSource implements JobSource {

    private static final Logger log = LoggerFactory.getLogger(JoobleJobSource.class);

    private static final int MAX_EXTERNAL_ID = 40;
    private static final int MAX_TITLE = 300;
    private static final int MAX_COMPANY = 200;
    private static final int MAX_LOCATION = 200;
    private static final int MAX_SNIPPET = 1000;
    private static final int MAX_SALARY_TEXT = 120;
    private static final int MAX_PUBLISHER = 120;
    private static final int MAX_LINK = 2048;

    /** El frontend lo pinta como enlace: otro esquema (p. ej. {@code javascript:}) no es seguro. */
    private static final Pattern HTTP_LINK = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);

    private static final int ISO_DATE_LENGTH = "2026-12-01".length();

    private final RestClient client;
    private final String urlTemplate;
    private final String apiKey;
    private final JsonMapper mapper = JsonMapper.builder().build();

    JoobleJobSource(RestClient.Builder builder, JobSearchProperties.Jooble properties) {
        this.client = builder.build();
        this.urlTemplate = properties.baseUrl() + "{key}";
        this.apiKey = properties.apiKey();
    }

    @Override
    public JobSourceType type() {
        return JobSourceType.JOOBLE;
    }

    @Override
    public List<ExternalJob> search(JobQuery query) {
        List<JoobleJob> received = request(query).jobs();
        List<ExternalJob> jobs = received.stream().map(JoobleJobSource::toExternalJob).filter(Objects::nonNull).toList();
        log.info("Jooble: {} ofertas recibidas, {} descartadas por no tener id, título o enlace válidos",
                received.size(), received.size() - jobs.size());
        return jobs;
    }

    private JoobleResponse request(JobQuery query) {
        JoobleRequest body =
                new JoobleRequest(query.keyword(), query.city(), Integer.toString(query.radiusKm()));
        int status;
        try {
            ResponseEntity<byte[]> response = client.post().uri(urlTemplate, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toEntity(byte[].class);
            status = response.getStatusCode().value();
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JoobleResponse parsed = mapper.readValue(response.getBody(), JoobleResponse.class);
                if (parsed != null && parsed.jobs() != null) {
                    return parsed;
                }
            }
        } catch (RestClientResponseException e) {
            status = e.getStatusCode().value();
        } catch (RuntimeException e) {
            // Red, tiempo agotado, JSON no válido o URL mal formada: solo el tipo, el mensaje puede llevar la clave.
            log.warn("La petición a Jooble ha fallado: {}", e.getClass().getSimpleName());
            throw new JobSourceUnavailableException("Jooble no responde o su respuesta no se puede leer");
        }
        log.warn("Respuesta no válida de Jooble: estado HTTP {}", status);
        throw new JobSourceUnavailableException("Respuesta no válida de Jooble: estado HTTP " + status);
    }

    /** Null si a la oferta le falta algo imprescindible para guardarla o enlazarla: se descarta solo esa. */
    private static ExternalJob toExternalJob(JoobleJob job) {
        if (job == null || job.id() == null || job.id().isBlank() || job.id().length() > MAX_EXTERNAL_ID) {
            return null;
        }
        String title = HtmlText.toPlainText(job.title(), MAX_TITLE);
        String link = job.link() == null ? "" : job.link().strip();
        if (title == null || link.length() > MAX_LINK || !HTTP_LINK.matcher(link).matches()) {
            return null;
        }
        return new ExternalJob(job.id(), title, HtmlText.toPlainText(job.company(), MAX_COMPANY),
                HtmlText.toPlainText(job.location(), MAX_LOCATION), HtmlText.toPlainText(job.snippet(), MAX_SNIPPET),
                HtmlText.toPlainText(job.salary(), MAX_SALARY_TEXT), HtmlText.toPlainText(job.source(), MAX_PUBLISHER),
                link, toDate(job.updated()));
    }

    /** {@code updated} trae fecha y hora sin zona: solo interesa el día. Si no se entiende, no hay fecha. */
    private static LocalDate toDate(String updated) {
        if (updated == null || updated.length() < ISO_DATE_LENGTH) {
            return null;
        }
        try {
            return LocalDate.parse(updated.substring(0, ISO_DATE_LENGTH));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** La documentación de Jooble define {@code radius} como texto: {@code "26"}, no {@code 26}. */
    private record JoobleRequest(String keywords, String location, String radius) {
    }

    private record JoobleResponse(List<JoobleJob> jobs) {
    }

    /** {@code source} es el portal de origen. {@code id} es un entero de 64 bits con signo; se lee como texto. */
    private record JoobleJob(String id, String title, String company, String location, String snippet, String salary,
            String source, String link, String updated) {
    }
}
