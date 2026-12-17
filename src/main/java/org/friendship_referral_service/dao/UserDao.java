package org.friendship_referral_service.dao;

import org.friendship_referral_service.entity.UserEntity;
import org.friendship_referral_service.exception.InvalidReferralCodeException;
import org.friendship_referral_service.exception.UserAlreadyExistsException;
import org.friendship_referral_service.util.ReferralCodeGenerator;
import org.jdbi.v3.sqlobject.config.RegisterBeanMapper;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.customizer.BindBean;
import org.jdbi.v3.sqlobject.customizer.BindList;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;
import org.jdbi.v3.sqlobject.transaction.Transaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RegisterBeanMapper(UserEntity.class)
public interface UserDao {

    @SqlUpdate("""
            INSERT INTO users (id, login, referral_code, invited_by)
            VALUES (:id, :login, :referralCode, :invitedBy)
            """)
    void insert(@BindBean UserEntity user);

    @SqlQuery("SELECT * FROM users WHERE id = :id")
    Optional<UserEntity> findById(@Bind("id") UUID id);

    @SqlQuery("SELECT * FROM users WHERE login = :login")
    Optional<UserEntity> findByLogin(@Bind("login") String login);

    @SqlQuery("""
            SELECT EXISTS(
                SELECT 1 FROM users
                WHERE login = :login
            )
            """)
    boolean existsByLogin(@Bind("login") String login);

    @SqlQuery("SELECT * FROM users WHERE referral_code = :code")
    Optional<UserEntity> findByReferralCode(@Bind("code") String code);

    @SqlQuery("""
            SELECT EXISTS(
                SELECT 1 FROM users
                WHERE referral_code = :code
            )
            """)
    boolean existsByReferralCode(@Bind("code") String login);

    @SqlQuery("SELECT * FROM users WHERE invited_by = :inviterId ORDER BY created_at DESC")
    List<UserEntity> findInvitedBy(@Bind("inviterId") UUID inviterId);

    @SqlQuery("""
        SELECT * FROM users
        WHERE id IN (<ids>)
        ORDER BY login
        """)
    List<UserEntity> findAllByIds(@BindList("ids") List<UUID> ids);

    @Transaction
    default UserEntity registerInTransaction(String login, String inviteCode) {
        if (existsByLogin(login)) {
            throw new UserAlreadyExistsException("User already exists: " + login);
        }

        UUID invitedBy = null;
        if (inviteCode != null && !inviteCode.isBlank()) {
            UserEntity inviter = findByReferralCode(inviteCode)
                    .orElseThrow(() -> new InvalidReferralCodeException("Invalid referral code: " + inviteCode));
            invitedBy = inviter.getId();
        }

        String personalCode = ReferralCodeGenerator.generate();
        while (existsByReferralCode(personalCode)) {
            personalCode = ReferralCodeGenerator.generate();
        }

        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .login(login)
                .referralCode(personalCode)
                .invitedBy(invitedBy)
                .createdAt(Instant.now())
                .build();

        insert(user);
        return user;
    }
}
