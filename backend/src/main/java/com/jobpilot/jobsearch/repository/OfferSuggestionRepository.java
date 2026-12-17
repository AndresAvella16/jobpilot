package com.jobpilot.jobsearch.repository;

import com.jobpilot.jobsearch.domain.OfferSuggestion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfferSuggestionRepository extends JpaRepository<OfferSuggestion, UUID> {

    /** Toda lectura de una sugerencia pasa por aquí: si no es del usuario, no existe (→ 404). */
    Optional<OfferSuggestion> findByIdAndUserId(UUID id, UUID userId);
}
