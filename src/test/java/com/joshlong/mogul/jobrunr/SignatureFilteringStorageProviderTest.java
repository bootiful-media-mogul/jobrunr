package com.joshlong.mogul.jobrunr;

import org.jobrunr.jobs.Job;
import org.jobrunr.jobs.JobDetails;
import org.jobrunr.jobs.lambdas.JobRequest;
import org.jobrunr.jobs.lambdas.JobRequestHandler;
import org.jobrunr.jobs.mappers.JobMapper;
import org.jobrunr.jobs.states.ScheduledState;
import org.jobrunr.jobs.states.StateName;
import org.jobrunr.storage.StorageProviderUtils.DatabaseOptions;
import org.jobrunr.utils.mapper.jackson3.Jackson3JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * two services share one set of JobRunr tables; each must only judge the jobs it owns.
 */
@Testcontainers
class SignatureFilteringStorageProviderTest {

	@Container
	static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

	private SignatureFilteringStorageProvider api;

	private SignatureFilteringStorageProvider processors;

	@BeforeEach
	void setUp() {
		var dataSource = new PGSimpleDataSource();
		dataSource.setUrl(postgres.getJdbcUrl());
		dataSource.setUser(postgres.getUsername());
		dataSource.setPassword(postgres.getPassword());
		var jobMapper = new JobMapper(new Jackson3JsonMapper());
		this.api = new SignatureFilteringStorageProvider(dataSource, null, DatabaseOptions.CREATE,
				List.of(new ApiHandler()));
		this.api.setJobMapper(jobMapper);
		this.processors = new SignatureFilteringStorageProvider(dataSource, null, DatabaseOptions.CREATE,
				List.of(new ProcessorsHandler()));
		this.processors.setJobMapper(jobMapper);
	}

	@AfterEach
	void tearDown() {
		this.api.close();
		this.processors.close();
	}

	@Test
	void eachNodeOnlySeesItsOwnScheduledJobSignatures() {
		var later = new ScheduledState(Instant.now().plus(10, ChronoUnit.DAYS));
		this.api.save(new Job(new JobDetails(new ApiRequest()), later));
		this.processors.save(new Job(new JobDetails(new ProcessorsRequest()), later));

		var apiSignature = ApiHandler.class.getName() + ".run(" + ApiRequest.class.getName() + ")";
		var processorsSignature = ProcessorsHandler.class.getName() + ".run(" + ProcessorsRequest.class.getName() + ")";
		assertThat(this.api.getDistinctJobSignatures(StateName.SCHEDULED)).containsExactly(apiSignature);
		assertThat(this.processors.getDistinctJobSignatures(StateName.SCHEDULED)).containsExactly(processorsSignature);
	}

	record ApiRequest() implements JobRequest {

		@Override
		public Class<ApiHandler> getJobRequestHandler() {
			return ApiHandler.class;
		}

	}

	static class ApiHandler implements JobRequestHandler<ApiRequest> {

		@Override
		public void run(ApiRequest request) {
		}

	}

	record ProcessorsRequest() implements JobRequest {

		@Override
		public Class<ProcessorsHandler> getJobRequestHandler() {
			return ProcessorsHandler.class;
		}

	}

	static class ProcessorsHandler implements JobRequestHandler<ProcessorsRequest> {

		@Override
		public void run(ProcessorsRequest request) {
		}

	}

}
