package pl.powair.gios.live;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@Slf4j
public class GiosLiveImportScheduler {

    private final GiosLiveImport liveImport;
    private final GiosLiveReprocessing reprocessing;
    private final GiosLiveProperties properties;
    private final TaskExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public GiosLiveImportScheduler(GiosLiveImport liveImport,
                                   GiosLiveReprocessing reprocessing,
                                   GiosLiveProperties properties,
                                   @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.liveImport = liveImport;
        this.reprocessing = reprocessing;
        this.properties = properties;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        List<Step> steps = new ArrayList<>();
        if (properties.reprocessOnStartup()) {
            log.info("GIOŚ reprocessing from MongoDB requested on startup");
            steps.add(new Step("GIOŚ reprocessing", reprocessing::run));
        }
        if (properties.enabled() && properties.runOnStartup()) {
            log.info("GIOŚ live import requested on startup");
            steps.add(new Step("GIOŚ live import", liveImport::run));
        }
        if (!steps.isEmpty()) {
            trigger(steps);
        }
    }

    @Scheduled(cron = "${powair.gios.live.cron}", zone = "Europe/Warsaw")
    public void runHourly() {
        if (!properties.enabled()) {
            return;
        }
        log.info("GIOŚ live import triggered by schedule");
        trigger(List.of(new Step("GIOŚ live import", liveImport::run)));
    }

    boolean trigger(List<Step> steps) {
        if (!running.compareAndSet(false, true)) {
            log.warn("GIOŚ live import or reprocessing is already running, skipping this trigger");
            return false;
        }
        try {
            executor.execute(() -> runAndRelease(steps));
            return true;
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    private void runAndRelease(List<Step> steps) {
        try {
            for (Step step : steps) {
                try {
                    step.task().run();
                } catch (RuntimeException e) {
                    log.error("{} failed", step.name(), e);
                }
            }
        } finally {
            running.set(false);
        }
    }

    record Step(String name, Runnable task) {
    }
}
