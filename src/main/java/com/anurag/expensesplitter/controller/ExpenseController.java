package com.anurag.expensesplitter.controller;

import com.anurag.expensesplitter.dto.*;
import com.anurag.expensesplitter.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/groups")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping
    public ResponseEntity<GroupResponse> createGroup(@Valid @RequestBody CreateGroupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createGroup(request));
    }

    @GetMapping("/{groupId}")
    public ResponseEntity<GroupResponse> getGroup(@PathVariable Long groupId) {
        return ResponseEntity.ok(expenseService.getGroup(groupId));
    }

    @PostMapping("/{groupId}/members")
    public ResponseEntity<GroupResponse> addMember(
            @PathVariable Long groupId,
            @Valid @RequestBody AddMemberRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.addMember(groupId, request));
    }

    @PostMapping("/{groupId}/expenses")
    public ResponseEntity<ExpenseResponse> addExpense(
            @PathVariable Long groupId,
            @Valid @RequestBody AddExpenseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.addExpense(groupId, request));
    }

    @GetMapping("/{groupId}/expenses")
    public ResponseEntity<List<ExpenseResponse>> listExpenses(@PathVariable Long groupId) {
        return ResponseEntity.ok(expenseService.listExpenses(groupId));
    }

    @GetMapping("/{groupId}/balances")
    public ResponseEntity<BalanceResponse> getBalances(@PathVariable Long groupId) {
        return ResponseEntity.ok(expenseService.calculateBalances(groupId));
    }
}
