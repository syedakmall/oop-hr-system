package backend.server;

import backend.exception.HrException;
import backend.model.Employee;
import backend.model.Grade;
import backend.model.Review;
import backend.repository.ReviewRepository;
import backend.service.EmployeeService;
import backend.service.LeaveService;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * GET  /api/employees                    list all employees
 * POST /api/employees                    add an employee
 * GET  /api/employees/grades             grade bands (for forms)
 * GET  /api/employees/{id}               one employee
 * PUT  /api/employees/{id}               edit an employee
 * POST /api/employees/{id}/deactivate    deactivate
 * POST /api/employees/{id}/activate      re-activate
 */
public class EmployeeHandler extends BaseHandler {

    private final EmployeeService employeeService;
    private final LeaveService leaveService;
    private final ReviewRepository reviewRepository;

    public EmployeeHandler(EmployeeService employeeService, LeaveService leaveService,
                           ReviewRepository reviewRepository) {
        this.employeeService = employeeService;
        this.leaveService = leaveService;
        this.reviewRepository = reviewRepository;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        String method = req.getMethod();
        int parts = req.segmentCount();

        if (parts == 1 && method.equals("GET")) {
            Employee[] all = employeeService.getAll();
            String[] items = new String[all.length];
            for (int i = 0; i < all.length; i++) {
                items[i] = withExtras(all[i]);
            }
            return ApiResponse.ok(jsonArray(items, items.length));
        }

        if (parts == 1 && method.equals("POST")) {
            Employee created = employeeService.create(req.str("id"), req.str("type"), req.str("name"),
                    req.str("email"), req.str("department"), req.str("position"),
                    (int) zeroIfMissing(req.num("grade")), req.num("salary"), req.str("joinDate"), req.str("extra"));
            return ApiResponse.created(withExtras(created));
        }

        if (parts == 2 && method.equals("GET") && req.segment(1).equals("grades")) {
            Grade[] grades = employeeService.getGrades();
            String[] items = new String[grades.length];
            for (int i = 0; i < grades.length; i++) {
                items[i] = grades[i].toJson();
            }
            return ApiResponse.ok(jsonArray(items, items.length));
        }

        if (parts == 2 && method.equals("GET")) {
            return ApiResponse.ok(withExtras(employeeService.getById(req.segment(1))));
        }

        if (parts == 2 && method.equals("PUT")) {
            Employee updated = employeeService.update(req.segment(1), req.str("name"), req.str("email"),
                    req.str("department"), req.str("position"), req.num("salary"), req.str("extra"));
            return ApiResponse.ok(withExtras(updated));
        }

        if (parts == 3 && method.equals("POST") && req.segment(2).equals("deactivate")) {
            return ApiResponse.ok(withExtras(employeeService.setActive(req.segment(1), false)));
        }

        if (parts == 3 && method.equals("POST") && req.segment(2).equals("activate")) {
            return ApiResponse.ok(withExtras(employeeService.setActive(req.segment(1), true)));
        }

        return notFound(req);
    }

    /** Employee JSON plus this year's leave balance and the latest review score. */
    private String withExtras(Employee e) {
        Review[] reviews = reviewRepository.findByEmployee(e.getId());
        String latest = reviews.length == 0 ? "null" : JsonUtil.number(reviews[reviews.length - 1].getOverall());
        return JsonUtil.addFields(e.toJson(),
                JsonUtil.pairRaw("leaveBalance", leaveService.getBalance(e, LocalDate.now().getYear()).toJson()) + ","
                + JsonUtil.pairRaw("latestScore", latest) + ","
                + JsonUtil.pair("reviewCount", reviews.length));
    }

    private double zeroIfMissing(double d) {
        return Double.isNaN(d) ? 0 : d;
    }
}
