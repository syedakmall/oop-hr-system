package backend.server;

import backend.exception.HrException;
import backend.service.ProgressService;

/**
 * GET /api/progress?period=week|month|year          company-wide progress and trends
 * GET /api/progress/{employeeId}?period=...         one person's progress
 */
public class ProgressHandler extends BaseHandler {

    private final ProgressService progressService;

    public ProgressHandler(ProgressService progressService) {
        this.progressService = progressService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (!req.getMethod().equals("GET")) {
            return notFound(req);
        }
        if (req.segmentCount() == 1) {
            return ApiResponse.ok(progressService.overallJson(req.queryParam("period")));
        }
        if (req.segmentCount() == 2) {
            return ApiResponse.ok(progressService.personJson(req.segment(1), req.queryParam("period")));
        }
        return notFound(req);
    }
}
