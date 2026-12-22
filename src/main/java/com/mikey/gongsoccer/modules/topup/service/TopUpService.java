package com.mikey.gongsoccer.modules.topup.service;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.team.service.TeamService;
import com.mikey.gongsoccer.modules.topup.dto.response.CaptainTopUpResponse;
import com.mikey.gongsoccer.modules.topup.dto.response.TopUpResponse;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.topup.repository.TopUpRequestRepository;
import com.mikey.gongsoccer.modules.user.repository.UserProfileRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TopUpService {
    // Matches the amount column: precision 12, scale 2
    private static final int MAX_INTEGER_DIGITS = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final TopUpRequestRepository topUpRequestRepository;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final TeamRepository teamRepository;
    private final TeamService teamService;

    public TopUpResponse create(Long userId, BigDecimal amount) {
        validateAmount(amount);
        // A captain approving it would credit their own team's fund, so a team is required
        if (!teamService.hasTeam(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Join a team first");
        }

        TopUpRequestEntity request = new TopUpRequestEntity();
        request.setUserEntity(userRepository.getReferenceById(userId));
        request.setAmount(amount);
        request.setStatus(TopUpStatus.PENDING);
        topUpRequestRepository.save(request);

        return TopUpResponse.from(request);
    }

    public List<TopUpResponse> listForUser(Long userId) {
        return topUpRequestRepository.findByUserEntity_IdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(TopUpResponse::from)
                .toList();
    }

    // Captain side: requests from members of the captain's own team.
    // Oldest first so the captain reviews requests in the order they came in.
    public PageResponse<CaptainTopUpResponse> listByStatus(Long captainId, TopUpStatus status, int page, int size) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Long teamId = teamService.getCaptainTeamId(captainId);
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").ascending().and(Sort.by("id").ascending()));
        return PageResponse.from(topUpRequestRepository.findCaptainTopUps(teamId, status, pageable));
    }

    @Transactional
    public CaptainTopUpResponse approve(Long requestId, Long captainId) {
        // Looked up before any writes so a captain without a team fails cleanly
        TeamEntity team = teamService.getCaptainTeam(captainId);
        TopUpRequestEntity request = loadPendingForUpdate(requestId, team.getId());

        userRepository.addToBalance(request.getUserEntity().getId(), request.getAmount());
        teamRepository.addToFundBalance(team.getId(), request.getAmount());

        markReviewed(request, TopUpStatus.APPROVED, captainId);
        return toCaptainResponse(request);
    }

    @Transactional
    public CaptainTopUpResponse reject(Long requestId, Long captainId) {
        Long teamId = teamService.getCaptainTeamId(captainId);
        TopUpRequestEntity request = loadPendingForUpdate(requestId, teamId);
        markReviewed(request, TopUpStatus.REJECTED, captainId);
        return toCaptainResponse(request);
    }

    private CaptainTopUpResponse toCaptainResponse(TopUpRequestEntity request) {
        String fullName = userProfileRepository.findFullName(request.getUserEntity().getId()).orElse(null);
        return CaptainTopUpResponse.from(request, fullName);
    }

    // Another team's request is reported as not found, before the status check, so its existence isn't revealed
    private TopUpRequestEntity loadPendingForUpdate(Long requestId, Long teamId) {
        TopUpRequestEntity request = topUpRequestRepository.findByIdForUpdate(requestId)
                .filter(found -> teamService.isMember(found.getUserEntity().getId(), teamId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Top-up request not found"));
        if (request.getStatus() != TopUpStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Top-up request has already been reviewed");
        }
        return request;
    }

    private void markReviewed(TopUpRequestEntity request, TopUpStatus status, Long captainId) {
        request.setStatus(status);
        request.setReviewedBy(userRepository.getReferenceById(captainId));
        request.setReviewedAt(Instant.now());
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
