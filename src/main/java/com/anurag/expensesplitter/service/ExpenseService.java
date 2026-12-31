package com.anurag.expensesplitter.service;

import com.anurag.expensesplitter.dto.*;
import com.anurag.expensesplitter.exception.ResourceNotFoundException;
import com.anurag.expensesplitter.model.*;
import com.anurag.expensesplitter.repository.ExpenseGroupRepository;
import com.anurag.expensesplitter.repository.ExpenseRepository;
import com.anurag.expensesplitter.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Core business logic for Expense Splitter API.
 * Uses HashMap<Long, BigDecimal> to compute net balances (+ owed money, - owes money)
 * and a greedy algorithm to minimize the number of settlement transactions.
 */
@Service
public class ExpenseService {

    private final ExpenseGroupRepository groupRepository;
    private final MemberRepository memberRepository;
    private final ExpenseRepository expenseRepository;

    public ExpenseService(
            ExpenseGroupRepository groupRepository,
            MemberRepository memberRepository,
            ExpenseRepository expenseRepository
    ) {
        this.groupRepository = groupRepository;
        this.memberRepository = memberRepository;
        this.expenseRepository = expenseRepository;
    }

    @Transactional
    public GroupResponse createGroup(CreateGroupRequest request) {
        ExpenseGroup group = new ExpenseGroup();
        group.setName(request.name().trim());
        ExpenseGroup saved = groupRepository.save(group);
        return toGroupResponse(saved);
    }

    @Transactional
    public GroupResponse addMember(Long groupId, AddMemberRequest request) {
        ExpenseGroup group = findGroupOrThrow(groupId);
        Member member = new Member();
        member.setName(request.name().trim());
        member.setGroup(group);
        memberRepository.save(member);
        group.getMembers().add(member);
        return toGroupResponse(group);
    }

    @Transactional(readOnly = true)
    public GroupResponse getGroup(Long groupId) {
        return toGroupResponse(findGroupOrThrow(groupId));
    }

    @Transactional
    public ExpenseResponse addExpense(Long groupId, AddExpenseRequest request) {
        ExpenseGroup group = findGroupOrThrow(groupId);
        List<Member> members = memberRepository.findByGroupId(groupId);
        if (members.isEmpty()) {
            throw new IllegalArgumentException("Cannot add expense to a group with no members");
        }

        Map<Long, Member> memberById = new HashMap<>();
        for (Member m : members) {
            memberById.put(m.getId(), m);
        }

        Member paidBy = memberById.get(request.paidByMemberId());
        if (paidBy == null) {
            throw new IllegalArgumentException("paidByMemberId " + request.paidByMemberId() + " does not belong to group " + groupId);
        }

        Expense expense = new Expense();
        expense.setGroup(group);
        expense.setPaidBy(paidBy);
        expense.setDescription(request.description().trim());
        expense.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        expense.setSplitType(request.splitType());

        List<ExpenseSplit> splits = buildSplits(expense, members, memberById, request);
        expense.setSplits(splits);

        Expense saved = expenseRepository.save(expense);
        return toExpenseResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> listExpenses(Long groupId) {
        findGroupOrThrow(groupId);
        return expenseRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::toExpenseResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public BalanceResponse calculateBalances(Long groupId) {
        ExpenseGroup group = findGroupOrThrow(groupId);
        List<Member> members = memberRepository.findByGroupId(groupId);
        List<Expense> expenses = expenseRepository.findByGroupIdOrderByCreatedAtDesc(groupId);

        // Net balance per member: + means they should RECEIVE money, - means they OWE money
        Map<Long, BigDecimal> balanceById = new HashMap<>();
        Map<Long, String> nameById = new HashMap<>();
        for (Member m : members) {
            balanceById.put(m.getId(), BigDecimal.ZERO);
            nameById.put(m.getId(), m.getName());
        }

        for (Expense expense : expenses) {
            Long payerId = expense.getPaidBy().getId();
            balanceById.merge(payerId, expense.getAmount(), BigDecimal::add);

            for (ExpenseSplit split : expense.getSplits()) {
                Long memberId = split.getMember().getId();
                balanceById.merge(memberId, split.getShareAmount().negate(), BigDecimal::add);
            }
        }

        List<BalanceResponse.MemberBalance> netBalances = members.stream()
                .map(m -> new BalanceResponse.MemberBalance(
                        m.getId(),
                        m.getName(),
                        balanceById.get(m.getId()).setScale(2, RoundingMode.HALF_UP)
                ))
                .toList();

        List<BalanceResponse.SettlementTransaction> settlements = simplifyDebts(balanceById, nameById);

        return new BalanceResponse(group.getId(), group.getName(), netBalances, settlements);
    }

    private List<ExpenseSplit> buildSplits(
            Expense expense,
            List<Member> members,
            Map<Long, Member> memberById,
            AddExpenseRequest request
    ) {
        List<ExpenseSplit> splits = new ArrayList<>();
        BigDecimal total = expense.getAmount();

        if (request.splitType() == SplitType.EQUAL) {
            int count = members.size();
            BigDecimal baseShare = total.divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
            BigDecimal remainder = total.subtract(baseShare.multiply(BigDecimal.valueOf(count)));

            for (int i = 0; i < count; i++) {
                BigDecimal share = baseShare;
                // Add any leftover paisa/cents to the first member so total matches exactly
                if (i == 0) {
                    share = share.add(remainder);
                }
                ExpenseSplit split = new ExpenseSplit();
                split.setExpense(expense);
                split.setMember(members.get(i));
                split.setShareAmount(share);
                splits.add(split);
            }
            return splits;
        }

        // EXACT split validation
        if (request.exactSplits() == null || request.exactSplits().isEmpty()) {
            throw new IllegalArgumentException("exactSplits must be provided when splitType is EXACT");
        }

        BigDecimal sum = BigDecimal.ZERO;
        for (AddExpenseRequest.ExactSplitItem item : request.exactSplits()) {
            Member member = memberById.get(item.memberId());
            if (member == null) {
                throw new IllegalArgumentException("memberId " + item.memberId() + " does not belong to this group");
            }
            BigDecimal share = item.shareAmount().setScale(2, RoundingMode.HALF_UP);
            sum = sum.add(share);

            ExpenseSplit split = new ExpenseSplit();
            split.setExpense(expense);
            split.setMember(member);
            split.setShareAmount(share);
            splits.add(split);
        }

        if (sum.compareTo(total) != 0) {
            throw new IllegalArgumentException("Sum of exactSplits (" + sum + ") must equal total amount (" + total + ")");
        }
        return splits;
    }

    /**
     * Greedy settlement algorithm: matches largest debtor with largest creditor until all balances are 0.
     */
    private List<BalanceResponse.SettlementTransaction> simplifyDebts(
            Map<Long, BigDecimal> balanceById,
            Map<Long, String> nameById
    ) {
        record Entry(String name, BigDecimal amount) {}

        PriorityQueue<Entry> creditors = new PriorityQueue<>((a, b) -> b.amount.compareTo(a.amount));
        PriorityQueue<Entry> debtors = new PriorityQueue<>((a, b) -> b.amount.compareTo(a.amount));

        for (Map.Entry<Long, BigDecimal> e : balanceById.entrySet()) {
            BigDecimal bal = e.getValue().setScale(2, RoundingMode.HALF_UP);
            String name = nameById.get(e.getKey());
            if (bal.compareTo(BigDecimal.ZERO) > 0) {
                creditors.offer(new Entry(name, bal));
            } else if (bal.compareTo(BigDecimal.ZERO) < 0) {
                debtors.offer(new Entry(name, bal.negate()));
            }
        }

        List<BalanceResponse.SettlementTransaction> transactions = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            Entry creditor = creditors.poll();
            Entry debtor = debtors.poll();

            BigDecimal transfer = creditor.amount.min(debtor.amount);
            transactions.add(new BalanceResponse.SettlementTransaction(debtor.name, creditor.name, transfer));

            BigDecimal remainingCredit = creditor.amount.subtract(transfer);
            BigDecimal remainingDebt = debtor.amount.subtract(transfer);

            if (remainingCredit.compareTo(BigDecimal.ZERO) > 0) {
                creditors.offer(new Entry(creditor.name, remainingCredit));
            }
            if (remainingDebt.compareTo(BigDecimal.ZERO) > 0) {
                debtors.offer(new Entry(debtor.name, remainingDebt));
            }
        }
        return transactions;
    }

    private ExpenseGroup findGroupOrThrow(Long groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found with id: " + groupId));
    }

    private GroupResponse toGroupResponse(ExpenseGroup group) {
        List<GroupResponse.MemberSummary> members = group.getMembers().stream()
                .map(m -> new GroupResponse.MemberSummary(m.getId(), m.getName()))
                .toList();
        return new GroupResponse(group.getId(), group.getName(), group.getCreatedAt(), members);
    }

    private ExpenseResponse toExpenseResponse(Expense expense) {
        List<ExpenseResponse.SplitDetail> splitDetails = expense.getSplits().stream()
                .map(s -> new ExpenseResponse.SplitDetail(
                        s.getMember().getId(),
                        s.getMember().getName(),
                        s.getShareAmount()
                ))
                .toList();

        return new ExpenseResponse(
                expense.getId(),
                expense.getDescription(),
                expense.getAmount(),
                expense.getSplitType(),
                expense.getPaidBy().getId(),
                expense.getPaidBy().getName(),
                expense.getCreatedAt(),
                splitDetails
        );
    }
}
