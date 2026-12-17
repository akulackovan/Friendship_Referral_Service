package org.friendship_referral_service.support;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.entity.UserEntity;
import org.friendship_referral_service.exception.UserAlreadyExistsException;

public class InMemoryUserDao implements UserDao {

    private final Map<UUID, UserEntity> usersById = new LinkedHashMap<>();

    @Override
    public synchronized void insert(UserEntity user) {
        if (existsByLogin(user.getLogin())) {
            throw new UserAlreadyExistsException("User already exists: " + user.getLogin());
        }
        usersById.put(user.getId(), copy(user));
    }

    @Override
    public synchronized Optional<UserEntity> findById(UUID id) {
        return Optional.ofNullable(usersById.get(id)).map(InMemoryUserDao::copy);
    }

    @Override
    public synchronized Optional<UserEntity> findByLogin(String login) {
        return usersById.values().stream()
                .filter(user -> user.getLogin().equals(login))
                .findFirst()
                .map(InMemoryUserDao::copy);
    }

    @Override
    public synchronized boolean existsByLogin(String login) {
        return usersById.values().stream().anyMatch(user -> user.getLogin().equals(login));
    }

    @Override
    public synchronized Optional<UserEntity> findByReferralCode(String code) {
        return usersById.values().stream()
                .filter(user -> user.getReferralCode().equals(code))
                .findFirst()
                .map(InMemoryUserDao::copy);
    }

    @Override
    public synchronized boolean existsByReferralCode(String code) {
        return usersById.values().stream().anyMatch(user -> user.getReferralCode().equals(code));
    }

    @Override
    public synchronized List<UserEntity> findInvitedBy(UUID inviterId) {
        return usersById.values().stream()
                .filter(user -> inviterId.equals(user.getInvitedBy()))
                .sorted(Comparator.comparing(UserEntity::getCreatedAt).reversed())
                .map(InMemoryUserDao::copy)
                .toList();
    }

    @Override
    public synchronized List<UserEntity> findAllByIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return usersById.values().stream()
                .filter(user -> ids.contains(user.getId()))
                .sorted(Comparator.comparing(UserEntity::getLogin))
                .map(InMemoryUserDao::copy)
                .toList();
    }

    private static UserEntity copy(UserEntity source) {
        return UserEntity.builder()
                .id(source.getId())
                .login(source.getLogin())
                .referralCode(source.getReferralCode())
                .invitedBy(source.getInvitedBy())
                .createdAt(source.getCreatedAt())
                .build();
    }
}
