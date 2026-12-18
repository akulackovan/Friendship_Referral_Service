package org.friendship_referral_service.dao;

import org.friendship_referral_service.entity.FriendshipEntity;
import org.jdbi.v3.sqlobject.config.RegisterBeanMapper;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;
import org.jdbi.v3.sqlobject.transaction.Transaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RegisterBeanMapper(FriendshipEntity.class)
public interface FriendshipDao {

    @SqlQuery("""
            SELECT EXISTS(
                SELECT 1 FROM friendship
                WHERE (user_id = :userId AND friend_id = :friendId)
                   OR (user_id = :friendId AND friend_id = :userId)
            )
            """)
    boolean areFriends(@Bind("userId") UUID userId, @Bind("friendId") UUID friendId);

    @SqlUpdate("""
            INSERT INTO friendship (id, user_id, friend_id, created_at)
            VALUES (:id1, :userId, :friendId, :now), (:id2, :friendId, :userId, :now)
            ON CONFLICT (user_id, friend_id) DO NOTHING
            """)
    void insertBothDirections(@Bind("id1") UUID id1, @Bind("id2") UUID id2,
                              @Bind("userId") UUID userId, @Bind("friendId") UUID friendId,
                              @Bind("now") Instant now);

    @SqlQuery("""
            SELECT friend_id FROM friendship WHERE user_id = :userId
            """)
    List<UUID> findFriendIdsByUserId(@Bind("userId") UUID userId);

    @SqlUpdate("""
            DELETE FROM friendship
            WHERE (user_id = :userId AND friend_id = :friendId)
               OR (user_id = :friendId AND friend_id = :userId)
            """)
    void removeFriendshipBetween(@Bind("userId") UUID userId, @Bind("friendId") UUID friendId);

    @Transaction
    default void createBothDirections(UUID userId, UUID friendId) {
        insertBothDirections(UUID.randomUUID(), UUID.randomUUID(), userId, friendId, Instant.now());
    }
}
