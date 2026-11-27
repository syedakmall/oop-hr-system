package backend.server;

import backend.exception.HrException;
import backend.model.Employee;
import backend.model.PromotionRecord;
import backend.service.EmployeeService;
import backend.service.PromotionService;
import backend.util.JsonUtil;

/**
 * GET  /api/promotions[?employeeId=E001]   promotion history (newest first)
 * GET  /api/promotions/check/{id}          eligibility checklist + readiness score
 * POST /api/promotions/{id}                promote   body: {"newSalary": 9500, "note": "..."}
 */
public class PromotionHandler extends BaseHandler {

    private final PromotionService promotionService;
    private final EmployeeService employeeService;

    public PromotionHandler(PromotionService promotionService, EmployeeService employeeService) {
        this.promotionService = promotionService;
        this.employeeService = employeeService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        String method = req.getMethod();
        int parts = req.segmentCount();

        if (parts == 1 && method.equals("GET")) {
            PromotionRecord[] records = promotionService.history(req.queryParam("employeeId"));
            String[] items = new String[records.length];
            for (int i = 0; i < records.length; i++) {
                Employee e = findQuietly(records[i].getEmployeeId());
                items[i] = JsonUtil.addFields(records[i].toJson(),
                        JsonUtil.pair("name", e == null ? "(unknown)" : e.getName()));
            }
            return ApiResponse.ok(jsonArray(items, items.length));
        }

        if (parts == 3 && method.equals("GET") && req.segment(1).equals("check")) {
            // NotEligibleForPromotionException is caught inside assess(), so this
            // always returns 200 with eligible true/false and the full checklist.
            return ApiResponse.ok(promotionService.check(req.segment(2)).toJson());
        }

        if (parts == 2 && method.equals("POST")) {
            PromotionRecord record = promotionService.promote(req.segment(1), req.num("newSalary"), req.str("note"));
            Employee updated = employeeService.getById(req.segment(1));
            return ApiResponse.created("{" + JsonUtil.pairRaw("promotion", record.toJson()) + ","
                    + JsonUtil.pairRaw("employee", updated.toJson()) + "}");
        }

        return notFound(req);
    }

    private Employee findQuietly(String id) {
        try {
            return employeeService.getById(id);
        } catch (HrException e) {
            return null;
        }
    }
}
