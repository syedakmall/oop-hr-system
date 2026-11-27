package backend.server;

import backend.exception.HrException;
import backend.model.LeaveRecord;
import backend.service.LeaveService;

/**
 * GET  /api/leave[?employeeId=E001]   list leave (newest first)
 * POST /api/leave                     record leave
 *      body: {"employeeId","type","startDate","endDate","reason"}
 */
public class LeaveHandler extends BaseHandler {

    private final LeaveService leaveService;

    public LeaveHandler(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (req.segmentCount() != 1) {
            return notFound(req);
        }
        if (req.getMethod().equals("GET")) {
            LeaveRecord[] records = leaveService.list(req.queryParam("employeeId"));
            String[] items = new String[records.length];
            for (int i = 0; i < records.length; i++) {
                items[i] = records[i].toJson();
            }
            return ApiResponse.ok(jsonArray(items, items.length));
        }
        if (req.getMethod().equals("POST")) {
            LeaveRecord record = leaveService.add(req.str("employeeId"), req.str("type"),
                    req.str("startDate"), req.str("endDate"), req.str("reason"));
            return ApiResponse.created(record.toJson());
        }
        return notFound(req);
    }
}
