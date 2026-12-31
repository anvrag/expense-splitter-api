package com.anurag.expensesplitter.dto;

import com.anurag.expensesplitter.model.SplitType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ExpenseResponse(
        Long id,
        String description,
        BigDecimal amount,
        SplitType splitType,
        Long paidByMemberId,
        String paidByName,
        Instant createdAt,
        List<SplitDetail> splits
) {
    public record SplitDetail(Long memberId, String memberName, BigDecimal shareAmount) {}
}
