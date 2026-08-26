package com.mikey.gongsoccer.modules.auth.service;

import com.mikey.gongsoccer.modules.auth.dto.request.LoginUserDto;
import com.mikey.gongsoccer.modules.auth.dto.request.SignupUserDto;
import com.mikey.gongsoccer.modules.auth.dto.request.VerifyUserDto;
import com.mikey.gongsoccer.modules.auth.dto.response.SignupResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;

public interface AuthService {
    SignupResponse signup(SignupUserDto request);
    UserEntity authenticate(LoginUserDto input);
    void verifyUser(VerifyUserDto input);
    void resendVerificationCode(String email);
    void sendVerificationEmail(UserEntity user);
}