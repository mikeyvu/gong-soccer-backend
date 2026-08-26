package com.mikey.gongsoccer.modules.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class LoginResponse {
    private String token;
    private long expiresIn;
    private boolean hasProfile;
    private UserDto user;
    private List<MembershipDto> memberships;
}