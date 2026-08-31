package com.mikey.gongsoccer.modules.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class MembershipDto {
    private TeamDto team;
    private String role;
}
