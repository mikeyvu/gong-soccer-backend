package com.mikey.gongsoccer.modules.auth.dto.request;

import lombok.Data;

@Data
public class VerifyUserDto {
    private String email;
    private String verificationCode;
}