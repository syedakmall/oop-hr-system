package backend.repository;

import backend.model.LeaveRecord;
import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Array-based store for leave records (data/leave.txt).
 */
public class LeaveRepository {

    public static final String FILE = "leave.txt";

    private LeaveRecord[] records = new LeaveRecord[20];
    private int leaveCount = 0;

    public synchronized void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        leaveCount = 0;
        for (String line : lines) {
            try {
                addToArray(LeaveRecord.fromFileLine(line));
            } catch (RuntimeException e) {
                System.err.println("Skipping bad line in " + FILE + ": " + line);
            }
        }
    }

    public synchronized void save() {
        String[] lines = new String[leaveCount];
        for (int i = 0; i < leaveCount; i++) {
            lines[i] = records[i].toFileLine();
        }
        CsvUtil.writeLines(FILE, lines, leaveCount);
    }

    public synchronized void add(LeaveRecord record) {
        addToArray(record);
        save();
    }

    public synchronized LeaveRecord[] getAll() {
        LeaveRecord[] copy = new LeaveRecord[leaveCount];
        for (int i = 0; i < leaveCount; i++) {
            copy[i] = records[i];
        }
        return copy;
    }

    /** All leave records of one employee (in the order they were added). */
    public synchronized LeaveRecord[] findByEmployee(String employeeId) {
        int matches = 0;
        for (int i = 0; i < leaveCount; i++) {
            if (records[i].getEmployeeId().equalsIgnoreCase(employeeId)) {
                matches++;
            }
        }
        LeaveRecord[] result = new LeaveRecord[matches];
        int n = 0;
        for (int i = 0; i < leaveCount; i++) {
            if (records[i].getEmployeeId().equalsIgnoreCase(employeeId)) {
                result[n++] = records[i];
            }
        }
        return result;
    }

    public synchronized String nextId() {
        int max = 0;
        for (int i = 0; i < leaveCount; i++) {
            try {
                max = Math.max(max, Integer.parseInt(records[i].getId().substring(1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return String.format("L%03d", max + 1);
    }

    private void addToArray(LeaveRecord record) {
        if (leaveCount == records.length) {
            LeaveRecord[] bigger = new LeaveRecord[records.length * 2];
            for (int i = 0; i < leaveCount; i++) {
                bigger[i] = records[i];
            }
            records = bigger;
        }
        records[leaveCount++] = record;
    }
}
