package com.mikey.gongsoccer.modules.auth.dto.request;

import lombok.Data;

@Data
public class SignupUserDto {
    private String email;
    private String password;
}