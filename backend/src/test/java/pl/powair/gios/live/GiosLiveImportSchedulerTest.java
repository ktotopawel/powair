package pl.powair.gios.live;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GiosLiveImportSchedulerTest {

    private final GiosLiveImport liveImport = mock(GiosLiveImport.class);
    private final GiosLiveReprocessing reprocessing = mock(GiosLiveReprocessing.class);
    private final List<Runnable> submitted = new ArrayList<>();
    private final TaskExecutor capturingExecutor = submitted::add;

    @Test
    void hourlyTriggerRunsTheImport() {
        scheduler(true, false, false, new SyncTaskExecutor()).runHourly();

        verify(liveImport).run();
        verify(reprocessing, never()).run();
    }

    @Test
    void hourlyTriggerDoesNothingWhenDisabled() {
        scheduler(false, false, false, new SyncTaskExecutor()).runHourly();

        verify(liveImport, never()).run();
    }

    @Test
    void doesNothingOnStartupByDefault() {
        scheduler(true, false, false, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport, never()).run();
        verify(reprocessing, never()).run();
    }

    @Test
    void runsImportOnStartupWhenFlagIsSet() {
        scheduler(true, true, false, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport).run();
    }

    @Test
    void doesNotRunImportOnStartupWhenDisabled() {
        scheduler(false, true, false, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport, never()).run();
    }

    @Test
    void reprocessesOnStartupEvenWhenImportIsDisabled() {
        scheduler(false, false, true, new SyncTaskExecutor()).runOnStartup();

        verify(reprocessing).run();
        verify(liveImport, never()).run();
    }

    @Test
    void reprocessesBeforeImportWhenBothFlagsAreSet() {
        scheduler(true, true, true, new SyncTaskExecutor()).runOnStartup();

        InOrder order = inOrder(reprocessing, liveImport);
        order.verify(reprocessing).run();
        order.verify(liveImport).run();
    }

    @Test
    void importStillRunsWhenReprocessingFails() {
        when(reprocessing.run()).thenThrow(new IllegalStateException("boom"));

        scheduler(true, true, true, new SyncTaskExecutor()).runOnStartup();

        verify(liveImport).run();
    }

    @Test
    void startupStepsRunAsOneBackgroundTask() {
        scheduler(true, true, true, capturingExecutor).runOnStartup();

        verify(reprocessing, never()).run();
        verify(liveImport, never()).run();
        assertThat(submitted).hasSize(1);
    }

    @Test
    void hourlyTriggerIsSkippedWhileReprocessingRuns() {
        GiosLiveImportScheduler scheduler = scheduler(true, false, true, capturingExecutor);
        scheduler.runOnStartup();

        scheduler.runHourly();

        assertThat(submitted).hasSize(1);
    }

    @Test
    void acceptsNextTriggerAfterRunFinished() {
        GiosLiveImportScheduler scheduler = scheduler(true, false, false, capturingExecutor);
        scheduler.runHourly();
        submitted.getFirst().run();

        scheduler.runHourly();

        assertThat(submitted).hasSize(2);
    }

    @Test
    void acceptsNextTriggerAfterImportFailed() {
        when(liveImport.run()).thenThrow(new IllegalStateException("boom"));
        GiosLiveImportScheduler scheduler = scheduler(true, false, false, new SyncTaskExecutor());

        scheduler.runHourly();
        scheduler.runHourly();

        verify(liveImport, times(2)).run();
    }

    private GiosLiveImportScheduler scheduler(boolean enabled, boolean runOnStartup, boolean reprocessOnStartup,
                                              TaskExecutor executor) {
        return new GiosLiveImportScheduler(liveImport, reprocessing,
                new GiosLiveProperties(enabled, runOnStartup, reprocessOnStartup), executor);
    }
}
