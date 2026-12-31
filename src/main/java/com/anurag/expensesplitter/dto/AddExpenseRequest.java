package com.anurag.expensesplitter.dto;

import com.anurag.expensesplitter.model.SplitType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public record AddExpenseRequest(
        @NotBlank(message = "description is required")
        String description,

        @NotNull(message = "paidByMemberId is required")
        Long paidByMemberId,

        @NotNull(message = "amount is required")
        @Positive(message = "amount must be greater than 0")
        BigDecimal amount,

        @NotNull(message = "splitType is required (EQUAL or EXACT)")
        SplitType splitType,

        @Valid
        List<ExactSplitItem> exactSplits
) {
    public record ExactSplitItem(
            @NotNull(message = "memberId is required")
            Long memberId,

            @NotNull(message = "shareAmount is required")
            @Positive(message = "shareAmount must be greater than 0")
            BigDecimal shareAmount
    ) {}
}
