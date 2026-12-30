package com.mikey.gongsoccer.modules.user.service;

import com.mikey.gongsoccer.modules.user.dto.response.BalanceResponse;
import com.mikey.gongsoccer.modules.user.dto.response.UserProfileResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    public UserProfileResponse getProfile(Long userId) {
        return userRepository.findProfile(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    // Balance is only incremented when a captain approves a top-up request (TopUpService.approve)
    public BalanceResponse getBalance(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        BigDecimal balance = user.getBalance() != null ? user.getBalance() : BigDecimal.ZERO;
        return new BalanceResponse(user.getId(), balance);
    }
}
