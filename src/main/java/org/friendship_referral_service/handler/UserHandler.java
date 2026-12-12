package org.friendship_referral_service.handler;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.dto.request.RegisterByReferralCodeRequest;
import org.friendship_referral_service.dto.request.RegisterRequest;
import org.friendship_referral_service.dto.response.RegisterResponse;
import org.friendship_referral_service.entity.UserEntity;
import org.friendship_referral_service.exception.BadRequestException;
import org.friendship_referral_service.exception.EndpointNotFoundException;
import org.friendship_referral_service.service.UserService;

import com.sun.net.httpserver.HttpExchange;

import lombok.extern.slf4j.Slf4j;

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
                        String code = (body.code() != null && !body.code().isBlank())
                                ? body.code()
                                : extractQueryParam(exchange, "ref");

                        if (code == null || code.isBlank()) {
                            throw new BadRequestException("Referral code is required");
                        }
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
