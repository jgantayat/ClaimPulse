package com.claimpulse.user.common;

/**
 * Base class for "the request is fine, but it clashes with the current state of the data".
 * ApiExceptionHandler turns every subclass into an HTTP 409.
 *
 * <p>No HTTP type appears here on purpose: services say WHAT went wrong,
 * the web layer decides which status code that is.
 */
public abstract class ConflictException extends RuntimeException {

    /** Stable and machine-readable: becomes the last part of the ProblemDetail "type". */
    private final String code;

    protected ConflictException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
