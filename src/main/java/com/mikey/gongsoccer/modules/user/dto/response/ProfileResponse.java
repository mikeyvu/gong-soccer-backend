package com.mikey.gongsoccer.modules.user.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDate;

@Data
@AllArgsConstructor
public class ProfileResponse {
    private String fullName;
    private String phone;
    private LocalDate dateOfBirth;
    private String avatar;
    private boolean hasProfile;
}
