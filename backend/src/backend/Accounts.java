package backend;

import backend.HrException.InvalidInputException;
import backend.HrException.InvalidLoginException;
import backend.HrException.StorageException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

// Sign-in for HR and employees, activation codes and 30-minute sessions
// Passwords are saved only as salted PBKDF2 hashes
public class Accounts {
    public static final String ADMIN = "ADMIN", EMPLOYEE = "EMPLOYEE";
    private static final long SESSION_MINUTES = 30;
    private static final long CODE_HOURS = 24;
    private static final int MAX_FAILURES = 5;
    private static final String CODE_LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"; // no 0/O or 1/I mix-ups
    private static final String HASH_PREFIX = "v1$pbkdf2-sha256$600000$";
    private static final String OLD_PREFIX = "old-sha256$"; // logins carried over from accounts.txt
    private static final SecureRandom RANDOM = new SecureRandom();

    // Who is signed in: the admin username or an employee ID, and their role.
    public record Who(String user, String role) {}

    // One employee account (expiresAt 0 = active, otherwise waiting for activation)
    private static class Account {
        String id;
        String hash;
        long expiresAt;
        int failures;

        Account(String id, String hash, long expiresAt, int failures) {
            this.id = id;
            this.hash = hash;
            this.expiresAt = expiresAt;
            this.failures = failures;
        }

        boolean active() { return expiresAt == 0; }
    }

    private static class Session {
        final String token;
        final Who who;
        long lastUsed;

        Session(String token, Who who) {
            this.token = token;
            this.who = who;
            this.lastUsed = System.currentTimeMillis();
        }
    }

    private static String adminName;
    private static String adminHash;     // null when admin.txt still has the older plain format
    private static String adminPlain;    // only for that older format
    private static Account[] accounts = new Account[8];
    private static int accountCount = 0;
    private static Session[] sessions = new Session[8];
    private static int sessionCount = 0;

    // ---- loading ----

    // Reads the account files. Creates admin / admin123 if admin.txt is missing.
    static void load(boolean freshInstall) throws IOException {
        String[] admin = Data.readLines("admin.txt");
        if (admin.length == 0) {
            adminName = "admin";
            adminHash = hash("admin123");
            Data.writeFile("admin.txt", new String[] { adminLine() }, 1);
        } else {
            String[] f = admin[0].split(",", -1);
            if (f.length == 3 && f[0].equals("account-v1")) {
                adminName = Data.unesc(f[1]);
                adminHash = f[2];
            } else if (f.length == 2) { // the older format, still accepted for sign-in
                adminName = Data.unesc(f[0]).trim();
                adminPlain = Data.unesc(f[1]).trim();
            } else {
                throw new IOException("Invalid administrator record.");
            }
        }

        accountCount = 0;
        for (String line : Data.readLines("employee-accounts.txt")) {
            String[] f = line.split(",", -1);
            if (f.length == 2) addAccount(new Account(Data.unesc(f[0]), f[1], 0, 0));
            else if (f.length == 5 && f[0].equals("pending-v1")) {
                addAccount(new Account(Data.unesc(f[1]), f[2], Long.parseLong(f[3]), Integer.parseInt(f[4])));
            } else {
                throw new IOException("Invalid employee credential record.");
            }
        }
        loadOldAccounts();

        // demo employee sign-in e013 / user013 (fresh install only)
        if (freshInstall && findAccount("E013") == null && Data.findEmployee("E013") != null) {
            addAccount(new Account("E013", hash("user013"), 0, 0));
            Data.writeFile("employee-accounts.txt", accountLines(), accountCount);
        }
    }

    // Older data folders kept logins in accounts.txt as "id,username,salt,sha256(salt+password)".
    // Copy them into employee-accounts.txt once; each is upgraded to PBKDF2 at its next sign-in.
    private static void loadOldAccounts() throws IOException {
        if (accountCount > 0) return;
        String[] old = Data.readLines("accounts.txt");
        for (String line : old) {
            String[] f = line.split(",", -1);
            if (f.length != 4 || !f[2].matches("[0-9a-f]{32}") || !f[3].matches("[0-9a-f]{64}")) {
                throw new IOException("Invalid record in the old accounts.txt.");
            }
            addAccount(new Account(f[0].trim(), OLD_PREFIX + f[2] + "$" + f[3], 0, 0));
        }
        if (old.length > 0) Data.writeFile("employee-accounts.txt", accountLines(), accountCount);
    }

    // ---- signing in and sessions ----

    // Admin signs in with their username, employees with their ID
    static Who login(String username, String password) throws HrException {
        String name = username == null ? "" : username.trim();
        boolean adminLogin = name.isEmpty() || password == null || password.isEmpty() || name.equalsIgnoreCase(adminName);
        if (adminLogin) {
            if (name.isEmpty() || password == null || password.isEmpty()) {
                throw new InvalidInputException("Please enter both username and password.");
            }
            if (name.equals(adminName) && adminPasswordMatches(password)) return new Who(adminName, ADMIN);
        } else {
            Employee e = Data.findEmployee(name);
            Account account = e == null ? null : findAccount(e.getId());
            if (e != null && e.isActive() && account != null && account.active() && matches(password, account.hash)) {
                if (account.hash.startsWith(OLD_PREFIX)) { // upgrade an old-format hash to PBKDF2
                    account.hash = hash(password);
                    saveAccounts();
                }
                return new Who(e.getId(), EMPLOYEE);
            }
        }
        // same message for wrong name or password, so we don't reveal which one
        throw new InvalidLoginException("Incorrect username or password.");
    }

    // Starts a new session and returns its random token
    static String startSession(Who who, String oldToken) {
        endSession(oldToken);
        for (int i = sessionCount - 1; i >= 0; i--) {
            if (expired(sessions[i])) removeSession(i);
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = toHex(bytes);
        if (sessionCount == sessions.length) {
            Session[] bigger = new Session[sessionCount * 2];
            for (int i = 0; i < sessionCount; i++) bigger[i] = sessions[i];
            sessions = bigger;
        }
        sessions[sessionCount++] = new Session(token, who);
        return token;
    }

    // Who owns this token. Throws if unknown, expired or deactivated.
    static Who requireSession(String token) throws InvalidLoginException {
        for (int i = 0; i < sessionCount; i++) {
            Session s = sessions[i];
            if (!s.token.equals(token)) continue;
            Employee e = s.who.role().equals(EMPLOYEE) ? Data.findEmployee(s.who.user()) : null;
            if (expired(s) || (s.who.role().equals(EMPLOYEE) && (e == null || !e.isActive()))) {
                removeSession(i);
                break;
            }
            s.lastUsed = System.currentTimeMillis();
            return s.who;
        }
        throw new InvalidLoginException("Please sign in again.");
    }

    static void endSession(String token) {
        for (int i = 0; i < sessionCount; i++) {
            if (sessions[i].token.equals(token)) {
                removeSession(i);
                return;
            }
        }
    }

    // Signs out one employee, or everyone in a role when user is null
    static void endSessions(String role, String user) {
        for (int i = sessionCount - 1; i >= 0; i--) {
            Who who = sessions[i].who;
            if (who.role().equals(role) && (user == null || who.user().equalsIgnoreCase(user))) removeSession(i);
        }
    }

    private static boolean expired(Session s) {
        return System.currentTimeMillis() - s.lastUsed >= SESSION_MINUTES * 60_000;
    }

    // Order does not matter, so the last session simply moves into the gap.
    private static void removeSession(int i) {
        sessions[i] = sessions[--sessionCount];
        sessions[sessionCount] = null;
    }

    // ---- employee accounts: status, activation codes, activation ----

    // INACTIVE, NOT_ACTIVATED, ACTIVE, LOCKED, EXPIRED or ISSUED.
    static String status(String employeeId) throws HrException {
        Employee e = Data.getEmployee(employeeId);
        if (!e.isActive()) return "INACTIVE";
        Account a = findAccount(e.getId());
        if (a == null) return "NOT_ACTIVATED";
        if (a.active()) return "ACTIVE";
        if (a.failures >= MAX_FAILURES) return "LOCKED";
        return System.currentTimeMillis() >= a.expiresAt ? "EXPIRED" : "ISSUED";
    }

    // New one-time code, valid 24 hours (also resets a forgotten password)
    static String issueCode(String employeeId) throws HrException {
        Employee e = Data.getEmployee(employeeId);
        if (!canHaveAccount(e)) throw new InvalidInputException("This employee cannot be issued an activation code.");
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 12; i++) code.append(CODE_LETTERS.charAt(RANDOM.nextInt(CODE_LETTERS.length())));
        long expires = System.currentTimeMillis() + CODE_HOURS * 3_600_000;
        putAccount(new Account(e.getId(), hash(proof(e, code.toString())), expires, 0));
        saveAccounts();
        endSessions(EMPLOYEE, e.getId());
        return Json.obj("code", code.substring(0, 4) + "-" + code.substring(4, 8) + "-" + code.substring(8),
                "expiresAt", Instant.ofEpochMilli(expires).toString());
    }

    // Step 1 checks ID, email and code. Step 2 also sets the password.
    static void activate(String employeeId, String email, String code, String password, String confirmation,
                         boolean finish) throws HrException {
        String submitted = normaliseCode(code);
        Employee e = Data.findEmployee(employeeId == null ? "" : employeeId.trim());
        Account a = e == null ? null : findAccount(e.getId());
        boolean waiting = canHaveAccount(e) && a != null && !a.active() && a.failures < MAX_FAILURES
                && System.currentTimeMillis() < a.expiresAt;
        if (!waiting) throw unableToVerify();
        if (!matches(proof(e, submitted), a.hash) || email == null || !e.getEmail().trim().equalsIgnoreCase(email.trim())) {
            a.failures++;
            saveAccounts();
            throw unableToVerify();
        }
        if (!finish) return;
        checkNewPassword(password, confirmation);
        putAccount(new Account(e.getId(), hash(password), 0, 0));
        saveAccounts();
    }

    // ---- changing your own password ----

    // Changes your own password, then ends all your sessions
    static void changePassword(Who who, String current, String password, String confirmation) throws HrException {
        if (who.role().equals(ADMIN)) {
            if (current == null || !adminPasswordMatches(current)) {
                throw new InvalidInputException("Current password could not be verified.");
            }
            checkNewPassword(password, confirmation);
            if (password.equals(current)) throw new InvalidInputException("Choose a different password.");
            adminHash = hash(password);
            adminPlain = null;
            saveAdmin();
            endSessions(ADMIN, null);
        } else {
            Account a = findAccount(who.user());
            if (a == null || !a.active() || current == null || !matches(current, a.hash)) {
                throw new InvalidInputException("Current password could not be verified.");
            }
            checkNewPassword(password, confirmation);
            if (password.equals(current)) throw new InvalidInputException("Choose a different password.");
            a.hash = hash(password);
            saveAccounts();
            endSessions(EMPLOYEE, who.user());
        }
    }

    // ---- helpers ----

    // Active, has an email, and is not the admin's own username.
    private static boolean canHaveAccount(Employee e) {
        return e != null && e.isActive() && !e.getId().equalsIgnoreCase(adminName)
                && e.getEmail() != null && !e.getEmail().isBlank();
    }

    private static void checkNewPassword(String password, String confirmation) throws InvalidInputException {
        if (password == null || password.isEmpty() || !password.equals(confirmation)) {
            throw new InvalidInputException("Enter and confirm a non-empty password.");
        }
    }

    // The code is hashed together with the ID and email
    private static String proof(Employee e, String code) {
        return e.getId() + "\n" + e.getEmail().trim().toLowerCase() + "\n" + code;
    }

    // "abcd-efgh-jkmn" -> "ABCDEFGHJKMN" (anything else -> "")
    private static String normaliseCode(String code) {
        if (code == null || code.length() > 14) return "";
        String text = code.toUpperCase();
        if (text.length() == 14 && text.charAt(4) == '-' && text.charAt(9) == '-') text = text.replace("-", "");
        return text.length() == 12 ? text : "";
    }

    private static InvalidInputException unableToVerify() {
        return new InvalidInputException("Unable to verify these activation details.");
    }

    private static boolean adminPasswordMatches(String password) {
        if (adminHash != null) return matches(password, adminHash);
        return MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8), adminPlain.getBytes(StandardCharsets.UTF_8));
    }

    private static Account findAccount(String id) {
        for (int i = 0; i < accountCount; i++) {
            if (accounts[i].id.equalsIgnoreCase(id)) return accounts[i];
        }
        return null;
    }

    // Replaces the employee's account row, or adds one.
    private static void putAccount(Account account) {
        for (int i = 0; i < accountCount; i++) {
            if (accounts[i].id.equalsIgnoreCase(account.id)) {
                accounts[i] = account;
                return;
            }
        }
        addAccount(account);
    }

    private static void addAccount(Account account) {
        if (accountCount == accounts.length) {
            Account[] bigger = new Account[accountCount * 2];
            for (int i = 0; i < accountCount; i++) bigger[i] = accounts[i];
            accounts = bigger;
        }
        accounts[accountCount++] = account;
    }

    private static String[] accountLines() {
        String[] lines = new String[accountCount];
        for (int i = 0; i < accountCount; i++) {
            Account a = accounts[i];
            lines[i] = a.active() ? Data.esc(a.id) + "," + a.hash
                    : "pending-v1," + Data.esc(a.id) + "," + a.hash + "," + a.expiresAt + "," + a.failures;
        }
        return lines;
    }

    private static String adminLine() {
        return "account-v1," + Data.esc(adminName) + "," + adminHash;
    }

    private static void saveAccounts() throws StorageException {
        save("employee-accounts.txt", accountLines());
    }

    private static void saveAdmin() throws StorageException {
        save("admin.txt", new String[] { adminLine() });
    }

    private static void save(String file, String[] lines) throws StorageException {
        try {
            Data.writeFile(file, lines, lines.length);
        } catch (IOException e) {
            throw new StorageException("Could not access account storage. Please try again.");
        }
    }

    // ---- password hashing (PBKDF2 with SHA-256, 600,000 rounds, random salt) ----

    // "v1$pbkdf2-sha256$600000$<salt>$<digest>"
    static String hash(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return HASH_PREFIX + toHex(salt) + "$" + toHex(derive(password, salt));
    }

    static boolean matches(String password, String stored) {
        if (password != null && stored != null && stored.startsWith(OLD_PREFIX)) return oldMatches(password, stored);
        if (password == null || stored == null || !stored.startsWith(HASH_PREFIX)) return false;
        String[] parts = stored.substring(HASH_PREFIX.length()).split("\\$", -1);
        if (parts.length != 2 || !parts[0].matches("[0-9a-f]{32}") || !parts[1].matches("[0-9a-f]{64}")) return false;
        byte[] salt = fromHex(parts[0]);
        return MessageDigest.isEqual(fromHex(parts[1]), derive(password, salt));
    }

    // The old format: SHA-256 of the salt text followed by the password
    private static boolean oldMatches(String password, String stored) {
        String[] parts = stored.substring(OLD_PREFIX.length()).split("\\$", -1);
        if (parts.length != 2) return false;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((parts[0] + password).getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(fromHex(parts[1]), digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is unavailable.", e);
        }
    }

    // Bytes as hex text, e.g. {10, 255} -> "0aff"
    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    // Hex text back to bytes
    private static byte[] fromHex(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return bytes;
    }

    private static byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 600_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is unavailable.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
