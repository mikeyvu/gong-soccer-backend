package com.mikey.gongsoccer.modules.game.dto.response;

import com.mikey.gongsoccer.common.dto.PageResponse;

import java.math.BigDecimal;
import java.util.List;

// The usual page fields plus totals over the caller's whole history (not just this page):
// playedCount = games played, without no-shows; totalCharged = fees paid and not refunded, no-shows included
public record GameHistoryResponse(
        List<GameHistoryItem> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long playedCount,
        BigDecimal totalCharged) {

    public static GameHistoryResponse of(PageResponse<GameHistoryItem> page, long playedCount, BigDecimal totalCharged) {
        return new GameHistoryResponse(page.content(), page.page(), page.size(), page.totalElements(),
                page.totalPages(), playedCount, totalCharged);
    }
}
