package backend;

// Parent of all custom exceptions. Each has an HTTP status.
public class HrException extends Exception {
    final int status;

    HrException(String message, int status) {
        super(message);
        this.status = status;
    }

    // No employee has this ID.
    public static class EmployeeNotFoundException extends HrException {
        EmployeeNotFoundException(String id) {
            super("No employee found with ID '" + id + "'.", 404);
        }
    }

    // A missing or wrong value in a form.
    public static class InvalidInputException extends HrException {
        InvalidInputException(String message) {
            super(message, 400);
        }
    }

    // A review score that is not a whole number from 1 to 5.
    public static class InvalidReviewScoreException extends HrException {
        InvalidReviewScoreException(String message) {
            super(message, 400);
        }
    }

    // The employee ID is already taken.
    public static class DuplicateEmployeeIdException extends HrException {
        DuplicateEmployeeIdException(String message) {
            super(message, 409);
        }
    }

    // Not enough annual leave left.
    public static class InsufficientLeaveBalanceException extends HrException {
        InsufficientLeaveBalanceException(String message) {
            super(message, 422);
        }
    }

    // A promotion rule failed (carries the full checklist)
    public static class NotEligibleForPromotionException extends HrException {
        final Employee.Rule[] checks;

        NotEligibleForPromotionException(String message, Employee.Rule[] checks) {
            super(message, 422);
            this.checks = checks;
        }
    }

    // Signed in, but not allowed (e.g. employee on an HR page)
    public static class AccessDeniedException extends HrException {
        AccessDeniedException() {
            super("You do not have access to this request.", 403);
        }
    }

    // Wrong username or password, or the session has expired.
    public static class InvalidLoginException extends HrException {
        InvalidLoginException(String message) {
            super(message, 401);
        }
    }

    // The AI has no key or could not answer
    public static class AIServiceException extends HrException {
        AIServiceException(String message) {
            super(message, 503);
        }
    }

    // A data file could not be saved.
    public static class StorageException extends HrException {
        StorageException(String message) {
            super(message, 500);
        }
    }
}
