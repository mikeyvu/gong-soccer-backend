package com.mikey.gongsoccer.modules.team.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class TeamPlayerResponse {
    private Long userId;
    private String email;
    private String fullName;
    private String avatarUrl;
    private BigDecimal balance;
    // "CAPTAIN" or "PLAYER": the role in this team
    private String role;
}
