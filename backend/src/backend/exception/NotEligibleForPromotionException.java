package backend.exception;

import backend.model.RuleCheck;

/**
 * Thrown by Employee.checkPromotionEligibility(...) (and PromotionService)
 * when at least one promotion rule fails.
 *
 * It also carries the full checklist of rules (passed and failed), so the
 * "check" endpoint can catch it and still show every rule to the manager.
 */
public class NotEligibleForPromotionException extends HrException {

    private final RuleCheck[] checks;

    public NotEligibleForPromotionException(String message, RuleCheck[] checks) {
        super(message);
        this.checks = checks;
    }

    public RuleCheck[] getChecks() {
        return checks;
    }

    @Override
    public int getHttpStatus() {
        return 422; // Unprocessable: the request is valid but the business rules say no
    }
}
