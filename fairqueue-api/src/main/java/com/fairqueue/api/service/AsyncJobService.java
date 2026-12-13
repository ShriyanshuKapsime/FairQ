package com.fairqueue.api.service;

import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.SweepCancelledException;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded background job orchestrator for asynchronous controlled experiments and multi-dimensional
 * parameter sweeps, supporting progress polling, cooperative cancellation, partial sweep recovery,
 * and clean shutdown.
 */
@Service
public final class AsyncJobService {

    public enum JobKind {
        EXPERIMENT,
        RESEARCH_SWEEP
    }

    public enum JobStatus {
        SUBMITTED,
        RUNNING,
        COMPLETED,
        CANCELLED,
        FAILED
    }

    public static final class JobState {
        private final String jobId;
        private final JobKind kind;
        private final Instant createdAt;
        private final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        private volatile JobStatus status = JobStatus.SUBMITTED;
        private volatile double fractionComplete = 0.0;
        private volatile String statusMessage = "Queued for execution...";
        private volatile String errorMessage;
        private volatile ExperimentReport experimentResult;
        private volatile ParameterSweepReport sweepResult;

        JobState(String jobId, JobKind kind) {
            this.jobId = jobId;
            this.kind = kind;
            this.createdAt = Instant.now();
        }

        public String getJobId() {
            return jobId;
        }

        public JobKind getKind() {
            return kind;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public JobStatus getStatus() {
            return status;
        }

        public double getFractionComplete() {
            return fractionComplete;
        }

        public String getStatusMessage() {
            return statusMessage;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public ExperimentReport getExperimentResult() {
            return experimentResult;
        }

        public ParameterSweepReport getSweepResult() {
            return sweepResult;
        }

        public boolean requestCancel() {
            cancelFlag.set(true);
            if (status == JobStatus.SUBMITTED || status == JobStatus.RUNNING) {
                statusMessage = "Cancellation requested...";
                return true;
            }
            return false;
        }
    }

    private final FairQueueApplicationService appService;
    private final Map<String, JobState> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executor;

    public AsyncJobService(FairQueueApplicationService appService) {
        this.appService = appService;
        this.executor = new ThreadPoolExecutor(
                1,
                2,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(16),
                runnable -> {
                    Thread t = new Thread(runnable, "fairqueue-api-job-worker");
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    public JobState submitExperiment(
            ExperimentConfig config,
            SimulationWorkload workload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            WeightProfile weightProfile) {
        String jobId = "job-exp-" + UUID.randomUUID().toString().substring(0, 8);
        JobState state = new JobState(jobId, JobKind.EXPERIMENT);
        jobs.put(jobId, state);

        try {
            executor.submit(() -> {
                state.status = JobStatus.RUNNING;
                state.statusMessage = "Starting experiment '" + config.experimentName() + "'...";
                try {
                    ExperimentReport report = appService.executeExperiment(
                            config,
                            workload,
                            policies,
                            resourceSelectionPolicy,
                            weightProfile,
                            state.cancelFlag,
                            (fraction, msg) -> {
                                state.fractionComplete = Math.max(0.0, Math.min(1.0, fraction));
                                state.statusMessage = msg;
                            });
                    state.experimentResult = report;
                    state.fractionComplete = 1.0;
                    state.status = JobStatus.COMPLETED;
                    state.statusMessage = "Completed experiment '" + report.experimentName() + "'.";
                } catch (CancellationException cancelled) {
                    state.status = JobStatus.CANCELLED;
                    state.statusMessage = "Experiment cancelled.";
                } catch (Throwable ex) {
                    state.status = JobStatus.FAILED;
                    state.errorMessage = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    state.statusMessage = "Experiment failed: " + state.errorMessage;
                }
            });
        } catch (RejectedExecutionException ex) {
            jobs.remove(jobId);
            throw new IllegalStateException("Job queue is at capacity; wait for active jobs to finish.");
        }
        return state;
    }

    public JobState submitResearchSweep(
            ParameterSweepConfig config,
            SimulationWorkload baseWorkload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            boolean includeThroughputInPareto) {
        String jobId = "job-sweep-" + UUID.randomUUID().toString().substring(0, 8);
        JobState state = new JobState(jobId, JobKind.RESEARCH_SWEEP);
        jobs.put(jobId, state);

        try {
            executor.submit(() -> {
                state.status = JobStatus.RUNNING;
                state.statusMessage = "Starting parameter sweep '" + config.sweepName() + "'...";
                try {
                    ParameterSweepReport report = appService.executeParameterSweep(
                            config,
                            baseWorkload,
                            policies,
                            resourceSelectionPolicy,
                            includeThroughputInPareto,
                            state.cancelFlag,
                            progress -> {
                                state.fractionComplete = Math.max(0.0, Math.min(1.0, progress.fractionComplete()));
                                state.statusMessage = progress.statusMessage();
                            });
                    state.sweepResult = report;
                    state.fractionComplete = 1.0;
                    state.status = JobStatus.COMPLETED;
                    state.statusMessage = "Completed (" + report.combinationResults().size() + " combinations).";
                } catch (SweepCancelledException cancelled) {
                    state.sweepResult = cancelled.getPartialReport();
                    state.status = JobStatus.CANCELLED;
                    int partialCount = cancelled.getPartialReport() == null
                            ? 0
                            : cancelled.getPartialReport().combinationResults().size();
                    state.statusMessage = "Cancelled (" + partialCount + " partial combinations retained).";
                } catch (CancellationException cancelled) {
                    state.status = JobStatus.CANCELLED;
                    state.statusMessage = "Research sweep cancelled.";
                } catch (Throwable ex) {
                    state.status = JobStatus.FAILED;
                    state.errorMessage = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    state.statusMessage = "Sweep failed: " + state.errorMessage;
                }
            });
        } catch (RejectedExecutionException ex) {
            jobs.remove(jobId);
            throw new IllegalStateException("Job queue is at capacity; wait for active jobs to finish.");
        }
        return state;
    }

    public Optional<JobState> findJob(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
