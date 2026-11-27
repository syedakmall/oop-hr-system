package backend.exception;

/**
 * Thrown by AuthService when the username or password does not match data/admin.txt.
 */
public class InvalidLoginException extends HrException {

    public InvalidLoginException(String message) {
        super(message);
    }

    @Override
    public int getHttpStatus() {
        return 401;
    }
}
