package backend;

import backend.repository.AdminRepository;
import backend.repository.EmployeeRepository;
import backend.repository.GradeRepository;
import backend.repository.LeaveRepository;
import backend.repository.PromotionRepository;
import backend.repository.ReviewRepository;
import backend.repository.SeedData;
import backend.server.ApiServer;
import backend.service.AIService;
import backend.service.AuthService;
import backend.service.DashboardService;
import backend.service.EmployeeService;
import backend.service.LeaveService;
import backend.service.ProgressService;
import backend.service.PromotionService;
import backend.service.ReviewService;
import java.io.File;
import java.io.IOException;
import java.net.BindException;

/**
 * Entry point of the HR Manager backend.
 *   1. writes sample data on the very first run
 *   2. loads every data/*.txt file into the array-based repositories
 *   3. wires the services together
 *   4. starts the REST API on http://localhost:8080/api
 */
public class Main {

    public static final int PORT = 8080;

    public static void main(String[] args) {
        System.out.println("=== HR Manager backend ===");
        System.out.println("Data folder: " + new File("data").getAbsolutePath());

        try {
            // 1) sample data (only if data/employees.txt does not exist yet)
            SeedData.createIfMissing();

            // 2) load data from files (missing files are created empty)
            AdminRepository adminRepo = new AdminRepository();
            GradeRepository gradeRepo = new GradeRepository();
            EmployeeRepository employeeRepo = new EmployeeRepository();
            ReviewRepository reviewRepo = new ReviewRepository();
            LeaveRepository leaveRepo = new LeaveRepository();
            PromotionRepository promotionRepo = new PromotionRepository();
            adminRepo.load();
            gradeRepo.load();
            employeeRepo.load();
            reviewRepo.load();
            leaveRepo.load();
            promotionRepo.load();

            System.out.println("Loaded " + employeeRepo.getCount() + " employees, "
                    + reviewRepo.getAll().length + " reviews, "
                    + leaveRepo.getAll().length + " leave records, "
                    + promotionRepo.getAllNewestFirst().length + " promotions, "
                    + gradeRepo.getAll().length + " grades.");

            // 3) services
            AuthService authService = new AuthService(adminRepo);
            EmployeeService employeeService = new EmployeeService(employeeRepo, gradeRepo);
            ReviewService reviewService = new ReviewService(reviewRepo, employeeRepo);
            LeaveService leaveService = new LeaveService(leaveRepo, employeeRepo);
            PromotionService promotionService = new PromotionService(employeeRepo, reviewRepo, promotionRepo,
                    gradeRepo, leaveService);
            AIService aiService = new AIService(promotionService);
            DashboardService dashboardService = new DashboardService(employeeRepo, reviewRepo, promotionRepo,
                    promotionService, leaveService);
            ProgressService progressService = new ProgressService(employeeRepo, reviewRepo, leaveRepo, promotionRepo);

            // 4) web server
            ApiServer server = new ApiServer(PORT, authService, employeeService, reviewService, leaveService,
                    promotionService, aiService, dashboardService, progressService, reviewRepo);
            server.start();

            System.out.println("AI model: " + AIService.getModel());
            System.out.println("Server running at http://localhost:" + PORT + "/api   (Ctrl+C to stop)");
        } catch (BindException e) {
            System.err.println("Port " + PORT + " is already in use. Is the backend already running?");
        } catch (IOException e) {
            System.err.println("Could not start the backend: " + e.getMessage());
        }
    }
}
