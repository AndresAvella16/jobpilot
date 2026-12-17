package com.jobpilot.jobsearch;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración {@code jobpilot.job-search.*} (application.yml).
 *
 * @param sourceMode        vacío, {@code fake} o {@code jooble}; lo interpreta {@link JobSourceConfig}
 * @param dailyRequestLimit peticiones al día como máximo a cada fuente, entre todos los usuarios (cabe en SMALLINT)
 */
@Validated
@ConfigurationProperties("jobpilot.job-search")
public record JobSearchProperties(
        String sourceMode,
        @Positive @Max(Short.MAX_VALUE) int dailyRequestLimit,
        @NotNull @Valid Jooble jooble) {

    /**
     * @param baseUrl URL de la API, acabada en {@code /}; la clave se añade como último segmento de la ruta
     * @param apiKey  obligatoria solo con la fuente {@code jooble}
     * @param timeout tiempo máximo de cada petición
     */
    public record Jooble(@NotBlank String baseUrl, String apiKey, @NotNull Duration timeout) {

        /** Sin la clave: el {@code toString()} de un record incluye todos sus campos. */
        @Override
        public String toString() {
            return "Jooble[baseUrl=" + baseUrl + ", apiKey=***, timeout=" + timeout + "]";
        }
    }
}
