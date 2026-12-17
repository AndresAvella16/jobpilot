package com.jobpilot.jobsearch;

import com.jobpilot.jobsearch.domain.RemoteDetector;
import java.time.LocalDate;

/**
 * Oferta recibida de una fuente, lista para guardarse en {@code external_offers}: textos sin HTML y recortados a su
 * longitud. {@code externalId}, {@code title} y {@code link} nunca son null; los demás textos son null si no vienen.
 */
public record ExternalJob(
        String externalId,
        String title,
        String company,
        String location,
        String snippet,
        String salaryText,
        String publisher,
        String link,
        LocalDate postedOn) {

    /** Se detecta remoto en el título, la ubicación o el extracto (HU-06). */
    public boolean remote() {
        return RemoteDetector.isRemote(title, location, snippet);
    }
}
