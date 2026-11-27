package backend.repository;

import backend.model.Grade;
import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Holds the 5 grades and their salary bands (data/grades.txt).
 * If the file is missing or empty, the default bands are written.
 */
public class GradeRepository {

    public static final String FILE = "grades.txt";

    private Grade[] grades = new Grade[5];
    private int gradeCount = 0;

    public void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        if (lines.length == 0) {
            writeDefaults();
            lines = CsvUtil.readLines(FILE);
        }
        gradeCount = 0;
        for (String line : lines) {
            if (gradeCount == grades.length) {
                Grade[] bigger = new Grade[grades.length * 2];
                for (int i = 0; i < gradeCount; i++) {
                    bigger[i] = grades[i];
                }
                grades = bigger;
            }
            grades[gradeCount++] = Grade.fromFileLine(line);
        }
    }

    /** Default Malaysian-style monthly salary bands in RM. */
    private void writeDefaults() {
        String[] lines = {
            "1,Associate,2500,4500",
            "2,Executive,4000,6500",
            "3,Senior Executive,6000,9000",
            "4,Manager,8500,13000",
            "5,Senior Manager,12000,20000"
        };
        CsvUtil.writeLines(FILE, lines, lines.length);
    }

    /** Returns the grade with this level (1–5), or null. */
    public Grade findByLevel(int level) {
        for (int i = 0; i < gradeCount; i++) {
            if (grades[i].getLevel() == level) {
                return grades[i];
            }
        }
        return null;
    }

    public Grade[] getAll() {
        Grade[] copy = new Grade[gradeCount];
        for (int i = 0; i < gradeCount; i++) {
            copy[i] = grades[i];
        }
        return copy;
    }
}
