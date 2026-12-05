package pl.powair.gios.live;

public class GiosDataFormatException extends RuntimeException {

    public GiosDataFormatException(String message) {
        super(message);
    }

    public GiosDataFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
