package com.jobpilot.jobsearch;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Elige la fuente de ofertas con {@code JOB_SOURCE_MODE}, sin distinguir mayúsculas: vacío o {@code fake} →
 * {@link FakeJobSource}; {@code jooble} → {@link JoobleJobSource}, que exige {@code JOOBLE_API_KEY}. Con cualquier otro
 * valor la aplicación no arranca: un error al escribirlo no puede pasar por ofertas reales.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobSearchProperties.class)
class JobSourceConfig {

    @Bean
    JobSource jobSource(JobSearchProperties properties, Clock clock) {
        String mode = properties.sourceMode() == null ? "" : properties.sourceMode().toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "", "fake" -> new FakeJobSource(clock);
            case "jooble" -> joobleJobSource(properties.jooble());
            // Sin el valor recibido: podría ser la clave, pegada en la variable equivocada.
            default -> throw new IllegalStateException(
                    "JOB_SOURCE_MODE no es válido. Valores admitidos: vacío o fake (ofertas de ejemplo) y jooble.");
        };
    }

    private static JobSource joobleJobSource(JobSearchProperties.Jooble jooble) {
        if (!StringUtils.hasText(jooble.apiKey())) {
            throw new IllegalStateException("JOB_SOURCE_MODE=jooble requiere la variable de entorno JOOBLE_API_KEY. "
                    + "Defínela o deja JOB_SOURCE_MODE vacío para usar ofertas de ejemplo.");
        }
        return new JoobleJobSource(joobleClient(jooble.timeout()), jooble);
    }

    /** No sigue redirecciones: repetirían en otro servidor una URL que lleva la clave. */
    static RestClient.Builder joobleClient(Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
