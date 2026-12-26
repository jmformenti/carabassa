package org.atypical.carabassa.core.exception;

public class EntityExistsException extends RuntimeException {

    private static final long serialVersionUID = -4461830445358974905L;

    public EntityExistsException() {
        super();
    }

    public EntityExistsException(String errorMessage) {
        super(errorMessage);
    }

}
