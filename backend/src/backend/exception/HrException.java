package backend.exception;

/**
 * Parent class of every custom exception in the HR Manager.
 *
 * Each subclass says which HTTP status code it maps to. The API layer
 * (BaseHandler) catches any HrException and turns it into a JSON error:
 *   { "error": "ExceptionName", "message": "readable message" }
 */
public abstract class HrException extends Exception {

    public HrException(String message) {
        super(message);
    }

    /** HTTP status code sent to the frontend when this exception is caught. */
    public abstract int getHttpStatus();
}
