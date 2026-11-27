package backend;

import backend.HrException.EmployeeNotFoundException;
import backend.HrException.StorageException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;

// All records in plain arrays with counters, saved to .txt files
// Commas and new lines in text are saved as %2C and %0A
public class Data {
    // The data folder (the test uses a temp folder)
    public static final Path DIR = Path.of(System.getProperty("hr.data", "data"));
    public static final int MAX_AI_LOG = 1000;

    static Employee[] employees = new Employee[16];
    static int employeeCount = 0;
    static Review[] reviews = new Review[64];
    static int reviewCount = 0;
    static Leave[] leave = new Leave[32];
    static int leaveCount = 0;
    static Promotion[] promotions = new Promotion[8];
    static int promotionCount = 0;
    static Grade[] grades = new Grade[5];
    static int gradeCount = 0;
    static String[] aiLog = new String[16];   // one line per AI reply, oldest first
    static int aiLogCount = 0;

    // Loads every file. Writes sample data on a fresh install and returns true.
    static boolean load() throws IOException {
        boolean fresh = !Files.exists(DIR.resolve("employees.txt"));
        if (fresh) SampleData.write();
        if (readLines("grades.txt").length == 0) {
            writeFile("grades.txt", new String[] {
                "1,Associate,2500,4500", "2,Executive,4000,6500", "3,Senior Executive,6000,9000",
                "4,Manager,8500,13000", "5,Senior Manager,12000,20000" }, 5);
        }
        employeeCount = reviewCount = leaveCount = promotionCount = gradeCount = aiLogCount = 0;
        for (String line : readLines("grades.txt")) {
            if (gradeCount == grades.length) {
                Grade[] bigger = new Grade[gradeCount * 2];
                copy(grades, bigger, gradeCount);
                grades = bigger;
            }
            grades[gradeCount++] = Grade.fromLine(line);
        }
        for (String line : readLines("employees.txt")) {
            try { add(Employee.fromLine(line)); } catch (RuntimeException e) { skip("employees.txt", line); }
        }
        for (String line : readLines("reviews.txt")) {
            try { add(Review.fromLine(line)); } catch (RuntimeException e) { skip("reviews.txt", line); }
        }
        for (String line : readLines("leave.txt")) {
            try { add(Leave.fromLine(line)); } catch (RuntimeException e) { skip("leave.txt", line); }
        }
        for (String line : readLines("promotions.txt")) {
            try { add(Promotion.fromLine(line)); } catch (RuntimeException e) { skip("promotions.txt", line); }
        }
        for (String line : readLines("ai_log.txt")) addAiLogLine(line);
        return fresh;
    }

    private static void skip(String file, String line) {
        System.err.println("Skipping bad line in " + file + ": " + line);
    }

    // ---- adding (the array doubles in size when it is full) ----

    static void add(Employee e) {
        if (employeeCount == employees.length) {
            Employee[] bigger = new Employee[employeeCount * 2];
            copy(employees, bigger, employeeCount);
            employees = bigger;
        }
        employees[employeeCount++] = e;
    }

    static void add(Review r) {
        if (reviewCount == reviews.length) {
            Review[] bigger = new Review[reviewCount * 2];
            copy(reviews, bigger, reviewCount);
            reviews = bigger;
        }
        reviews[reviewCount++] = r;
    }

    static void add(Leave l) {
        if (leaveCount == leave.length) {
            Leave[] bigger = new Leave[leaveCount * 2];
            copy(leave, bigger, leaveCount);
            leave = bigger;
        }
        leave[leaveCount++] = l;
    }

    static void add(Promotion p) {
        if (promotionCount == promotions.length) {
            Promotion[] bigger = new Promotion[promotionCount * 2];
            copy(promotions, bigger, promotionCount);
            promotions = bigger;
        }
        promotions[promotionCount++] = p;
    }

    // Keeps the newest MAX_AI_LOG lines: when full, shift left to drop the oldest
    static void addAiLogLine(String line) {
        if (aiLogCount == MAX_AI_LOG) {
            for (int i = 1; i < aiLogCount; i++) aiLog[i - 1] = aiLog[i];
            aiLogCount--;
        }
        if (aiLogCount == aiLog.length) {
            String[] bigger = new String[aiLogCount * 2];
            copy(aiLog, bigger, aiLogCount);
            aiLog = bigger;
        }
        aiLog[aiLogCount++] = line;
    }

    // Copies the first count items into another array
    static void copy(Object[] from, Object[] to, int count) {
        for (int i = 0; i < count; i++) to[i] = from[i];
    }

    // Replaces an employee with the same ID (intern converted to full-time)
    static void replace(Employee updated) {
        for (int i = 0; i < employeeCount; i++) {
            if (employees[i].getId().equals(updated.getId())) employees[i] = updated;
        }
    }

    // ---- finding ----

    // The employee with this ID (any letter case), or null.
    static Employee findEmployee(String id) {
        for (int i = 0; i < employeeCount; i++) {
            if (employees[i].getId().equalsIgnoreCase(id)) return employees[i];
        }
        return null;
    }

    // Like findEmployee, but throws EmployeeNotFoundException
    static Employee getEmployee(String id) throws EmployeeNotFoundException {
        Employee e = findEmployee(id);
        if (e == null) throw new EmployeeNotFoundException(id);
        return e;
    }

    // A copy of the filled part of the employee array.
    static Employee[] allEmployees() {
        Employee[] result = new Employee[employeeCount];
        copy(employees, result, employeeCount);
        return result;
    }

    // All reviews (employeeId null) or one employee's, oldest quarter first.
    static Review[] reviewsOf(String employeeId) {
        Review[] result = new Review[reviewCount];
        int n = 0;
        for (int i = 0; i < reviewCount; i++) {
            if (employeeId == null || reviews[i].employeeId().equalsIgnoreCase(employeeId)) result[n++] = reviews[i];
        }
        Review[] trimmed = new Review[n];
        copy(result, trimmed, n);
        result = trimmed;
        for (int i = 1; i < n; i++) { // insertion sort by quarter
            Review current = result[i];
            int j = i - 1;
            while (j >= 0 && result[j].sortKey() > current.sortKey()) {
                result[j + 1] = result[j];
                j--;
            }
            result[j + 1] = current;
        }
        return result;
    }

    static boolean hasReview(String employeeId, int year, int quarter) {
        for (int i = 0; i < reviewCount; i++) {
            Review r = reviews[i];
            if (r.employeeId().equalsIgnoreCase(employeeId) && r.year() == year && r.quarter() == quarter) return true;
        }
        return false;
    }

    // All leave (employeeId null) or one employee's, in file order.
    static Leave[] leaveOf(String employeeId) {
        Leave[] result = new Leave[leaveCount];
        int n = 0;
        for (int i = 0; i < leaveCount; i++) {
            if (employeeId == null || leave[i].employeeId().equalsIgnoreCase(employeeId)) result[n++] = leave[i];
        }
        Leave[] trimmed = new Leave[n];
        copy(result, trimmed, n);
        return trimmed;
    }

    // All promotions (employeeId null) or one employee's, newest first.
    static Promotion[] promotionsOf(String employeeId) {
        Promotion[] result = new Promotion[promotionCount];
        int n = 0;
        for (int i = 0; i < promotionCount; i++) {
            if (employeeId == null || promotions[i].employeeId().equalsIgnoreCase(employeeId)) result[n++] = promotions[i];
        }
        Promotion[] trimmed = new Promotion[n];
        copy(result, trimmed, n);
        result = trimmed;
        for (int i = 1; i < n; i++) { // insertion sort, newest date first
            Promotion current = result[i];
            int j = i - 1;
            while (j >= 0 && result[j].date().isBefore(current.date())) {
                result[j + 1] = result[j];
                j--;
            }
            result[j + 1] = current;
        }
        return result;
    }

    // The grade with this level (1 to 5), or null.
    static Grade grade(int level) {
        for (int i = 0; i < gradeCount; i++) {
            if (grades[i].level() == level) return grades[i];
        }
        return null;
    }

    // Next free ID, e.g. R103 when the highest is R102
    static String nextId(String prefix, String[] ids, int count) {
        int max = 0;
        for (int i = 0; i < count; i++) {
            try {
                max = Math.max(max, Integer.parseInt(ids[i].substring(1)));
            } catch (NumberFormatException ignored) {
                // IDs that are not a letter plus a number are skipped
            }
        }
        return String.format("%s%03d", prefix, max + 1);
    }

    static String nextEmployeeId() {
        String[] ids = new String[employeeCount];
        for (int i = 0; i < employeeCount; i++) ids[i] = employees[i].getId();
        return nextId("E", ids, employeeCount);
    }

    static String nextReviewId() {
        String[] ids = new String[reviewCount];
        for (int i = 0; i < reviewCount; i++) ids[i] = reviews[i].id();
        return nextId("R", ids, reviewCount);
    }

    static String nextLeaveId() {
        String[] ids = new String[leaveCount];
        for (int i = 0; i < leaveCount; i++) ids[i] = leave[i].id();
        return nextId("L", ids, leaveCount);
    }

    static String nextPromotionId() {
        String[] ids = new String[promotionCount];
        for (int i = 0; i < promotionCount; i++) ids[i] = promotions[i].id();
        return nextId("P", ids, promotionCount);
    }

    // ---- saving ----

    static void saveEmployees() throws StorageException {
        String[] lines = new String[employeeCount];
        for (int i = 0; i < employeeCount; i++) lines[i] = employees[i].toLine();
        save("employees.txt", lines, employeeCount);
    }

    static void saveReviews() throws StorageException {
        String[] lines = new String[reviewCount];
        for (int i = 0; i < reviewCount; i++) lines[i] = reviews[i].toLine();
        save("reviews.txt", lines, reviewCount);
    }

    static void saveLeave() throws StorageException {
        String[] lines = new String[leaveCount];
        for (int i = 0; i < leaveCount; i++) lines[i] = leave[i].toLine();
        save("leave.txt", lines, leaveCount);
    }

    static void savePromotions() throws StorageException {
        String[] lines = new String[promotionCount];
        for (int i = 0; i < promotionCount; i++) lines[i] = promotions[i].toLine();
        save("promotions.txt", lines, promotionCount);
    }

    static void saveAiLog() throws StorageException {
        save("ai_log.txt", aiLog, aiLogCount);
    }

    private static void save(String file, String[] lines, int count) throws StorageException {
        try {
            writeFile(file, lines, count);
        } catch (IOException e) {
            throw new StorageException("Could not save " + file + ".");
        }
    }

    // ---- reading and writing files ----

    // Every non-blank line of a file (empty if the file is missing)
    static String[] readLines(String file) throws IOException {
        Path path = DIR.resolve(file);
        if (!Files.exists(path)) return new String[0];
        String[] lines = new String[16];
        int count = 0;
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                if (count == lines.length) {
                    String[] bigger = new String[count * 2];
                    copy(lines, bigger, count);
                    lines = bigger;
                }
                lines[count++] = line;
            }
        }
        String[] result = new String[count];
        copy(lines, result, count);
        return result;
    }

    // Writes a temp file, then swaps it in (a crash never leaves half a file)
    static void writeFile(String file, String[] lines, int count) throws IOException {
        Files.createDirectories(DIR);
        Path temp = Files.createTempFile(DIR, ".hr-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temp)) {
                for (int i = 0; i < count; i++) {
                    writer.write(lines[i]);
                    writer.newLine();
                }
            }
            Files.move(temp, DIR.resolve(file), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // ---- small text helpers used by every record ----

    static String esc(String text) {
        if (text == null) return "";
        return text.replace("%", "%25").replace(",", "%2C").replace("\r", "").replace("\n", "%0A");
    }

    static String unesc(String text) {
        return text.replace("%0A", "\n").replace("%2C", ",").replace("%25", "%");
    }

    // A date from our own files ("" means no date).
    static LocalDate date(String text) {
        return text == null || text.isBlank() ? null : LocalDate.parse(text.trim());
    }

    // A date as text for files and JSON ("" for no date).
    static String text(LocalDate date) {
        return date == null ? "" : date.toString();
    }
}
