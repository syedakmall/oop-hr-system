package backend.server;

import backend.exception.HrException;
import backend.model.Review;
import backend.service.ReviewService;

/**
 * GET  /api/reviews[?employeeId=E001]   list reviews (newest first)
 * POST /api/reviews                     add a review
 *      body: {"employeeId","year","quarter","quality","delivery","teamwork","attendance","comment"}
 */
public class ReviewHandler extends BaseHandler {

    private final ReviewService reviewService;

    public ReviewHandler(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (req.segmentCount() != 1) {
            return notFound(req);
        }
        if (req.getMethod().equals("GET")) {
            Review[] reviews = reviewService.list(req.queryParam("employeeId"));
            String[] items = new String[reviews.length];
            for (int i = 0; i < reviews.length; i++) {
                items[i] = reviews[i].toJson();
            }
            return ApiResponse.ok(jsonArray(items, items.length));
        }
        if (req.getMethod().equals("POST")) {
            Review review = reviewService.add(req.str("employeeId"), req.requiredInt("year"),
                    req.requiredInt("quarter"), req.num("quality"), req.num("delivery"),
                    req.num("teamwork"), req.num("attendance"), req.str("comment"));
            return ApiResponse.created(review.toJson());
        }
        return notFound(req);
    }
}
