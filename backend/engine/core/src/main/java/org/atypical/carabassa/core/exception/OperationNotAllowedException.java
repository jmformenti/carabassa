package org.atypical.carabassa.core.exception;

/** A rule of the application forbids the operation, whoever asks for it. */
public class OperationNotAllowedException extends RuntimeException {

    private static final long serialVersionUID = 6139418217340925117L;

    public OperationNotAllowedException(String errorMessage) {
        super(errorMessage);
    }

}
