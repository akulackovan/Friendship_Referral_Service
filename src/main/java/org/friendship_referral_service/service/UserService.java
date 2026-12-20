package org.friendship_referral_service.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.entity.UserEntity;
import org.friendship_referral_service.exception.BadRequestException;
import org.friendship_referral_service.exception.EntityNotFoundException;

import java.util.List;
import java.util.UUID;

@Slf4j
@AllArgsConstructor
public class UserService {
    private UserDao userDao;

    public UserEntity registration(String rawLogin, String referralCode) {
        String login = validateAndNormalizeLogin(rawLogin);

        return userDao.registerInTransaction(login, referralCode);
    }

    public String getReferralCode(UUID userId) {
        return userDao.findById(userId)
                .map(UserEntity::getReferralCode)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    public List<UserEntity> getInvitedUsers(UUID userId) {
        return userDao.findInvitedBy(userId);
    }

    private String validateAndNormalizeLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new BadRequestException("Login must not be empty");
        }
        String trimmed = login.trim();
        if (trimmed.length() < 3 || trimmed.length() > 50) {
            throw new BadRequestException("Login length must be between 3 and 50 characters");
        }
        if (!trimmed.matches("^[a-zA-Z0-9_.-]+$")) {
            throw new BadRequestException("Login contains invalid characters");
        }
        return trimmed;
    }


}
