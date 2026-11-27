package backend.server;

/**
 * Catches every URL that no other handler matches and answers with a JSON 404,
 * so the frontend always receives {"error": ..., "message": ...}.
 */
public class NotFoundHandler extends BaseHandler {

    @Override
    protected ApiResponse route(ApiRequest req) {
        return notFound(req);
    }
}
