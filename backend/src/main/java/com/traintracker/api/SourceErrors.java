package com.traintracker.api;

import com.traintracker.tracking.DataSourceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** What every endpoint answers when the train data can't be reached. */
@RestControllerAdvice
public class SourceErrors {

    private static final Logger log = LoggerFactory.getLogger(SourceErrors.class);

    @ExceptionHandler(DataSourceException.class)
    ProblemDetail sourceUnavailable(DataSourceException e) {
        log.warn("Train data source failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Train data is unavailable right now");
    }
}
