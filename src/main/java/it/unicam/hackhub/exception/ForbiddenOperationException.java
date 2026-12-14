package it.unicam.hackhub.exception;

/**
 * The authenticated actor has the right role but is not allowed to act on this specific resource
 * (for example, a staff member who is not the organizer of the hackathon). Mapped to HTTP 403.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
