package com.mikey.gongsoccer.modules.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class UserDto {
    private Long id;
    private String email;
    private List<String> roles;
    // Both null when the user has no profile
    private String fullName;
    private String avatarUrl;
}
