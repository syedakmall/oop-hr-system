package backend.server;

import backend.exception.HrException;
import backend.exception.InvalidInputException;
import backend.service.AIService;
import backend.util.JsonValue;

/**
 * GET  /api/ai/promotion-report/{id}   AI (or rule-based) promotion report
 * POST /api/ai/compare                 body: {"employeeIds": ["E001", "E004"]}
 */
public class AIHandler extends BaseHandler {

    private final AIService aiService;

    public AIHandler(AIService aiService) {
        this.aiService = aiService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (req.getMethod().equals("GET") && req.segmentCount() == 3
                && req.segment(1).equals("promotion-report")) {
            return ApiResponse.ok(aiService.promotionReport(req.segment(2)));
        }

        if (req.getMethod().equals("POST") && req.segmentCount() == 2 && req.segment(1).equals("compare")) {
            JsonValue ids = req.body().get("employeeIds");
            if (ids == null || !ids.isArray()) {
                throw new InvalidInputException("employeeIds must be a list of 2 or 3 employee IDs.");
            }
            String[] employeeIds = new String[ids.size()];
            for (int i = 0; i < ids.size(); i++) {
                employeeIds[i] = ids.at(i).asString();
                if (employeeIds[i] == null || employeeIds[i].trim().isEmpty()) {
                    throw new InvalidInputException("employeeIds must only contain employee IDs.");
                }
            }
            return ApiResponse.ok(aiService.compare(employeeIds));
        }

        return notFound(req);
    }
}
