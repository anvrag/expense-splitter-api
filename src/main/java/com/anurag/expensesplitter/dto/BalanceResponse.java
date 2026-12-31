package com.anurag.expensesplitter.dto;

import java.math.BigDecimal;
import java.util.List;

public record BalanceResponse(
        Long groupId,
        String groupName,
        List<MemberBalance> netBalances,
        List<SettlementTransaction> settlements
) {
    public record MemberBalance(Long memberId, String memberName, BigDecimal netBalance) {}
    public record SettlementTransaction(String fromMember, String toMember, BigDecimal amount) {}
}
