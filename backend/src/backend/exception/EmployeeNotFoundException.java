package backend.exception;

/**
 * Thrown when an employee ID does not exist in the employee store.
 */
public class EmployeeNotFoundException extends HrException {

    public EmployeeNotFoundException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 404;
    }
}
