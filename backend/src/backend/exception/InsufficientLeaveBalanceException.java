package backend.exception;

/**
 * Thrown by LeaveService when annual leave would exceed the remaining entitlement for the year.
 */
public class InsufficientLeaveBalanceException extends HrException {

    public InsufficientLeaveBalanceException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 422;
    }
}
