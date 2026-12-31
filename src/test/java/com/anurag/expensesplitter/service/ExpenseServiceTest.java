package com.anurag.expensesplitter.service;

import com.anurag.expensesplitter.dto.AddExpenseRequest;
import com.anurag.expensesplitter.dto.BalanceResponse;
import com.anurag.expensesplitter.dto.ExpenseResponse;
import com.anurag.expensesplitter.exception.ResourceNotFoundException;
import com.anurag.expensesplitter.model.*;
import com.anurag.expensesplitter.repository.ExpenseGroupRepository;
import com.anurag.expensesplitter.repository.ExpenseRepository;
import com.anurag.expensesplitter.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock
    private ExpenseGroupRepository groupRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @InjectMocks
    private ExpenseService expenseService;

    private ExpenseGroup createGroup(Long id, String name) {
        ExpenseGroup group = new ExpenseGroup();
        group.setId(id);
        group.setName(name);
        return group;
    }

    private Member createMember(Long id, String name, ExpenseGroup group) {
        Member m = new Member();
        m.setId(id);
        m.setName(name);
        m.setGroup(group);
        return m;
    }

    @Test
    void addExpense_equalSplit_handlesRemainderPaisaAccurately() {
        ExpenseGroup group = createGroup(1L, "Gym Buddies");
        Member alice = createMember(1L, "Alice", group);
        Member bob = createMember(2L, "Bob", group);
        Member carol = createMember(3L, "Carol", group);

        when(groupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(memberRepository.findByGroupId(1L)).thenReturn(List.of(alice, bob, carol));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        AddExpenseRequest request = new AddExpenseRequest(
                "Creatine Jar",
                1L,
                new BigDecimal("100.00"),
                SplitType.EQUAL,
                null
        );

        ExpenseResponse response = expenseService.addExpense(1L, request);

        assertEquals(3, response.splits().size());
        assertEquals(new BigDecimal("33.34"), response.splits().get(0).shareAmount());
        assertEquals(new BigDecimal("33.33"), response.splits().get(1).shareAmount());
        assertEquals(new BigDecimal("33.33"), response.splits().get(2).shareAmount());
    }

    @Test
    void addExpense_exactSplitMismatch_throwsIllegalArgumentException() {
        ExpenseGroup group = createGroup(1L, "Trip");
        Member alice = createMember(1L, "Alice", group);
        Member bob = createMember(2L, "Bob", group);

        when(groupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(memberRepository.findByGroupId(1L)).thenReturn(List.of(alice, bob));

        AddExpenseRequest badRequest = new AddExpenseRequest(
                "Dinner",
                1L,
                new BigDecimal("500.00"),
                SplitType.EXACT,
                List.of(
                        new AddExpenseRequest.ExactSplitItem(1L, new BigDecimal("200.00")),
                        new AddExpenseRequest.ExactSplitItem(2L, new BigDecimal("250.00"))
                )
        );

        assertThrows(IllegalArgumentException.class, () -> expenseService.addExpense(1L, badRequest));
    }

    @Test
    void calculateBalances_producesNetBalancesAndMinimalSettlements() {
        ExpenseGroup group = createGroup(1L, "Flatmates");
        Member alice = createMember(1L, "Alice", group);
        Member bob = createMember(2L, "Bob", group);
        Member carol = createMember(3L, "Carol", group);

        Expense expense = new Expense();
        expense.setId(10L);
        expense.setGroup(group);
        expense.setPaidBy(alice);
        expense.setAmount(new BigDecimal("900.00"));
        expense.setSplitType(SplitType.EQUAL);

        ExpenseSplit s1 = new ExpenseSplit(); s1.setExpense(expense); s1.setMember(alice); s1.setShareAmount(new BigDecimal("300.00"));
        ExpenseSplit s2 = new ExpenseSplit(); s2.setExpense(expense); s2.setMember(bob); s2.setShareAmount(new BigDecimal("300.00"));
        ExpenseSplit s3 = new ExpenseSplit(); s3.setExpense(expense); s3.setMember(carol); s3.setShareAmount(new BigDecimal("300.00"));
        expense.setSplits(List.of(s1, s2, s3));

        when(groupRepository.findById(1L)).thenReturn(Optional.of(group));
        when(memberRepository.findByGroupId(1L)).thenReturn(List.of(alice, bob, carol));
        when(expenseRepository.findByGroupIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(expense));

        BalanceResponse result = expenseService.calculateBalances(1L);

        assertEquals(new BigDecimal("600.00"), result.netBalances().get(0).netBalance());
        assertEquals(new BigDecimal("-300.00"), result.netBalances().get(1).netBalance());
        assertEquals(new BigDecimal("-300.00"), result.netBalances().get(2).netBalance());
        assertEquals(2, result.settlements().size());
        assertTrue(result.settlements().stream().allMatch(t ->
                "Alice".equals(t.toMember()) && t.amount().compareTo(new BigDecimal("300.00")) == 0
        ));
    }

    @Test
    void getGroup_whenMissing_throwsResourceNotFoundException() {
        when(groupRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> expenseService.getGroup(99L));
    }
}
