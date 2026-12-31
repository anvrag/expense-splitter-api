package com.anurag.expensesplitter.dto;

import jakarta.validation.constraints.NotBlank;

public record AddMemberRequest(
        @NotBlank(message = "member name is required")
        String name
) {}
