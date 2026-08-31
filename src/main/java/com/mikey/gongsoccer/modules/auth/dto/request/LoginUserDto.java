package com.mikey.gongsoccer.modules.auth.dto.request;

import lombok.Data;

@Data
public class LoginUserDto {
    String email;
    String password;
}