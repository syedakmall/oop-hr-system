package backend.util;

import backend.exception.InvalidInputException;

/**
 * Small input-checking helpers shared by the services.
 * Each one throws InvalidInputException with a readable message.
 */
public class Validation {

    /** Text must not be empty. Returns the trimmed text. */
    public static String requireText(String value, String fieldName) throws InvalidInputException {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidInputException(fieldName + " is required.");
        }
        return value.trim();
    }

    /** The value must be one of the allowed options (case-insensitive). Returns the official spelling. */
    public static String requireOneOf(String value, String[] options, String fieldName) throws InvalidInputException {
        if (value != null) {
            for (String option : options) {
                if (option.equalsIgnoreCase(value.trim())) {
                    return option;
                }
            }
        }
        String list = "";
        for (int i = 0; i < options.length; i++) {
            list += (i > 0 ? ", " : "") + options[i];
        }
        throw new InvalidInputException(fieldName + " must be one of: " + list + ".");
    }

    /** A number must have been supplied and be greater than zero. */
    public static double requirePositive(double value, String fieldName) throws InvalidInputException {
        if (Double.isNaN(value)) {
            throw new InvalidInputException(fieldName + " must be a number.");
        }
        if (value <= 0) {
            throw new InvalidInputException(fieldName + " must be greater than 0.");
        }
        return value;
    }
}
