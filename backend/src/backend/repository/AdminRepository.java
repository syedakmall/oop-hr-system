package backend.repository;

import backend.util.CsvUtil;
import java.io.IOException;

/**
 * Reads the HR Manager's login from data/admin.txt (one line: username,password).
 * If the file is missing or empty, the default login admin / admin123 is created.
 *
 * Note: the password is stored as plain text to keep the project simple.
 * A real system would store a salted hash instead.
 */
public class AdminRepository {

    public static final String FILE = "admin.txt";

    private String username;
    private String password;

    public void load() throws IOException {
        String[] lines = CsvUtil.readLines(FILE);
        if (lines.length == 0) {
            String[] defaults = { "admin,admin123" };
            CsvUtil.writeLines(FILE, defaults, 1);
            lines = defaults;
        }
        String[] f = CsvUtil.split(lines[0]);
        username = CsvUtil.unescape(f[0]).trim();
        password = f.length > 1 ? CsvUtil.unescape(f[1]).trim() : "";
    }

    public String getUsername() { return username; }
    public String getPassword() { return password; }
}
