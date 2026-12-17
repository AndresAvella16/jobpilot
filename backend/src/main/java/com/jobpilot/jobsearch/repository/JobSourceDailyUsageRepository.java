package com.jobpilot.jobsearch.repository;

import com.jobpilot.jobsearch.domain.JobSourceDailyUsage;
import com.jobpilot.jobsearch.domain.JobSourceDailyUsageId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobSourceDailyUsageRepository extends JpaRepository<JobSourceDailyUsage, JobSourceDailyUsageId> {
}
