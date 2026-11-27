package backend.exception;

/**
 * Thrown for any other invalid request data (missing fields, bad dates, overlapping leave, duplicate review, deactivated employee ...).
 */
public class InvalidInputException extends HrException {

    public InvalidInputException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 400;
    }
}
