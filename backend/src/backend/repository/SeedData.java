package backend.repository;

import backend.model.ContractEmployee;
import backend.model.Employee;
import backend.model.FullTimeEmployee;
import backend.model.Intern;
import backend.model.LeaveRecord;
import backend.model.PromotionRecord;
import backend.model.Review;
import backend.util.CsvUtil;
import java.time.LocalDate;

/**
 * Writes realistic Malaysian sample data the very first time the backend runs
 * (when data/employees.txt does not exist yet). Delete the data folder to reset.
 *
 * Dates are calculated relative to today, so the demo always shows a good mix:
 *   ELIGIBLE      E001, E004, E007 (full-time), E010 (contract), E003 (intern conversion)
 *   BORDERLINE    E005 – last two reviews average 3.38, just under 3.5
 *   NOT ELIGIBLE  E002 (promoted 8 months ago), E006 (contract < 24 months),
 *                 E008 (already G5), E009 (new intern, no reviews), E011 (low scores)
 *   DEACTIVATED   E012
 *   TOP GRADE     E013-E016 (G5 software engineers, already at the highest grade)
 */
public class SeedData {

    private static final LocalDate TODAY = LocalDate.now();
    private static final int YEAR = TODAY.getYear();

    private static String[] employeeLines = new String[20];
    private static int employeeCount = 0;
    private static String[] reviewLines = new String[150];
    private static int reviewCount = 0;
    private static String[] leaveLines = new String[40];
    private static int leaveCount = 0;
    private static String[] promotionLines = new String[5];
    private static int promotionCount = 0;

    /** Creates the sample files only if there is no employee file yet. */
    public static void createIfMissing() {
        if (CsvUtil.fileExists(EmployeeRepository.FILE)) {
            return;
        }
        System.out.println("No data found, writing sample data to " + CsvUtil.DATA_DIR + "/ ...");

        // ---------------- Engineering ----------------
        fullTime("E001", "Aisyah binti Rahman", "Engineering", "Senior Software Engineer", 3, 7200, 64, 26, 600);
        reviews("E001", new int[][] { {3, 4, 3, 4}, {4, 3, 4, 4}, {4, 4, 3, 4}, {4, 4, 4, 3}, {4, 4, 4, 4}, {4, 4, 5, 4}, {5, 4, 5, 4}, {5, 5, 5, 4} });

        fullTime("E002", "Tan Wei Ming", "Engineering", "Software Engineer", 2, 4800, 38, 8, 400);
        reviews("E002", new int[][] { {3, 3, 4, 4}, {3, 4, 4, 4}, {4, 3, 4, 4}, {4, 4, 4, 4}, {4, 4, 4, 5}, {4, 4, 4, 5}, {4, 5, 4, 5}, {5, 4, 4, 5} });
        promotion("E002", 1, 2, 4100, 4800, 8, "Promoted from G1 to G2");

        intern("E003", "Muhammad Haziq bin Azman", "Engineering", "Software Engineering Intern", 1200, 7,
                "Universiti Malaya");
        reviews("E003", new int[][] { {4, 3, 4, 4}, {4, 4, 4, 4} });

        // ---------------- Finance ----------------
        fullTime("E004", "Nurul Izzah binti Kamal", "Finance", "Finance Manager", 4, 11500, 98, 36, 800);
        reviews("E004", new int[][] { {4, 4, 4, 4}, {4, 3, 4, 4}, {3, 4, 4, 4}, {4, 4, 4, 3}, {4, 4, 4, 4}, {4, 4, 4, 4}, {4, 3, 4, 4}, {4, 4, 5, 4} });
        promotion("E004", 3, 4, 8600, 9500, 36, "Promoted from G3 to G4");

        fullTime("E005", "Rajesh a/l Subramaniam", "Finance", "Accountant", 2, 5200, 50, 30, 350);
        reviews("E005", new int[][] { {3, 3, 3, 3}, {3, 3, 3, 3}, {3, 3, 4, 3}, {3, 3, 3, 3}, {3, 3, 3, 3}, {3, 3, 4, 3}, {4, 3, 4, 3}, {3, 3, 4, 3} });

        contract("E006", "Lim Mei Ling", "Finance", "Financial Analyst", 2, 5000, 18, 18);
        reviews("E006", new int[][] { {3, 4, 4, 4}, {4, 4, 4, 4}, {4, 4, 4, 4}, {4, 4, 5, 4}, {5, 4, 5, 4} });

        // ---------------- Marketing ----------------
        fullTime("E007", "Siti Aminah binti Yusof", "Marketing", "Marketing Executive", 1, 3200, 26, 26, 250);
        reviews("E007", new int[][] { {3, 3, 3, 3}, {3, 3, 4, 3}, {3, 4, 3, 3}, {3, 4, 4, 3}, {3, 4, 4, 3}, {4, 4, 4, 3}, {4, 4, 4, 3}, {4, 4, 4, 4} });

        fullTime("E008", "Arjun a/l Krishnan", "Marketing", "Head of Marketing", 5, 16500, 120, 40, 1200);
        reviews("E008", new int[][] { {4, 4, 4, 4}, {4, 5, 4, 4}, {5, 4, 4, 5}, {4, 5, 5, 4}, {5, 4, 5, 5}, {5, 4, 5, 4}, {5, 5, 4, 5}, {4, 5, 5, 5} });

        intern("E009", "Chong Kah Yee", "Marketing", "Marketing Intern", 1000, 2, "Universiti Teknologi Malaysia");

        // ---------------- Operations ----------------
        contract("E010", "Mohd Faizal bin Ismail", "Operations", "Operations Coordinator", 2, 4300, 30, 6);
        reviews("E010", new int[][] { {3, 3, 3, 4}, {3, 4, 3, 4}, {4, 3, 3, 4}, {4, 4, 3, 4}, {4, 4, 3, 4}, {4, 4, 4, 4}, {4, 3, 4, 4}, {4, 4, 4, 4} });

        fullTime("E011", "Kavitha a/p Ramasamy", "Operations", "Operations Executive", 2, 4500, 14, 14, 300);
        reviews("E011", new int[][] { {3, 3, 3, 3}, {3, 3, 3, 2}, {3, 3, 3, 3}, {3, 3, 4, 3} });

        Employee hafiz = new FullTimeEmployee("E012", "Hafiz bin Osman", email("Hafiz bin Osman"), "Operations",
                "Logistics Officer", 1, 3000, TODAY.minusMonths(20), TODAY.minusMonths(20), false, 200);
        employeeLines[employeeCount++] = hafiz.toFileLine();
        reviews("E012", new int[][] { {3, 3, 3, 3}, {3, 2, 3, 3} });

        // ---------------- Engineering leadership (top grade G5) ----------------
        fullTime("E013", "Syed Akmal Hadif bin Syed Khairulazrin", "Engineering", "Software Engineer", 5, 18500,
                84, 30, 1200);
        reviews("E013", new int[][] { {4, 4, 4, 5}, {4, 5, 4, 5}, {5, 4, 5, 5}, {5, 5, 4, 5}, {5, 5, 5, 4}, {5, 5, 5, 5}, {5, 5, 5, 5}, {5, 5, 5, 5} });

        fullTime("E014", "Dhiya Khayra binti Mohd Affendy", "Engineering", "Software Engineer", 5, 18500,
                78, 28, 1200);
        reviews("E014", new int[][] { {4, 4, 5, 4}, {4, 5, 4, 5}, {5, 4, 5, 4}, {5, 5, 4, 5}, {5, 5, 5, 4}, {5, 5, 5, 5}, {5, 5, 5, 5}, {5, 5, 5, 5} });

        fullTime("E015", "Nurul Haidah binti Hanan", "Engineering", "Software Engineer", 5, 18500,
                72, 26, 1200);
        reviews("E015", new int[][] { {4, 4, 4, 4}, {4, 4, 5, 4}, {4, 5, 5, 4}, {5, 5, 4, 5}, {5, 4, 5, 5}, {5, 5, 5, 5}, {5, 5, 5, 5}, {5, 5, 5, 5} });

        fullTime("E016", "Muhammad Danish Haqimi Mohd Jafri", "Engineering", "Software Engineer", 5, 18500,
                70, 25, 1200);
        reviews("E016", new int[][] { {4, 3, 4, 4}, {4, 4, 4, 5}, {4, 5, 4, 5}, {5, 4, 5, 5}, {5, 5, 4, 5}, {5, 5, 5, 5}, {5, 5, 5, 5}, {5, 5, 5, 5} });

        // ---------------- Leave ----------------
        leave("E001", LeaveRecord.ANNUAL, date(3, 16), date(3, 20), "Family trip to Langkawi");
        leave("E001", LeaveRecord.MEDICAL, date(7, 8), date(7, 9), "Fever, MC from clinic");
        leave("E002", LeaveRecord.EMERGENCY, date(5, 11), date(5, 11), "Car broke down on the highway");
        leave("E004", LeaveRecord.ANNUAL, date(10, 5), date(10, 9), "Holiday in Japan");
        leave("E005", LeaveRecord.ANNUAL, date(3, 2), date(3, 13), "Family wedding in Ipoh");
        leave("E005", LeaveRecord.ANNUAL, date(8, 3), date(8, 6), "Balik kampung");
        leave("E006", LeaveRecord.ANNUAL, TODAY.minusDays(1), TODAY.plusDays(3), "Year-end break");
        leave("E007", LeaveRecord.ANNUAL, date(4, 20), date(4, 22), "Personal matters");
        leave("E010", LeaveRecord.ANNUAL, date(6, 15), date(6, 18), "Family holiday in Penang");
        leave("E011", LeaveRecord.MEDICAL, date(2, 9), date(2, 13), "Dengue fever, hospitalised");
        leave("E011", LeaveRecord.EMERGENCY, date(9, 21), date(9, 22), "Family emergency");
        leave("E011", LeaveRecord.MEDICAL, date(10, 12), date(10, 12), "Clinic visit");

        // last year's leave (for year-on-year progress) and a few recent days (for week and month)
        leave("E001", LeaveRecord.ANNUAL, lastYear(12, 22), lastYear(12, 24), "Year-end holiday");
        leave("E002", LeaveRecord.MEDICAL, lastYear(11, 20), lastYear(11, 21), "Flu, MC from clinic");
        leave("E004", LeaveRecord.MEDICAL, lastYear(6, 10), lastYear(6, 11), "Back pain");
        leave("E005", LeaveRecord.EMERGENCY, lastYear(9, 3), lastYear(9, 3), "Burst water pipe at home");
        leave("E005", LeaveRecord.MEDICAL, lastYear(2, 17), lastYear(2, 19), "Food poisoning");
        leave("E008", LeaveRecord.ANNUAL, lastYear(4, 14), lastYear(4, 18), "Hari Raya holiday");
        leave("E010", LeaveRecord.ANNUAL, lastYear(8, 11), lastYear(8, 15), "Trip to Sabah");
        leave("E010", LeaveRecord.EMERGENCY, lastYear(10, 7), lastYear(10, 8), "Family emergency");
        leave("E013", LeaveRecord.ANNUAL, lastYear(12, 29), lastYear(12, 31), "Year-end break");
        leave("E014", LeaveRecord.MEDICAL, lastYear(10, 6), lastYear(10, 6), "Dental appointment");
        leave("E002", LeaveRecord.MEDICAL, TODAY.minusDays(9), TODAY.minusDays(9), "Migraine");
        leave("E007", LeaveRecord.ANNUAL, TODAY.minusDays(17), TODAY.minusDays(16), "Personal matters");
        leave("E013", LeaveRecord.ANNUAL, TODAY.minusDays(31), TODAY.minusDays(29), "Short holiday");

        CsvUtil.writeLines(EmployeeRepository.FILE, employeeLines, employeeCount);
        CsvUtil.writeLines(ReviewRepository.FILE, reviewLines, reviewCount);
        CsvUtil.writeLines(LeaveRepository.FILE, leaveLines, leaveCount);
        CsvUtil.writeLines(PromotionRepository.FILE, promotionLines, promotionCount);
    }

    // ---- helpers that build one record each ------------------------------------

    private static void fullTime(String id, String name, String dept, String position, int grade, double salary,
                                 int joinedMonthsAgo, int atGradeMonths, double allowance) {
        Employee e = new FullTimeEmployee(id, name, email(name), dept, position, grade, salary,
                TODAY.minusMonths(joinedMonthsAgo), TODAY.minusMonths(atGradeMonths), true, allowance);
        employeeLines[employeeCount++] = e.toFileLine();
    }

    private static void contract(String id, String name, String dept, String position, int grade, double rate,
                                 int joinedMonthsAgo, int contractMonthsLeft) {
        Employee e = new ContractEmployee(id, name, email(name), dept, position, grade, rate,
                TODAY.minusMonths(joinedMonthsAgo), TODAY.minusMonths(joinedMonthsAgo), true,
                TODAY.plusMonths(contractMonthsLeft));
        employeeLines[employeeCount++] = e.toFileLine();
    }

    private static void intern(String id, String name, String dept, String position, double stipend,
                               int joinedMonthsAgo, String university) {
        Employee e = new Intern(id, name, email(name), dept, position, 1, stipend,
                TODAY.minusMonths(joinedMonthsAgo), TODAY.minusMonths(joinedMonthsAgo), true, university);
        employeeLines[employeeCount++] = e.toFileLine();
    }

    /**
     * Adds reviews for the most recent completed quarters.
     * kpis is oldest -> newest; each row is {quality, delivery, teamwork, attendance}.
     */
    private static void reviews(String employeeId, int[][] kpis) {
        // index of the last completed quarter, counting quarters since year 0
        int lastCompleted = YEAR * 4 + (TODAY.getMonthValue() - 1) / 3 - 1;
        for (int i = 0; i < kpis.length; i++) {
            int q = lastCompleted - (kpis.length - 1 - i);
            int year = q / 4;
            int quarter = q % 4 + 1;
            int[] k = kpis[i];
            LocalDate reviewed = LocalDate.of(year, quarter * 3, 1).plusMonths(1).plusDays(9);
            Review r = new Review(String.format("R%03d", reviewCount + 1), employeeId, year, quarter,
                    k[0], k[1], k[2], k[3], reviewed, comment((k[0] + k[1] + k[2] + k[3]) / 4.0));
            reviewLines[reviewCount++] = r.toFileLine();
        }
    }

    private static void leave(String employeeId, String type, LocalDate start, LocalDate end, String reason) {
        LeaveRecord r = new LeaveRecord(String.format("L%03d", leaveCount + 1), employeeId, type, start, end, reason);
        leaveLines[leaveCount++] = r.toFileLine();
    }

    private static void promotion(String employeeId, int from, int to, double oldSalary, double newSalary,
                                  int monthsAgo, String note) {
        PromotionRecord p = new PromotionRecord(String.format("P%03d", promotionCount + 1), employeeId, from, to,
                oldSalary, newSalary, TODAY.minusMonths(monthsAgo), note);
        promotionLines[promotionCount++] = p.toFileLine();
    }

    private static String comment(double overall) {
        if (overall >= 4.5) return "Outstanding quarter, consistently exceeds expectations and mentors others.";
        if (overall >= 4.0) return "Strong performance, delivers reliably and supports the team.";
        if (overall >= 3.5) return "Solid quarter, meets expectations with some standout work.";
        if (overall >= 3.0) return "Meets most expectations; needs more consistency on delivery timelines.";
        return "Below expectations this quarter, improvement plan discussed.";
    }

    /** "Aisyah binti Rahman" -> aisyah.rahman@flyhigh.my */
    private static String email(String name) {
        String[] words = name.toLowerCase().replace("/", " ").split(" ");
        String last = words[words.length - 1];
        return words[0] + "." + last + "@flyhigh.my";
    }

    private static LocalDate date(int month, int day) {
        return LocalDate.of(YEAR, month, day);
    }

    private static LocalDate lastYear(int month, int day) {
        return LocalDate.of(YEAR - 1, month, day);
    }
}
