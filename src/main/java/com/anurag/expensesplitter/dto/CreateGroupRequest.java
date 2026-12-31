package com.anurag.expensesplitter.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateGroupRequest(
        @NotBlank(message = "group name is required")
        String name
) {}
