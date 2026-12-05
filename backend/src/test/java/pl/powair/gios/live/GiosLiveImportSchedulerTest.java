package pl.powair.gios.live;

import org.junit.jupiter.api.Test;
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

class GiosLiveImportSchedulerTest {

    private final GiosLiveImport liveImport = mock(GiosLiveImport.class);
    private final List<Runnable> submitted = new ArrayList<>();
    private final TaskExecutor capturingExecutor = submitted::add;

    @Test
    void hourlyTriggerRunsTheImport() {
        scheduler(true, false, new SyncTaskExecutor()).runHourly();

        verify(liveImport).run();
    }

    @Test
    void hourlyTriggerDoesNothingWhenDisabled() {
        scheduler(false, false, new SyncTaskExecutor()).runHourly();

        verify(liveImport, never()).run();
    }

    @Test
    void doesNotRunOnStartupByDefault() {
        scheduler(true, false, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport, never()).run();
    }

    @Test
    void runsOnStartupWhenFlagIsSet() {
        scheduler(true, true, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport).run();
    }

    @Test
    void doesNotRunOnStartupWhenDisabled() {
        scheduler(false, true, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport, never()).run();
    }

    @Test
    void runsInTheBackgroundExecutorNotInTheCaller() {
        scheduler(true, false, capturingExecutor).runHourly();

        verify(liveImport, never()).run();
        assertThat(submitted).hasSize(1);
    }

    @Test
    void skipsTriggerWhileImportIsRunning() {
        GiosLiveImportScheduler scheduler = scheduler(true, false, capturingExecutor);

        assertThat(scheduler.trigger()).isTrue();
        assertThat(scheduler.trigger()).isFalse();

        assertThat(submitted).hasSize(1);
    }

    @Test
    void acceptsNextTriggerAfterImportFinished() {
        GiosLiveImportScheduler scheduler = scheduler(true, false, capturingExecutor);
        scheduler.trigger();
        submitted.getFirst().run();

        assertThat(scheduler.trigger()).isTrue();
    }

    @Test
    void acceptsNextTriggerAfterImportFailed() {
        when(liveImport.run()).thenThrow(new IllegalStateException("boom"));
        GiosLiveImportScheduler scheduler = scheduler(true, false, new SyncTaskExecutor());

        scheduler.trigger();
        scheduler.trigger();

        verify(liveImport, times(2)).run();
    }

    private GiosLiveImportScheduler scheduler(boolean enabled, boolean runOnStartup, TaskExecutor executor) {
        return new GiosLiveImportScheduler(liveImport, new GiosLiveProperties(enabled, runOnStartup, false), executor);
    }
}
