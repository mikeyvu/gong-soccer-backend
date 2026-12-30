package com.mikey.gongsoccer.modules.user.controller;

import com.mikey.gongsoccer.modules.user.dto.request.CompleteProfileRequest;
import com.mikey.gongsoccer.modules.user.dto.response.BalanceResponse;
import com.mikey.gongsoccer.modules.user.dto.response.ProfileResponse;
import com.mikey.gongsoccer.modules.user.dto.response.UserProfileResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.entity.UserProfileEntity;
import com.mikey.gongsoccer.modules.user.repository.UserProfileRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import com.mikey.gongsoccer.modules.user.service.FileStorageService;
import com.mikey.gongsoccer.modules.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class ProfileController {
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final FileStorageService fileStorageService;
    private final UserService userService;

    // The caller's name and photo, null when they have no profile
    @GetMapping("/profile")
    public ResponseEntity<UserProfileResponse> profile(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(userService.getProfile(principal.getId()));
    }

    @PostMapping(value = "/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProfileResponse> completeProfile(
            @ModelAttribute CompleteProfileRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        if (request.getFullName() == null || request.getFullName().isBlank()) {
            throw new RuntimeException("Full name is required");
        }

        UserEntity user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new RuntimeException("User not found"));

        UserProfileEntity profile = userProfileRepository.findById(user.getId())
                .orElseGet(UserProfileEntity::new);
        profile.setUserEntity(user);
        profile.setFullName(request.getFullName());
        profile.setPhone(request.getPhone());
        profile.setDateOfBirth(request.getDateOfBirth());
        if (request.getAvatar() != null && !request.getAvatar().isEmpty()) {
            profile.setAvatar(fileStorageService.store(request.getAvatar(), user.getId()));
        }
        userProfileRepository.save(profile);

        return ResponseEntity.ok(new ProfileResponse(
                profile.getFullName(), profile.getPhone(), profile.getDateOfBirth(), profile.getAvatar(), true));
    }

    @GetMapping("/balance")
    public ResponseEntity<BalanceResponse> balance(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(userService.getBalance(principal.getId()));
    }
}
