package org.friendship_referral_service.config;

import java.io.InputStream;
import java.util.Properties;

import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.postgres.PostgresPlugin;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

public class DatabaseConfig {

    public static Jdbi createJdbi() {
        Properties props = new Properties();
        try (InputStream is = DatabaseConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (is == null) {
                throw new IllegalStateException("Файл db.properties не найден");
            }
            props.load(is);
        } catch (Exception e) {
            throw new RuntimeException("Ошибка чтения db.properties", e);
        }

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(props.getProperty("db.url"));
        hikariConfig.setUsername(props.getProperty("db.user"));
        hikariConfig.setPassword(props.getProperty("db.password"));

        HikariDataSource dataSource = new HikariDataSource(hikariConfig);

        Jdbi jdbi = Jdbi.create(dataSource);
        jdbi.installPlugin(new SqlObjectPlugin());
        jdbi.installPlugin(new PostgresPlugin());
        return jdbi;
    }
}
