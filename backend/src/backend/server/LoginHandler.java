package backend.server;

import backend.exception.HrException;
import backend.service.AuthService;
import backend.util.JsonUtil;

/**
 * POST /api/login   body: {"username":"admin","password":"admin123"}
 */
public class LoginHandler extends BaseHandler {

    private final AuthService authService;

    public LoginHandler(AuthService authService) {
        this.authService = authService;
    }

    @Override
    protected ApiResponse route(ApiRequest req) throws HrException {
        if (!req.getMethod().equals("POST") || req.segmentCount() != 1) {
            return notFound(req);
        }
        String username = authService.login(req.str("username"), req.str("password"));
        return ApiResponse.ok("{" + JsonUtil.pair("success", true) + "," + JsonUtil.pair("username", username) + "}");
    }
}
