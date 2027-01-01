package org.atypical.carabassa.core.exception;

/** Another operation has the dataset locked for longer than the database waits. Trying again later can work. */
public class DatasetBusyException extends RuntimeException {

    private static final long serialVersionUID = 4790329532706125519L;

    public DatasetBusyException(String errorMessage, Throwable cause) {
        super(errorMessage, cause);
    }

}
