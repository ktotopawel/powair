package pl.powair.gios.sync;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
@Slf4j
@ConditionalOnProperty(name = "powair.gios.sync.enabled", havingValue = "true", matchIfMissing = true)
public class GiosMetadataSyncScheduler {

    private final GiosMetadataSync sync;
    private final GiosSyncProperties properties;
    private final TaskExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public GiosMetadataSyncScheduler(GiosMetadataSync sync,
                                     GiosSyncProperties properties,
                                     @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.sync = sync;
        this.properties = properties;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        if (properties.runOnStartup()) {
            log.info("GIOŚ metadata sync requested on startup");
            trigger();
        }
    }

    @Scheduled(cron = "${powair.gios.sync.cron}", zone = "Europe/Warsaw")
    public void runWeekly() {
        log.info("GIOŚ metadata sync triggered by schedule");
        trigger();
    }

    boolean trigger() {
        if (!running.compareAndSet(false, true)) {
            log.warn("GIOŚ metadata sync is already running, skipping this trigger");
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
            sync.run();
        } catch (RuntimeException e) {
            log.error("GIOŚ metadata sync failed", e);
        } finally {
            running.set(false);
        }
    }
}
