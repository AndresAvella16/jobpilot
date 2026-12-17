package com.jobpilot.shared.error;

/**
 * La fuente de ofertas ha fallado, no ha respondido a tiempo o ha devuelto algo que no se puede leer (→ 502). No admite
 * causa a propósito: las excepciones HTTP llevan en su mensaje la URL de Jooble, que contiene la API key.
 */
public class JobSourceUnavailableException extends RuntimeException {

    public JobSourceUnavailableException(String message) {
        super(message);
    }
}
