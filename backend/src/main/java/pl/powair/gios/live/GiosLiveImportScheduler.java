package pl.powair.gios.live;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
@Slf4j
public class GiosLiveImportScheduler {

    private final GiosLiveImport liveImport;
    private final GiosLiveProperties properties;
    private final TaskExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public GiosLiveImportScheduler(GiosLiveImport liveImport,
                                   GiosLiveProperties properties,
                                   @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.liveImport = liveImport;
        this.properties = properties;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        if (properties.enabled() && properties.runOnStartup()) {
            log.info("GIOŚ live import requested on startup");
            trigger();
        }
    }

    @Scheduled(cron = "${powair.gios.live.cron}", zone = "Europe/Warsaw")
    public void runHourly() {
        if (!properties.enabled()) {
            return;
        }
        log.info("GIOŚ live import triggered by schedule");
        trigger();
    }

    boolean trigger() {
        if (!running.compareAndSet(false, true)) {
            log.warn("GIOŚ live import is already running, skipping this trigger");
            return false;
        }
        try {
            executor.execute(this::runAndRelease);
            return true;
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    private void runAndRelease() {
        try {
            liveImport.run();
        } catch (RuntimeException e) {
            log.error("GIOŚ live import failed", e);
        } finally {
            running.set(false);
        }
    }
}
