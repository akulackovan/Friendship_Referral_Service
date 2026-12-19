package org.friendship_referral_service;

import java.io.IOException;

import org.friendship_referral_service.config.DatabaseConfig;
import org.friendship_referral_service.config.JdbiTransactionRunner;
import org.friendship_referral_service.dao.FriendRequestDao;
import org.friendship_referral_service.dao.FriendshipDao;
import org.friendship_referral_service.dao.UserDao;
import org.jdbi.v3.core.Jdbi;

public class Main {
    public static void main(String[] args) throws IOException {
        Jdbi jdbi = DatabaseConfig.createJdbi();
        App app = new App(
                8080,
                10,
                new JdbiTransactionRunner(jdbi),
                jdbi.onDemand(UserDao.class),
                jdbi.onDemand(FriendRequestDao.class),
                jdbi.onDemand(FriendshipDao.class)
        );
        app.start();

        app.start();
        System.out.println("Server started on port 8080");
    }
}
