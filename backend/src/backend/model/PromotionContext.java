package backend.model;

/**
 * The facts an employee needs to decide whether it is eligible for promotion.
 * PromotionService calculates these from the review and promotion stores and
 * passes them to Employee.checkPromotionEligibility(...).
 */
public class PromotionContext {

    private final int monthsOfService;          // since join date
    private final int monthsAtGrade;            // since reaching current grade
    private final int reviewCount;
    private final double averageOfLastTwo;      // 0 if fewer than 2 reviews
    private final double averageOfAll;          // 0 if no reviews
    private final int monthsSinceLastPromotion; // -1 if never promoted

    public PromotionContext(int monthsOfService, int monthsAtGrade, int reviewCount,
                            double averageOfLastTwo, double averageOfAll, int monthsSinceLastPromotion) {
        this.monthsOfService = monthsOfService;
        this.monthsAtGrade = monthsAtGrade;
        this.reviewCount = reviewCount;
        this.averageOfLastTwo = averageOfLastTwo;
        this.averageOfAll = averageOfAll;
        this.monthsSinceLastPromotion = monthsSinceLastPromotion;
    }

    public int getMonthsOfService() { return monthsOfService; }
    public int getMonthsAtGrade() { return monthsAtGrade; }
    public int getReviewCount() { return reviewCount; }
    public double getAverageOfLastTwo() { return averageOfLastTwo; }
    public double getAverageOfAll() { return averageOfAll; }
    public int getMonthsSinceLastPromotion() { return monthsSinceLastPromotion; }
}
