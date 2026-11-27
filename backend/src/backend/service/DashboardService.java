package backend.service;

import backend.model.ContractEmployee;
import backend.model.Employee;
import backend.model.FullTimeEmployee;
import backend.model.PromotionAssessment;
import backend.model.PromotionRecord;
import backend.model.Review;
import backend.repository.EmployeeRepository;
import backend.repository.PromotionRepository;
import backend.repository.ReviewRepository;
import backend.util.DateUtil;
import backend.util.JsonUtil;
import java.time.LocalDate;

/**
 * Builds the summary numbers shown on the dashboard.
 * Headcounts and averages only include ACTIVE employees.
 */
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final ReviewRepository reviewRepository;
    private final PromotionRepository promotionRepository;
    private final PromotionService promotionService;
    private final LeaveService leaveService;

    public DashboardService(EmployeeRepository employeeRepository, ReviewRepository reviewRepository,
                            PromotionRepository promotionRepository, PromotionService promotionService,
                            LeaveService leaveService) {
        this.employeeRepository = employeeRepository;
        this.reviewRepository = reviewRepository;
        this.promotionRepository = promotionRepository;
        this.promotionService = promotionService;
        this.leaveService = leaveService;
    }

    public String buildDashboardJson() {
        LocalDate today = LocalDate.now();
        Employee[] all = employeeRepository.getAll();
        String[] departments = EmployeeService.DEPARTMENTS;

        // Last completed quarter, e.g. on 2026-11-27 that is 2026-Q3
        int quarter = DateUtil.quarterOf(today) - 1;
        int year = today.getYear();
        if (quarter == 0) {
            quarter = 4;
            year--;
        }

        int active = 0, inactive = 0, onLeave = 0, reviewsDue = 0;
        int fullTime = 0, contract = 0, interns = 0;
        int[] deptCount = new int[departments.length];
        double[] deptScoreSum = new double[departments.length];
        int[] deptScored = new int[departments.length];
        double scoreSum = 0;
        int scored = 0;

        String[] eligible = new String[all.length];
        int eligibleCount = 0;

        for (Employee e : all) {
            if (!e.isActive()) {
                inactive++;
                continue;
            }
            active++;
            // polymorphism in action: we only ask the object for its type
            if (e instanceof FullTimeEmployee) fullTime++;
            else if (e instanceof ContractEmployee) contract++;
            else interns++;

            int d = indexOf(departments, e.getDepartment());
            if (d >= 0) deptCount[d]++;

            // latest review score counts towards the department average
            Review[] reviews = reviewRepository.findByEmployee(e.getId());
            if (reviews.length > 0) {
                double latest = reviews[reviews.length - 1].getOverall();
                scoreSum += latest;
                scored++;
                if (d >= 0) {
                    deptScoreSum[d] += latest;
                    deptScored[d]++;
                }
            }
            if (!reviewRepository.exists(e.getId(), year, quarter)) reviewsDue++;
            if (leaveService.isOnLeave(e.getId(), today)) onLeave++;

            PromotionAssessment a = promotionService.assess(e);
            if (a.isEligible()) {
                eligible[eligibleCount++] = "{" + JsonUtil.pair("id", e.getId()) + ","
                        + JsonUtil.pair("name", e.getName()) + ","
                        + JsonUtil.pair("department", e.getDepartment()) + ","
                        + JsonUtil.pair("typeLabel", e.getTypeLabel()) + ","
                        + JsonUtil.pair("gradeCode", "G" + e.getGrade()) + ","
                        + JsonUtil.pair("promotionType", a.isConversion() ? "Conversion" : "Promotion") + ","
                        + JsonUtil.pair("readinessScore", a.getReadiness().getTotal()) + "}";
            }
        }

        // department arrays
        String[] headcount = new String[departments.length];
        String[] avgScores = new String[departments.length];
        for (int i = 0; i < departments.length; i++) {
            headcount[i] = "{" + JsonUtil.pair("label", departments[i]) + "," + JsonUtil.pair("count", deptCount[i]) + "}";
            avgScores[i] = "{" + JsonUtil.pair("department", departments[i]) + ","
                    + JsonUtil.pair("average", deptScored[i] == 0 ? 0 : deptScoreSum[i] / deptScored[i]) + ","
                    + JsonUtil.pair("reviewed", deptScored[i]) + "}";
        }
        String[] byType = {
            "{" + JsonUtil.pair("label", "Full-time") + "," + JsonUtil.pair("count", fullTime) + "}",
            "{" + JsonUtil.pair("label", "Contract") + "," + JsonUtil.pair("count", contract) + "}",
            "{" + JsonUtil.pair("label", "Intern") + "," + JsonUtil.pair("count", interns) + "}"
        };

        // 5 most recent promotions, with the employee's name added
        PromotionRecord[] promotions = promotionRepository.getAllNewestFirst();
        int recentCount = Math.min(5, promotions.length);
        String[] recent = new String[recentCount];
        for (int i = 0; i < recentCount; i++) {
            Employee e = employeeRepository.findById(promotions[i].getEmployeeId());
            recent[i] = JsonUtil.addFields(promotions[i].toJson(),
                    JsonUtil.pair("name", e == null ? "(unknown)" : e.getName()));
        }

        return "{"
                + JsonUtil.pairRaw("totals", "{"
                    + JsonUtil.pair("active", active) + ","
                    + JsonUtil.pair("inactive", inactive) + ","
                    + JsonUtil.pair("eligible", eligibleCount) + ","
                    + JsonUtil.pair("onLeaveToday", onLeave) + ","
                    + JsonUtil.pair("averageScore", scored == 0 ? 0 : scoreSum / scored) + ","
                    + JsonUtil.pair("reviewsDue", reviewsDue) + ","
                    + JsonUtil.pair("reviewPeriod", year + "-Q" + quarter) + "}") + ","
                + JsonUtil.pairRaw("headcountByType", JsonUtil.array(byType, byType.length)) + ","
                + JsonUtil.pairRaw("headcountByDepartment", JsonUtil.array(headcount, headcount.length)) + ","
                + JsonUtil.pairRaw("avgScoreByDepartment", JsonUtil.array(avgScores, avgScores.length)) + ","
                + JsonUtil.pairRaw("eligibleEmployees", JsonUtil.array(eligible, eligibleCount)) + ","
                + JsonUtil.pairRaw("recentPromotions", JsonUtil.array(recent, recentCount))
                + "}";
    }

    private int indexOf(String[] list, String value) {
        for (int i = 0; i < list.length; i++) {
            if (list[i].equalsIgnoreCase(value)) return i;
        }
        return -1;
    }
}
