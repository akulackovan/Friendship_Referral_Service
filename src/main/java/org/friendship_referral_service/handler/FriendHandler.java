package org.friendship_referral_service.handler;

import com.sun.net.httpserver.HttpExchange;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.dto.response.FriendInfoDto;
import org.friendship_referral_service.exception.EndpointNotFoundException;
import org.friendship_referral_service.service.FriendService;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.friendship_referral_service.util.HandlerUtils.parseRequestId;

public class FriendHandler extends BaseHttpHandler {

    private static final String BASE_PATH = "/friends";

    private final FriendService friendService;

    public FriendHandler(UserDao userDao, FriendService friendService) {
        super(userDao);
        this.friendService = friendService;
    }


    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if (method.equals("GET") && path.equals(BASE_PATH)) {
            handleGetAllFriends(exchange);
            return;
        }
        if (method.equals("DELETE")) {
            handleDeleteFriendById(exchange, path);
            return;
        }

        throw new EndpointNotFoundException("Endpoint not found: " + method + " " + path);
    }

    private void handleGetAllFriends(HttpExchange exchange) throws IOException {
        UUID currentUserId = requireAuthenticatedUser(exchange);
        List<FriendInfoDto> friendInfos = friendService.getAllFriendsInfo(currentUserId);
        sendJson(exchange, 200, friendInfos);
    }

    private void handleDeleteFriendById(HttpExchange exchange, String path) throws IOException {
        String[] pathParts = path.split("/");
        boolean isValid = pathParts.length == 3
                && pathParts[1].equals("friends")
                && !pathParts[2].isBlank();
        if (!isValid) {
            throw new EndpointNotFoundException("Endpoint not found: DELETE " + path);
        }

        UUID currentUserId = requireAuthenticatedUser(exchange);
        UUID friendId = parseRequestId(pathParts[2]);
        friendService.deleteFriendById(currentUserId, friendId);
        sendEmpty(exchange, 204);
    }
}
