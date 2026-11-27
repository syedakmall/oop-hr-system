package backend.exception;

/**
 * Thrown by ReviewService when a KPI score is not a whole number from 1 to 5.
 */
public class InvalidReviewScoreException extends HrException {

    public InvalidReviewScoreException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 400;
    }
}
