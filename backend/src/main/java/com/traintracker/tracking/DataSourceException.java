package com.traintracker.tracking;

/** The train data source could not answer. */
public class DataSourceException extends RuntimeException {

    public DataSourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
