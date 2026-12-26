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
    // Pending game fees: already taken from the balance, not final yet
    private BigDecimal heldAmount;
    // "CAPTAIN" or "PLAYER": the role in this team
    private String role;
}
