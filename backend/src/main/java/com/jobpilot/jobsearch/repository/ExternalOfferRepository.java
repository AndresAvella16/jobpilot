package com.jobpilot.jobsearch.repository;

import com.jobpilot.jobsearch.domain.ExternalOffer;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExternalOfferRepository extends JpaRepository<ExternalOffer, UUID> {
}
