package com.jobpilot.jobsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.jobpilot.shared.error.JobSourceUnavailableException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;

/**
 * JP-BE-09: la clave de Jooble va en la ruta de la URL, así que no puede aparecer ni en los logs ni en la excepción, ni
 * siquiera cuando falla la petición. Usa el cliente HTTP real contra un servidor local, con todos los logs en DEBUG
 * salvo el que fija application.yml.
 */
@ExtendWith(OutputCaptureExtension.class)
class JoobleKeyLeakTest {

    private static final String KEY = "clave-secreta-0123456789";
    private static final String WEB_CLIENT_LOGGER = "org.springframework.web.client";
    private static final JobQuery QUERY = new JobQuery("java", "Sevilla", 26);

    private final CountDownLatch release = new CountDownLatch(1);
    private final AtomicReference<String> receivedPath = new AtomicReference<>();
    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    private final Logger webClient = (Logger) LoggerFactory.getLogger(WEB_CLIENT_LOGGER);
    private final Level originalRoot = root.getLevel();
    private final Level originalWebClient = webClient.getLevel();

    private ExecutorService executor;
    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        Object configured = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).getFirst()
                .getProperty("logging.level." + WEB_CLIENT_LOGGER);
        assertThat(configured).as("nivel fijado en application.yml").isEqualTo("INFO");
        root.setLevel(Level.DEBUG);
        webClient.setLevel(Level.toLevel((String) configured));

        executor = Executors.newCachedThreadPool();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.start();
    }

    @AfterEach
    void tearDown() {
        release.countDown();
        server.stop(0);
        executor.shutdownNow();
        root.setLevel(originalRoot);
        webClient.setLevel(originalWebClient);
    }

    private JoobleJobSource source(Duration timeout) {
        return new JoobleJobSource(JobSourceConfig.joobleClient(timeout), new JobSearchProperties.Jooble(
                "http://localhost:" + server.getAddress().getPort() + "/api/", KEY, timeout));
    }

    private void respond(int status, String body) {
        server.createContext("/", exchange -> {
            receivedPath.set(exchange.getRequestURI().getPath());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private static void assertNoKey(Throwable thrown, CapturedOutput output) {
        assertThat(thrown).isInstanceOf(JobSourceUnavailableException.class).hasNoCause().hasNoSuppressedExceptions();
        StringWriter trace = new StringWriter();
        thrown.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString()).doesNotContain(KEY);
        assertThat(output).doesNotContain(KEY);
    }

    @Test
    void laClaveViajaEnLaRutaPeroNoSeRegistraCuandoTodoVaBien(CapturedOutput output) {
        respond(200, "{\"jobs\": []}");

        assertThat(source(Duration.ofSeconds(5)).search(QUERY)).isEmpty();

        assertThat(receivedPath.get()).isEqualTo("/api/" + KEY);
        assertThat(output).doesNotContain(KEY);
    }

    /** El cuerpo del error también lleva la clave: tampoco se puede registrar. */
    @ParameterizedTest
    @ValueSource(ints = {403, 500})
    void noApareceConUnErrorHttp(int status, CapturedOutput output) {
        respond(status, "{\"error\": \"" + KEY + "\"}");

        assertNoKey(catchThrowable(() -> source(Duration.ofSeconds(5)).search(QUERY)), output);
        assertThat(output).contains(Integer.toString(status));
    }

    @Test
    void noApareceConUnJsonNoValido(CapturedOutput output) {
        respond(200, "{\"jobs\": " + KEY);

        assertNoKey(catchThrowable(() -> source(Duration.ofSeconds(5)).search(QUERY)), output);
    }

    @Test
    void noApareceCuandoSeAgotaElTiempo(CapturedOutput output) {
        server.createContext("/", exchange -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        assertNoKey(catchThrowable(() -> source(Duration.ofMillis(300)).search(QUERY)), output);
    }

    @Test
    void noApareceSiNoSePuedeConectar(CapturedOutput output) {
        JoobleJobSource source = source(Duration.ofSeconds(5));
        server.stop(0);

        assertNoKey(catchThrowable(() -> source.search(QUERY)), output);
    }

    @Test
    void noApareceEnElToStringDeLaConfiguracion() {
        JobSearchProperties properties = new JobSearchProperties("jooble", 20,
                new JobSearchProperties.Jooble("https://jooble.test/api/", KEY, Duration.ofSeconds(10)));

        assertThat(properties.toString()).doesNotContain(KEY);
    }
}
