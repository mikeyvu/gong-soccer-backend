package com.mikey.gongsoccer.modules.team.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

// One member's details. Phone and date of birth are only here, never in the member list.
@Data
@AllArgsConstructor
public class TeamMemberResponse {
    private Long userId;
    private String email;
    private String fullName;
    private String phone;
    private LocalDate dateOfBirth;
    private String avatarUrl;
    private BigDecimal balance;
    // Pending game fees: already taken from the balance, not final yet
    private BigDecimal heldAmount;
    // "CAPTAIN" or "PLAYER": the role in this team
    private String role;
}
