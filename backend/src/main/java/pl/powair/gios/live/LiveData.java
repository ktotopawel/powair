package pl.powair.gios.live;

import java.util.List;

public record LiveData(String sensorCode, List<LiveRow> rows) {

    public LiveData {
        rows = List.copyOf(rows);
    }
}
