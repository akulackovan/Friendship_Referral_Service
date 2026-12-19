package org.friendship_referral_service;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.friendship_referral_service.config.TransactionRunner;
import org.friendship_referral_service.dao.FriendRequestDao;
import org.friendship_referral_service.dao.FriendshipDao;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.handler.FriendHandler;
import org.friendship_referral_service.handler.FriendRequestHandler;
import org.friendship_referral_service.handler.UserHandler;
import org.friendship_referral_service.service.FriendRequestService;
import org.friendship_referral_service.service.FriendService;
import org.friendship_referral_service.service.UserService;

import com.sun.net.httpserver.HttpServer;

public class App {

    private final HttpServer server;
    private final ExecutorService executor;

    public App(
            int port,
            int threads,
            TransactionRunner transactionRunner,
            UserDao userDao,
            FriendRequestDao friendRequestDao,
            FriendshipDao friendshipDao
    ) throws IOException {
        UserService userService = new UserService(userDao);
        FriendRequestService friendRequestService = new FriendRequestService(
                transactionRunner, friendRequestDao, friendshipDao, userDao);
        FriendService friendService = new FriendService(friendshipDao, userDao);

        UserHandler userHandler = new UserHandler(userDao, userService);
        FriendRequestHandler friendRequestHandler = new FriendRequestHandler(userDao, friendRequestService);
        FriendHandler friendHandler = new FriendHandler(userDao, friendService);

        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/register", userHandler);
        this.server.createContext("/join", userHandler);
        this.server.createContext("/code", userHandler);
        this.server.createContext("/referrals", userHandler);
        this.server.createContext("/friend-requests", friendRequestHandler);
        this.server.createContext("/friends", friendHandler);

        this.server.createContext("/health", exchange -> {
            byte[] resp = "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });

        this.executor = Executors.newFixedThreadPool(threads);
        this.server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }
}
