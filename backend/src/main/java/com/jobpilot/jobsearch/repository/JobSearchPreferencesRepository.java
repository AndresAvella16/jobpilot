package com.jobpilot.jobsearch.repository;

import com.jobpilot.jobsearch.domain.JobSearchPreferences;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobSearchPreferencesRepository extends JpaRepository<JobSearchPreferences, UUID> {
}
