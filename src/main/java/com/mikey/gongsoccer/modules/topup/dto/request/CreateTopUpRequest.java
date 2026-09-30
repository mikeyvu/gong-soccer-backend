package com.mikey.gongsoccer.modules.topup.dto.request;

import java.math.BigDecimal;

public record CreateTopUpRequest(BigDecimal amount) {
}
