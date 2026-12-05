package pl.powair.gios.live;

public enum Averaging {
    HOURLY("1g"),
    DAILY("24g");

    private final String dbValue;

    Averaging(String dbValue) {
        this.dbValue = dbValue;
    }

    public String dbValue() {
        return dbValue;
    }

    public static Averaging fromSensorCode(String sensorCode) {
        if (sensorCode == null) {
            return null;
        }
        int dash = sensorCode.lastIndexOf('-');
        if (dash < 0) {
            return null;
        }
        String suffix = sensorCode.substring(dash + 1);
        for (Averaging averaging : values()) {
            if (averaging.dbValue.equals(suffix)) {
                return averaging;
            }
        }
        return null;
    }
}
