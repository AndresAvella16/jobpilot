package com.jobpilot.jobsearch;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.shared.config.ClockConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;

/**
 * JP-BE-09: {@code JOB_SOURCE_MODE} elige la fuente de ofertas. Carga el application.yml de la aplicación (y no el de
 * test, que fija la fuente fake) para comprobar también el nombre de las variables. Ningún caso llama a Jooble.
 */
class JobSourceConfigTest {

    private static final String KEY = "clave-ficticia-0123456789";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(JobSourceConfigTest::loadApplicationYaml)
            .withUserConfiguration(ClockConfig.class, JobSourceConfig.class)
            .withPropertyValues("JOB_SOURCE_MODE=", "JOOBLE_API_KEY=");

    private static void loadApplicationYaml(ConfigurableApplicationContext context) {
        try {
            new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                    .forEach(source -> context.getEnvironment().getPropertySources().addLast(source));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "fake", "FAKE", "Fake"})
    void vacioOFakeUsaLaFuenteDeEjemploSinClave(String mode) {
        runner.withPropertyValues("JOB_SOURCE_MODE=" + mode).run(context ->
                assertThat(context.getBean(JobSource.class)).isInstanceOf(FakeJobSource.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jooble", "JOOBLE", "Jooble"})
    void joobleConClaveUsaElAdaptadorDeJooble(String mode) {
        runner.withPropertyValues("JOB_SOURCE_MODE=" + mode, "JOOBLE_API_KEY=" + KEY).run(context ->
                assertThat(context.getBean(JobSource.class)).isInstanceOf(JoobleJobSource.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void joobleSinClaveNoArranca(String key) {
        runner.withPropertyValues("JOB_SOURCE_MODE=jooble", "JOOBLE_API_KEY=" + key).run(context ->
                assertThat(context).getFailure().rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("JOOBLE_API_KEY")
                        .hasMessageContaining("JOB_SOURCE_MODE=jooble"));
    }

    /** El mensaje no repite el valor recibido: podría ser la clave, pegada en la variable equivocada. */
    @ParameterizedTest
    @ValueSource(strings = {"joble", "real", "adzuna", "jooble,fake", KEY})
    void unValorDesconocidoNoArrancaYDiceLosValoresValidos(String mode) {
        runner.withPropertyValues("JOB_SOURCE_MODE=" + mode, "JOOBLE_API_KEY=" + KEY).run(context ->
                assertThat(context).getFailure().rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("JOB_SOURCE_MODE")
                        .hasMessageContaining("vacío")
                        .hasMessageContaining("fake")
                        .hasMessageContaining("jooble")
                        .hasMessageNotContaining(KEY));
    }

    @Test
    void losValoresPorDefectoSonLosDelReadme() {
        runner.run(context -> {
            JobSearchProperties properties = context.getBean(JobSearchProperties.class);
            assertThat(properties.dailyRequestLimit()).isEqualTo(20);
            assertThat(properties.jooble().baseUrl()).isEqualTo("https://es.jooble.org/api/");
            assertThat(properties.jooble().timeout()).isEqualTo(Duration.ofSeconds(10));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "32768"})
    void unLimiteDiarioNoValidoNoArranca(String limit) {
        runner.withPropertyValues("jobpilot.job-search.daily-request-limit=" + limit)
                .run(context -> assertThat(context).hasFailed());
    }
}
