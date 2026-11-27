package backend.repository;

import backend.model.PromotionRecord;
import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Array-based store for the promotion history (data/promotions.txt).
 */
public class PromotionRepository {

    public static final String FILE = "promotions.txt";

    private PromotionRecord[] records = new PromotionRecord[10];
    private int promotionCount = 0;

    public synchronized void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        promotionCount = 0;
        for (String line : lines) {
            try {
                addToArray(PromotionRecord.fromFileLine(line));
            } catch (RuntimeException e) {
                System.err.println("Skipping bad line in " + FILE + ": " + line);
            }
        }
    }

    public synchronized void save() {
        String[] lines = new String[promotionCount];
        for (int i = 0; i < promotionCount; i++) {
            lines[i] = records[i].toFileLine();
        }
        CsvUtil.writeLines(FILE, lines, promotionCount);
    }

    public synchronized void add(PromotionRecord record) {
        addToArray(record);
        save();
    }

    /** All promotions, newest first. */
    public synchronized PromotionRecord[] getAllNewestFirst() {
        PromotionRecord[] copy = new PromotionRecord[promotionCount];
        for (int i = 0; i < promotionCount; i++) {
            copy[i] = records[i];
        }
        // insertion sort by date, descending
        for (int i = 1; i < copy.length; i++) {
            PromotionRecord current = copy[i];
            int j = i - 1;
            while (j >= 0 && copy[j].getDate().isBefore(current.getDate())) {
                copy[j + 1] = copy[j];
                j--;
            }
            copy[j + 1] = current;
        }
        return copy;
    }

    /** Promotions of one employee, newest first. */
    public synchronized PromotionRecord[] findByEmployee(String employeeId) {
        PromotionRecord[] all = getAllNewestFirst();
        int matches = 0;
        for (PromotionRecord r : all) {
            if (r.getEmployeeId().equalsIgnoreCase(employeeId)) {
                matches++;
            }
        }
        PromotionRecord[] result = new PromotionRecord[matches];
        int n = 0;
        for (PromotionRecord r : all) {
            if (r.getEmployeeId().equalsIgnoreCase(employeeId)) {
                result[n++] = r;
            }
        }
        return result;
    }

    public synchronized String nextId() {
        int max = 0;
        for (int i = 0; i < promotionCount; i++) {
            try {
                max = Math.max(max, Integer.parseInt(records[i].getId().substring(1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return String.format("P%03d", max + 1);
    }

    private void addToArray(PromotionRecord record) {
        if (promotionCount == records.length) {
            PromotionRecord[] bigger = new PromotionRecord[records.length * 2];
            for (int i = 0; i < promotionCount; i++) {
                bigger[i] = records[i];
            }
            records = bigger;
        }
        records[promotionCount++] = record;
    }
}
