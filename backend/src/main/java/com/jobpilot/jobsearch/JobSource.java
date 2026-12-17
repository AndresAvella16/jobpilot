package com.jobpilot.jobsearch;

import com.jobpilot.jobsearch.domain.JobSourceType;
import java.util.List;

/**
 * Puerto de las fuentes de ofertas (F6). Única puerta de entrada a Jooble: el resto del código no conoce sus DTO ni su
 * URL. Quien la llama reserva antes el cupo ({@code JobSourceQuota}) y no mantiene abierta ninguna transacción.
 */
public interface JobSource {

    /** Fuente a la que se llama: con ella se guarda la oferta y se cuenta el cupo del día. */
    JobSourceType type();

    /**
     * Busca un puesto, con una sola petición (1 página).
     *
     * @throws com.jobpilot.shared.error.JobSourceUnavailableException si la fuente falla, no responde a tiempo o
     *         devuelve algo que no se puede leer
     */
    List<ExternalJob> search(JobQuery query);
}
