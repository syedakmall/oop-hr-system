package backend.server;

import backend.service.AIService;
import backend.service.AuthService;
import backend.service.DashboardService;
import backend.service.EmployeeService;
import backend.service.LeaveService;
import backend.service.ProgressService;
import backend.service.PromotionService;
import backend.service.ReviewService;
import backend.repository.ReviewRepository;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;

/**
 * The REST API, built on the JDK's own com.sun.net.httpserver.HttpServer.
 * Each URL prefix is handled by one handler class.
 */
public class ApiServer {

    private final HttpServer server;

    public ApiServer(int port, AuthService auth, EmployeeService employees, ReviewService reviews,
                     LeaveService leave, PromotionService promotions, AIService ai,
                     DashboardService dashboard, ProgressService progress,
                     ReviewRepository reviewRepository) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/api/login", new LoginHandler(auth));
        server.createContext("/api/employees", new EmployeeHandler(employees, leave, reviewRepository));
        server.createContext("/api/reviews", new ReviewHandler(reviews));
        server.createContext("/api/leave", new LeaveHandler(leave));
        server.createContext("/api/promotions", new PromotionHandler(promotions, employees));
        server.createContext("/api/ai", new AIHandler(ai));
        server.createContext("/api/dashboard", new DashboardHandler(dashboard));
        server.createContext("/api/progress", new ProgressHandler(progress));
        server.createContext("/", new NotFoundHandler()); // any other URL -> JSON 404

        // Handle each request on its own thread, so a slow AI call (up to 15 s)
        // doesn't block the rest of the app. Repository methods are synchronized.
        server.setExecutor(task -> new Thread(task).start());
    }

    public void start() {
        server.start();
    }
}
