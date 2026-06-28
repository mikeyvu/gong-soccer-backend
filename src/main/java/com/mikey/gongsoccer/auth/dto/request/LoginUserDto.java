package com.mikey.gongsoccer.auth.dto.request;

import lombok.Data;

@Data
public class LoginUserDto {
    String email;
    String password;
}