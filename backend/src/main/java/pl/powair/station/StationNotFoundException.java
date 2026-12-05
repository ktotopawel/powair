package pl.powair.station;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class StationNotFoundException extends ErrorResponseException {

    public StationNotFoundException(Integer id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Station " + id + " not found"), null);
    }
}
