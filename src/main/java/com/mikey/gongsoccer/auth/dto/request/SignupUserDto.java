package com.mikey.gongsoccer.auth.dto.request;

import lombok.Data;

@Data
public class SignupUserDto {
    private String email;
    private String password;
}