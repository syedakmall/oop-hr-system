package backend.util;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * File helpers for our comma-separated .txt data files.
 *
 * Text fields may contain commas or line breaks (e.g. review comments), which
 * would break "one record per line, comma separated". So before saving we
 * encode them URL-style:  %  -> %25,  ,  -> %2C,  newline -> %0A
 * and decode them again when loading. This keeps String.split(",") safe.
 */
public class CsvUtil {

    /** Folder that holds all data files (relative to where the backend is started). */
    public static final String DATA_DIR = "data";

    public static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("%", "%25")
                   .replace(",", "%2C")
                   .replace("\r", "")
                   .replace("\n", "%0A");
    }

    public static String unescape(String text) {
        return text.replace("%0A", "\n")
                   .replace("%2C", ",")
                   .replace("%25", "%");
    }

    /** Splits one line into fields. The -1 keeps empty trailing fields. */
    public static String[] split(String line) {
        return line.split(",", -1);
    }

    /** Full path of a data file, e.g. data/employees.txt */
    public static String path(String fileName) {
        return DATA_DIR + File.separator + fileName;
    }

    /** Creates the data folder and an empty file if they don't exist yet. */
    public static void ensureFileExists(String fileName) throws IOException {
        File dir = new File(DATA_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File file = new File(path(fileName));
        if (!file.exists()) {
            file.createNewFile();
            System.out.println("  created missing file " + file.getPath());
        }
    }

    public static boolean fileExists(String fileName) {
        return new File(path(fileName)).exists();
    }

    /**
     * Reads every non-blank line of a data file into a String array.
     * The array grows by doubling (no ArrayList). Returns exactly-sized array.
     */
    public static String[] readLines(String fileName) throws IOException {
        ensureFileExists(fileName);
        String[] lines = new String[16];
        int count = 0;
        try (BufferedReader reader = new BufferedReader(new FileReader(path(fileName)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue; // skip blank lines and comments
                }
                if (count == lines.length) {
                    String[] bigger = new String[lines.length * 2];
                    for (int i = 0; i < count; i++) {
                        bigger[i] = lines[i];
                    }
                    lines = bigger;
                }
                lines[count++] = line;
            }
        }
        String[] result = new String[count];
        for (int i = 0; i < count; i++) {
            result[i] = lines[i];
        }
        return result;
    }

    /** Overwrites a data file with the first `count` lines of the array. */
    public static void writeLines(String fileName, String[] lines, int count) {
        try {
            ensureFileExists(fileName);
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(path(fileName)))) {
                for (int i = 0; i < count; i++) {
                    writer.write(lines[i]);
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            // Saving must never crash the server; report it in the console instead.
            System.err.println("Could not save " + fileName + ": " + e.getMessage());
        }
    }
}
