package com.mikey.gongsoccer.modules.user.service;

import com.mikey.gongsoccer.modules.user.dto.response.BalanceResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    // TODO: balance is only incremented when a top-up request is APPROVED (captain approval flow, not built yet)
    public BalanceResponse getBalance(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        BigDecimal balance = user.getBalance() != null ? user.getBalance() : BigDecimal.ZERO;
        return new BalanceResponse(user.getId(), balance);
    }
}
