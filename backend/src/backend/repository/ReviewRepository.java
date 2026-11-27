package backend.repository;

import backend.model.Review;
import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Array-based store for performance reviews (data/reviews.txt).
 * Same pattern as EmployeeRepository: Review[] + reviewCount.
 */
public class ReviewRepository {

    public static final String FILE = "reviews.txt";

    private Review[] reviews = new Review[20];
    private int reviewCount = 0;

    public synchronized void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        reviewCount = 0;
        for (String line : lines) {
            try {
                addToArray(Review.fromFileLine(line));
            } catch (RuntimeException e) {
                System.err.println("Skipping bad line in " + FILE + ": " + line);
            }
        }
    }

    public synchronized void save() {
        String[] lines = new String[reviewCount];
        for (int i = 0; i < reviewCount; i++) {
            lines[i] = reviews[i].toFileLine();
        }
        CsvUtil.writeLines(FILE, lines, reviewCount);
    }

    public synchronized void add(Review review) {
        addToArray(review);
        save();
    }

    public synchronized Review findById(String id) {
        for (int i = 0; i < reviewCount; i++) {
            if (reviews[i].getId().equalsIgnoreCase(id)) {
                return reviews[i];
            }
        }
        return null;
    }

    public synchronized Review[] getAll() {
        Review[] copy = new Review[reviewCount];
        for (int i = 0; i < reviewCount; i++) {
            copy[i] = reviews[i];
        }
        return copy;
    }

    /**
     * All reviews of one employee, sorted oldest -> newest
     * (simple insertion sort on year/quarter).
     */
    public synchronized Review[] findByEmployee(String employeeId) {
        int matches = 0;
        for (int i = 0; i < reviewCount; i++) {
            if (reviews[i].getEmployeeId().equalsIgnoreCase(employeeId)) {
                matches++;
            }
        }
        Review[] result = new Review[matches];
        int n = 0;
        for (int i = 0; i < reviewCount; i++) {
            if (reviews[i].getEmployeeId().equalsIgnoreCase(employeeId)) {
                result[n++] = reviews[i];
            }
        }
        sortByPeriod(result);
        return result;
    }

    /** True if the employee already has a review for that year and quarter. */
    public synchronized boolean exists(String employeeId, int year, int quarter) {
        for (int i = 0; i < reviewCount; i++) {
            Review r = reviews[i];
            if (r.getEmployeeId().equalsIgnoreCase(employeeId) && r.getYear() == year && r.getQuarter() == quarter) {
                return true;
            }
        }
        return false;
    }

    public synchronized String nextId() {
        int max = 0;
        for (int i = 0; i < reviewCount; i++) {
            try {
                max = Math.max(max, Integer.parseInt(reviews[i].getId().substring(1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return String.format("R%03d", max + 1);
    }

    /** Insertion sort: oldest period first. */
    public static void sortByPeriod(Review[] list) {
        for (int i = 1; i < list.length; i++) {
            Review current = list[i];
            int j = i - 1;
            while (j >= 0 && list[j].getSortKey() > current.getSortKey()) {
                list[j + 1] = list[j];
                j--;
            }
            list[j + 1] = current;
        }
    }

    private void addToArray(Review review) {
        if (reviewCount == reviews.length) {
            Review[] bigger = new Review[reviews.length * 2];
            for (int i = 0; i < reviewCount; i++) {
                bigger[i] = reviews[i];
            }
            reviews = bigger;
        }
        reviews[reviewCount++] = review;
    }
}
