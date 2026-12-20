package org.friendship_referral_service.handler;

import com.sun.net.httpserver.HttpExchange;
import lombok.extern.slf4j.Slf4j;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.dto.request.RegisterByReferralCodeRequest;
import org.friendship_referral_service.dto.request.RegisterRequest;
import org.friendship_referral_service.dto.response.RegisterResponse;
import org.friendship_referral_service.entity.UserEntity;
import org.friendship_referral_service.exception.BadRequestException;
import org.friendship_referral_service.exception.EndpointNotFoundException;
import org.friendship_referral_service.service.UserService;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
public class UserHandler extends BaseHttpHandler{

    private final UserService userService;

    public UserHandler(UserDao userDao, UserService userService) {
        super(userDao);
        this.userService = userService;
    }


    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        switch (method) {
            case "POST" -> {
                switch (path) {
                    case "/register" -> {
                        RegisterRequest body = readBody(exchange, RegisterRequest.class);
                        registration(exchange, body.login(), null);
                    }
                    case "/join" -> {
                        RegisterByReferralCodeRequest body = readBody(exchange, RegisterByReferralCodeRequest.class);
                        String code = referralCode(body.code(), exchange.getRequestURI().getRawQuery());
                        registration(exchange, body.login(), code);
                    }
                    default -> throw new EndpointNotFoundException("Endpoint not found: " + method + " " + path);
                }
            }
            case "GET" -> {
                switch (path) {
                    case "/code" -> getReferralCode(exchange);
                    case "/referrals" -> getUsersByReferralCode(exchange);
                    default -> throw new EndpointNotFoundException("Endpoint not found: " + method + " " + path);
                }
            }
            default -> throw new EndpointNotFoundException("Endpoint not found: " + method + " " + path);
        }
    }

    private String referralCode(String bodyCode, String query) {
        String ref = extractRef(query);
        if (bodyCode != null && ref != null && !bodyCode.equals(ref)) {
            throw new BadRequestException("Referral codes in body and URL must match");
        }
        String code = bodyCode != null ? bodyCode : ref;
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Referral code is required");
        }
        if (!code.matches("[A-Z0-9]{8}")) {
            throw new BadRequestException("Referral code must contain 8 uppercase Latin letters or digits");
        }
        return code;
    }

    private String extractRef(String query) {
        if (query == null) {
            return null;
        }
        String ref = null;
        for (String param : query.split("&")) {
            String[] pair = param.split("=", 2);
            if (!"ref".equals(URLDecoder.decode(pair[0], StandardCharsets.UTF_8))) {
                continue;
            }
            if (ref != null) {
                throw new BadRequestException("Only one ref parameter is allowed");
            }
            ref = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
        }
        return ref;
    }

    private void registration(HttpExchange exchange, String login, String code) throws IOException {
        UserEntity created = userService.registration(login, code);
        RegisterResponse response = new RegisterResponse(
                created.getId(),
                created.getLogin(),
                created.getReferralCode(),
                created.getInvitedBy()
        );

        sendJson(exchange, 200, response);
    }


    private void getReferralCode(HttpExchange exchange) throws IOException {
        UUID currentUserId = requireAuthenticatedUser(exchange);
        String code = userService.getReferralCode(currentUserId);
        sendJson(exchange, 200, Map.of("referralCode", code));
    }

    private void getUsersByReferralCode(HttpExchange exchange) throws IOException {
        UUID currentUserId = requireAuthenticatedUser(exchange);
        List<UserEntity> invited = userService.getInvitedUsers(currentUserId);
        List<Map<String, Object>> items = invited.stream()
                .map(u -> Map.<String, Object>of("id", u.getId(), "login", u.getLogin()))
                .toList();

        sendJson(exchange, 200, Map.of(
                "invited", items,
                "totalCount", items.size()
        ));
    }
}
