package pl.powair.gios.sync;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GiosMetadataSyncSchedulerTest {

    private final GiosMetadataSync sync = mock(GiosMetadataSync.class);
    private final List<Runnable> submitted = new ArrayList<>();
    private final TaskExecutor capturingExecutor = submitted::add;

    @Test
    void doesNotRunOnStartupByDefault() {
        GiosMetadataSyncScheduler scheduler = scheduler(false, new SyncTaskExecutor());

        scheduler.runOnStartup();

        verify(sync, never()).run();
    }

    @Test
    void runsOnStartupWhenFlagIsSet() {
        GiosMetadataSyncScheduler scheduler = scheduler(true, new SyncTaskExecutor());

        scheduler.runOnStartup();

        verify(sync).run();
    }

    @Test
    void weeklyTriggerRunsTheSync() {
        GiosMetadataSyncScheduler scheduler = scheduler(false, new SyncTaskExecutor());

        scheduler.runWeekly();

        verify(sync).run();
    }

    @Test
    void runsInTheBackgroundExecutorNotInTheCaller() {
        GiosMetadataSyncScheduler scheduler = scheduler(true, capturingExecutor);

        scheduler.runOnStartup();

        verify(sync, never()).run();
        assertThat(submitted).hasSize(1);
    }

    @Test
    void skipsTriggerWhileSyncIsRunning() {
        GiosMetadataSyncScheduler scheduler = scheduler(false, capturingExecutor);

        assertThat(scheduler.trigger()).isTrue();
        assertThat(scheduler.trigger()).isFalse();

        assertThat(submitted).hasSize(1);
    }

    @Test
    void acceptsNextTriggerAfterSyncFinished() {
        GiosMetadataSyncScheduler scheduler = scheduler(false, capturingExecutor);
        scheduler.trigger();
        submitted.getFirst().run();

        assertThat(scheduler.trigger()).isTrue();

        assertThat(submitted).hasSize(2);
    }

    @Test
    void acceptsNextTriggerAfterSyncFailed() {
        when(sync.run()).thenThrow(new IllegalStateException("boom"));
        GiosMetadataSyncScheduler scheduler = scheduler(false, new SyncTaskExecutor());

        scheduler.trigger();
        scheduler.trigger();

        verify(sync, times(2)).run();
    }

    @Test
    void schedulerExistsByDefault() {
        contextRunner().run(context -> assertThat(context).hasSingleBean(GiosMetadataSyncScheduler.class));
    }

    @Test
    void enabledFalseRemovesTheScheduler() {
        contextRunner()
                .withPropertyValues("powair.gios.sync.enabled=false", "powair.gios.sync.run-on-startup=true")
                .run(context -> assertThat(context).doesNotHaveBean(GiosMetadataSyncScheduler.class));
    }

    private ApplicationContextRunner contextRunner() {
        return new ApplicationContextRunner()
                .withUserConfiguration(PropertiesConfig.class, GiosMetadataSyncScheduler.class)
                .withBean(GiosMetadataSync.class, () -> sync)
                .withBean("applicationTaskExecutor", TaskExecutor.class, SyncTaskExecutor::new);
    }

    private GiosMetadataSyncScheduler scheduler(boolean runOnStartup, TaskExecutor executor) {
        return new GiosMetadataSyncScheduler(sync, new GiosSyncProperties(runOnStartup, null), executor);
    }

    @EnableConfigurationProperties(GiosSyncProperties.class)
    static class PropertiesConfig {
    }
}
