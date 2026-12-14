package it.unicam.hackhub.exception;

/**
 * A business rule rejected the requested operation (for example, an invalid lifecycle transition
 * or a duplicate registration). Mapped to HTTP 409 Conflict.
 */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }
}
