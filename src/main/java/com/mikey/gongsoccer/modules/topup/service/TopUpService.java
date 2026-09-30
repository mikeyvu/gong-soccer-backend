package com.mikey.gongsoccer.modules.topup.service;

import com.mikey.gongsoccer.modules.topup.dto.response.TopUpResponse;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.topup.repository.TopUpRequestRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TopUpService {
    // Matches the amount column: precision 12, scale 2
    private static final int MAX_INTEGER_DIGITS = 10;

    private final TopUpRequestRepository topUpRequestRepository;
    private final UserRepository userRepository;

    public TopUpResponse create(Long userId, BigDecimal amount) {
        validateAmount(amount);

        TopUpRequestEntity request = new TopUpRequestEntity();
        request.setUserEntity(userRepository.getReferenceById(userId));
        request.setAmount(amount);
        request.setStatus(TopUpStatus.PENDING);
        topUpRequestRepository.save(request);

        // TODO: notify the team captain to approve/reject this request (captain approval flow).
        //  On APPROVED, add the amount to UserEntity.balance.
        return TopUpResponse.from(request);
    }

    public List<TopUpResponse> listForUser(Long userId) {
        return topUpRequestRepository.findByUserEntity_IdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(TopUpResponse::from)
                .toList();
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount is required");
        }
        if (amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount must be greater than 0");
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount can have at most 2 decimal places");
        }
        if (normalized.precision() - normalized.scale() > MAX_INTEGER_DIGITS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount is too large");
        }
    }
}
