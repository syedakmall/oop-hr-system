package backend.exception;

/**
 * Thrown by EmployeeService when a new employee uses an ID that is already taken.
 */
public class DuplicateEmployeeIdException extends HrException {

    public DuplicateEmployeeIdException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 409;
    }
}
