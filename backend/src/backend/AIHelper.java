package backend;

import backend.HrException.AIServiceException;
import backend.HrException.InvalidInputException;
import backend.HrException.StorageException;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Every AI request goes through here: ask() sends a prompt to ILMU and returns the reply text.
// No key, no internet or a bad reply throws AIServiceException, so the website shows a clear message.
public class AIHelper {
    public static final String DEFAULT_MODEL = "ilmu-glm-5.3-flash";
    public static final String ENDPOINT = "https://api.ilmu.ai/v1/chat/completions";
    public static final int TIMEOUT_SECONDS = 15;
    public static final int MAX_ATTEMPTS = 3;
    static final String NO_KEY = "AI is not connected. Add ILMU_API_KEY=your-key to backend/config.txt, then try again.";

    // Sends one prompt and returns the AI's reply. Every reply is saved to ai_log.txt.
    static String ask(String prompt) throws AIServiceException {
        String key = apiKey();
        if (key == null) throw new AIServiceException(NO_KEY);
        String messages = Json.array(new String[] { Json.obj("role", "user", "content", prompt) }, 1);
        String body = Json.obj("model", model(), "messages", Json.raw(messages), "temperature", 0.3,
                "reasoning_effort", "low");

        // try up to 3 times when the service is busy
        for (int attempt = 1; ; attempt++) {
            HttpURLConnection con = null;
            try {
                // -Dai.endpoint=... is only for testing
                con = (HttpURLConnection) URI.create(System.getProperty("ai.endpoint", ENDPOINT)).toURL().openConnection();
                con.setRequestMethod("POST");
                con.setConnectTimeout(TIMEOUT_SECONDS * 1000);
                con.setReadTimeout(TIMEOUT_SECONDS * 1000);
                con.setRequestProperty("Authorization", "Bearer " + key);
                con.setRequestProperty("Content-Type", "application/json");
                con.setDoOutput(true);
                try (OutputStream out = con.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }

                int status = con.getResponseCode();
                if (status == 401 || status == 403) {
                    throw new AIServiceException("The AI key was rejected. Check ILMU_API_KEY in backend/config.txt.");
                }
                boolean busy = status == 429 || status >= 500;
                if (busy && attempt < MAX_ATTEMPTS) {
                    System.err.println("AI attempt " + attempt + " failed (HTTP " + status + "), retrying");
                    Thread.sleep(1000);
                    continue;
                }
                if (status != 200) {
                    System.err.println("AI returned HTTP " + status + ": " + read(con.getErrorStream()));
                    throw new AIServiceException("The AI service is busy or returned an error (HTTP " + status + "). Please try again.");
                }

                String reply = contentOf(read(con.getInputStream()));
                log(reply);
                return reply;
            } catch (AIServiceException e) {
                throw e;
            } catch (SocketTimeoutException e) {
                throw new AIServiceException("The AI took longer than " + TIMEOUT_SECONDS + " seconds. Please try again.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AIServiceException("The AI request was stopped. Please try again.");
            } catch (Exception e) {
                System.err.println("AI request failed: " + e);
                throw new AIServiceException("Could not reach the AI service. Check your internet connection and try again.");
            } finally {
                if (con != null) con.disconnect();
            }
        }
    }

    // Asks for a JSON answer and returns it as an object
    static Json.Value askJson(String prompt) throws AIServiceException {
        Json.Value answer = tryParseObject(ask(prompt));
        if (answer == null) throw badAnswer();
        return answer;
    }

    // The text inside { "choices": [ { "message": { "content": "..." } } ] }
    private static String contentOf(String json) throws AIServiceException {
        try {
            String content = Json.parse(json).get("choices").at(0).get("message").getString("content");
            if (content != null && !content.trim().isEmpty()) return content.trim();
        } catch (RuntimeException | InvalidInputException e) {
            // falls through to the error below
        }
        throw badAnswer();
    }

    static AIServiceException badAnswer() {
        return new AIServiceException("The AI gave an answer we could not read. Please try again.");
    }

    // Reads a whole response stream as text
    private static String read(InputStream in) throws java.io.IOException {
        if (in == null) return "";
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // The reply as a JSON object, ignoring text around it. Null if it is not one.
    static Json.Value tryParseObject(String content) {
        if (content == null) return null;
        int start = content.indexOf('{'), end = content.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            Json.Value v = Json.parse(content.substring(start, end + 1));
            return v.isObject() ? v : null;
        } catch (InvalidInputException e) {
            return null;
        }
    }

    // ---- settings from config.txt ----

    // ILMU_API_KEY from the environment or config.txt, or null
    static String apiKey() {
        return setting("ILMU_API_KEY");
    }

    // ILMU_MODEL from the environment or config.txt, or the default
    static String model() {
        String model = setting("ILMU_MODEL");
        return model == null ? DEFAULT_MODEL : model;
    }

    // Reads NAME from the environment, then from config.txt
    private static String setting(String name) {
        String value = System.getenv(name);
        if (value != null && !value.trim().isEmpty()) return value.trim();
        File config = new File("config.txt");
        if (!config.exists()) return null;
        try (BufferedReader reader = new BufferedReader(new FileReader(config))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.startsWith(name + "=")) {
                    String found = line.substring(name.length() + 1).trim();
                    return found.isEmpty() ? null : found;
                }
            }
        } catch (Exception e) {
            System.err.println("Could not read config.txt: " + e.getMessage());
        }
        return null;
    }

    // ---- the AI log (data/ai_log.txt): time, model, reply ----

    private static void log(String reply) {
        String time = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(); // UTC
        synchronized (Data.class) {
            Data.addAiLogLine(time + "," + Data.esc(model()) + "," + Data.esc(reply));
            try {
                Data.saveAiLog();
            } catch (StorageException e) {
                System.err.println("Could not write the AI log: " + e.getMessage());
            }
        }
    }
}
