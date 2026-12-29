package com.traintracker.api;

import com.traintracker.tracking.DataSourceException;
import com.traintracker.trips.InvalidTripException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** What every endpoint answers when something is wrong that isn't its own business. */
@RestControllerAdvice
public class ApiErrors {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(DataSourceException.class)
    ProblemDetail sourceUnavailable(DataSourceException e) {
        log.warn("Train data source failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Train data is unavailable right now");
    }

    @ExceptionHandler(InvalidTripException.class)
    ProblemDetail invalid(InvalidTripException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
