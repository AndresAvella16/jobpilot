package com.jobpilot.jobsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.jobpilot.jobsearch.domain.JobSourceType;
import com.jobpilot.shared.error.JobSourceUnavailableException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** JP-BE-09: petición a Jooble y conversión de su respuesta. Las respuestas son inventadas, con la forma de la real. */
@ExtendWith(OutputCaptureExtension.class)
class JoobleJobSourceTest {

    private static final JobQuery QUERY = new JobQuery("desarrollador java", "Sevilla", 26);

    private MockRestServiceServer server;

    private JoobleJobSource source;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        source = new JoobleJobSource(builder, new JobSearchProperties.Jooble(
                "https://jooble.test/api/", "clave-ficticia", Duration.ofSeconds(10)));
    }

    @AfterEach
    void verifySinglePage() {
        server.verify();
    }

    private void respond(String json) {
        server.expect(once(), requestTo("https://jooble.test/api/clave-ficticia"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static String job(String id, String title, String link) {
        return "{\"id\": %s, \"title\": %s, \"link\": %s}".formatted(id, title, link);
    }

    private static String jobs(String... jobs) {
        return "{\"totalCount\": " + jobs.length + ", \"jobs\": [" + String.join(",", jobs) + "]}";
    }

    @Test
    void esLaFuenteJooble() {
        assertThat(source.type()).isEqualTo(JobSourceType.JOOBLE);
    }

    /** El radio va como texto: así lo pide la documentación oficial de Jooble. */
    @Test
    void enviaUnaSolaPeticionConElPuestoLaCiudadYElRadioComoTexto() {
        server.expect(once(), requestTo("https://jooble.test/api/clave-ficticia"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"keywords": "desarrollador java", "location": "Sevilla", "radius": "26"}""",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess(jobs(), MediaType.APPLICATION_JSON));

        assertThat(source.search(QUERY)).isEmpty();
    }

    @Test
    void convierteUnaOfertaConHtmlIdNegativoYSalarioVacio() {
        respond("""
                {"totalCount": 40, "jobs": [{
                  "title": "Desarrollador/a <b>Java</b>",
                  "location": "Sevilla",
                  "snippet": "&nbsp;...equipo &aacute;gil con <b>Java</b> y Spring Boot...\\r\\n Teletrabajo&nbsp;...",
                  "salary": "",
                  "source": "portal.example",
                  "type": "Completa",
                  "link": "https://jooble.test/jdp/-8123456789012345678",
                  "company": "Empresa Ficticia S.L.",
                  "updated": "2026-12-01T10:20:30.0000000",
                  "id": -8123456789012345678
                }]}""");

        List<ExternalJob> jobs = source.search(QUERY);

        assertThat(jobs).containsExactly(new ExternalJob("-8123456789012345678", "Desarrollador/a Java",
                "Empresa Ficticia S.L.", "Sevilla", "...equipo ágil con Java y Spring Boot... Teletrabajo ...", null,
                "portal.example", "https://jooble.test/jdp/-8123456789012345678", LocalDate.of(2026, 12, 1)));
        assertThat(jobs.getFirst().remote()).isTrue();
    }

    @Test
    void recortaLosTextosALaLongitudDeSuColumna() {
        respond("""
                {"jobs": [{"id": 1, "title": "%s", "company": "%s", "location": "%s", "snippet": "%s", "salary": "%s",
                           "source": "%s", "link": "https://jooble.test/1"}]}""".formatted("t".repeat(400),
                "c".repeat(400), "l".repeat(400), "s".repeat(2000), "e".repeat(400), "p".repeat(400)));

        ExternalJob job = source.search(QUERY).getFirst();

        assertThat(job.title()).hasSize(300);
        assertThat(job.company()).hasSize(200);
        assertThat(job.location()).hasSize(200);
        assertThat(job.snippet()).hasSize(1000);
        assertThat(job.salaryText()).hasSize(120);
        assertThat(job.publisher()).hasSize(120);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"ayer\"", "\"2026-13-45T00:00:00\""})
    void unaFechaQueFaltaONoSeEntiendeEsNull(String updated) {
        respond("{\"jobs\": [{\"id\": 1, \"title\": \"Java\", \"link\": \"https://jooble.test/1\", \"updated\": "
                + updated + "}]}");

        assertThat(source.search(QUERY).getFirst().postedOn()).isNull();
    }

    /** Solo se descarta la oferta que no se puede guardar o enlazar, y se registra cuántas, sin la URL ni la clave. */
    @Test
    void descartaLasOfertasSinIdTituloOEnlaceValidoYRegistraCuantas(CapturedOutput output) {
        String link = "\"https://jooble.test/1\"";
        respond(jobs(
                job("null", "\"Sin id\"", link),
                job("\"" + "9".repeat(41) + "\"", "\"Id demasiado largo\"", link),
                job("2", "null", link),
                job("3", "\"<b> </b>\"", link),
                job("4", "\"Sin enlace\"", "null"),
                job("5", "\"Enlace vacío\"", "\"\""),
                job("6", "\"Enlace peligroso\"", "\"javascript:alert(1)\""),
                job("7", "\"Enlace ftp\"", "\"ftp://jooble.test/1\""),
                job("8", "\"Enlace largo\"", "\"https://jooble.test/" + "x".repeat(2048) + "\""),
                "null",
                job("10", "\"Válida\"", "\"HTTP://jooble.test/10\"")));

        assertThat(source.search(QUERY)).extracting(ExternalJob::externalId).containsExactly("10");
        assertThat(output).contains("11 ofertas recibidas").contains("10 descartadas")
                .doesNotContain("clave-ficticia").doesNotContain("jooble.test/api");
    }

    @Test
    void aceptaUnEnlaceDe2048Caracteres() {
        String link = "https://jooble.test/" + "x".repeat(2048 - "https://jooble.test/".length());
        respond(jobs(job("1", "\"Java\"", "\"" + link + "\"")));

        assertThat(source.search(QUERY).getFirst().link()).isEqualTo(link);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "<html>mantenimiento</html>", "{\"jobs\": [", "[]", "{}", "{\"jobs\": null}",
            "{\"jobs\": \"no\"}"})
    void unaRespuestaQueNoSePuedeLeerEsFuenteNoDisponible(String body) {
        respond(body);

        assertThatThrownBy(() -> source.search(QUERY))
                .isInstanceOf(JobSourceUnavailableException.class)
                .hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 400, 403, 404, 429, 500, 503})
    void unEstadoQueNoEs2xxEsFuenteNoDisponible(int status) {
        server.expect(once(), requestTo("https://jooble.test/api/clave-ficticia"))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body(jobs())
                        .contentType(MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> source.search(QUERY))
                .isInstanceOf(JobSourceUnavailableException.class)
                .hasMessageContaining(Integer.toString(status))
                .hasNoCause();
    }
}
