package com.mikey.gongsoccer.modules.auth.controller;

import com.mikey.gongsoccer.modules.auth.dto.request.LoginUserDto;
import com.mikey.gongsoccer.modules.auth.dto.request.SignupUserDto;
import com.mikey.gongsoccer.modules.auth.dto.request.VerifyUserDto;
import com.mikey.gongsoccer.modules.auth.dto.response.LoginResponse;
import com.mikey.gongsoccer.modules.auth.dto.response.MembershipDto;
import com.mikey.gongsoccer.modules.auth.dto.response.SignupResponse;
import com.mikey.gongsoccer.modules.auth.dto.response.TeamDto;
import com.mikey.gongsoccer.modules.auth.dto.response.UserDto;
import com.mikey.gongsoccer.modules.auth.service.AuthService;
import com.mikey.gongsoccer.modules.auth.service.JwtService;
import com.mikey.gongsoccer.modules.user.dto.response.UserProfileResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.repository.UserProfileRepository;
import com.mikey.gongsoccer.modules.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final JwtService jwtService;
    private final AuthService authService;
    private final UserProfileRepository userProfileRepository;
    private final UserService userService;

    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(@RequestBody SignupUserDto request) {
        return ResponseEntity.ok(authService.signup(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> authenticate(@RequestBody LoginUserDto loginUserDto) {
        UserEntity authenticatedUser = authService.authenticate(loginUserDto);
        String jwtToken = jwtService.generateToken(authenticatedUser);

        boolean hasProfile = userProfileRepository.existsByUserEntity(authenticatedUser);
        UserDto user = toUserDto(authenticatedUser);
        List<MembershipDto> memberships = toMembershipDtos(authenticatedUser);

        LoginResponse loginResponse = new LoginResponse(
                jwtToken, jwtService.getExpirationTime(), hasProfile, user, memberships);
        return ResponseEntity.ok(loginResponse);
    }

    private UserDto toUserDto(UserEntity user) {
        List<String> roles = user.getMemberships().stream()
                .map(membership -> membership.getRoleEntity().getName())
                .distinct()
                .toList();
        UserProfileResponse profile = userService.getProfile(user.getId());
        return new UserDto(user.getId(), user.getEmail(), roles, profile.fullName(), profile.avatarUrl());
    }

    private List<MembershipDto> toMembershipDtos(UserEntity user) {
        return user.getMemberships().stream()
                .map(membership -> new MembershipDto(
                        new TeamDto(membership.getTeamEntity().getId(), membership.getTeamEntity().getName()),
                        membership.getRoleEntity().getName()))
                .toList();
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyUser(@RequestBody VerifyUserDto verifyUserDto) {
        try {
            authService.verifyUser(verifyUserDto);
            return ResponseEntity.ok("Account verified successfully");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<?> resendVerificationCode(@RequestBody Map<String, String> body) {
        try {
            authService.resendVerificationCode(body.get("email"));
            return ResponseEntity.ok("Verification code sent");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}