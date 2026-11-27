package backend.service;

import backend.exception.EmployeeNotFoundException;
import backend.exception.InvalidInputException;
import backend.exception.InvalidReviewScoreException;
import backend.model.Employee;
import backend.model.Review;
import backend.repository.EmployeeRepository;
import backend.repository.ReviewRepository;
import backend.util.DateUtil;
import java.time.LocalDate;

/**
 * Business logic for quarterly performance reviews.
 */
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final EmployeeRepository employeeRepository;

    public ReviewService(ReviewRepository reviewRepository, EmployeeRepository employeeRepository) {
        this.reviewRepository = reviewRepository;
        this.employeeRepository = employeeRepository;
    }

    /** All reviews (or one employee's if employeeId is given), newest first. */
    public Review[] list(String employeeId) throws EmployeeNotFoundException {
        Review[] result;
        if (employeeId == null || employeeId.isEmpty()) {
            result = reviewRepository.getAll();
            ReviewRepository.sortByPeriod(result);
        } else {
            employeeRepository.getById(employeeId); // throws if the employee doesn't exist
            result = reviewRepository.findByEmployee(employeeId);
        }
        // reverse so the newest review comes first
        for (int i = 0; i < result.length / 2; i++) {
            Review tmp = result[i];
            result[i] = result[result.length - 1 - i];
            result[result.length - 1 - i] = tmp;
        }
        return result;
    }

    /**
     * Adds a review after checking:
     *  - employee exists and is active
     *  - quarter is 1–4 and not in the future
     *  - each KPI is a whole number from 1 to 5  (InvalidReviewScoreException)
     *  - only one review per employee per quarter
     */
    public Review add(String employeeId, int year, int quarter, double quality, double delivery,
                      double teamwork, double attendance, String comment)
            throws EmployeeNotFoundException, InvalidInputException, InvalidReviewScoreException {

        Employee employee = employeeRepository.getById(employeeId);
        EmployeeService.requireActive(employee);

        LocalDate today = LocalDate.now();
        if (quarter < 1 || quarter > 4) {
            throw new InvalidInputException("Quarter must be 1, 2, 3 or 4.");
        }
        if (year < 2000 || year * 10 + quarter > today.getYear() * 10 + DateUtil.quarterOf(today)) {
            throw new InvalidInputException("Cannot review " + year + "-Q" + quarter + ": it is in the future.");
        }

        int q = checkScore(quality, "Quality");
        int d = checkScore(delivery, "Delivery");
        int t = checkScore(teamwork, "Teamwork");
        int a = checkScore(attendance, "Attendance");

        if (reviewRepository.exists(employee.getId(), year, quarter)) {
            throw new InvalidInputException(employee.getId() + " already has a review for " + year + "-Q" + quarter
                    + ". Only one review per quarter is allowed.");
        }

        Review review = new Review(reviewRepository.nextId(), employee.getId(), year, quarter, q, d, t, a,
                today, comment == null ? "" : comment.trim());
        reviewRepository.add(review);
        return review;
    }

    /** A KPI score must be a whole number between 1 and 5. */
    private int checkScore(double score, String kpiName) throws InvalidReviewScoreException {
        if (Double.isNaN(score)) {
            throw new InvalidReviewScoreException(kpiName + " score is missing. Give a score from 1 to 5.");
        }
        if (score < 1 || score > 5 || score != Math.floor(score)) {
            throw new InvalidReviewScoreException(kpiName + " score " + backend.util.JsonUtil.number(score)
                    + " is invalid. Scores must be whole numbers from 1 to 5.");
        }
        return (int) score;
    }
}
