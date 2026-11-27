package backend.server;

import backend.exception.HrException;
import backend.service.DashboardService;

/**
 * GET /api/dashboard   summary numbers for the dashboard page
 */
public class DashboardHandler extends BaseHandler {

    private final DashboardService dashboardService;

    public DashboardHandler(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (req.getMethod().equals("GET") && req.segmentCount() == 1) {
            return ApiResponse.ok(dashboardService.buildDashboardJson());
        }
        return notFound(req);
    }
}
