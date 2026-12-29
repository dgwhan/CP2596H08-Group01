package com.example.logistics.accountant.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.UserAccount;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PayrollAccessGuard {
    private final UserAccountRepository users;

    public UserAccount requireAccountant(String loginEmail) {
        UserAccount actor = users.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new PayrollException("ACTOR_NOT_FOUND", "Could not identify the signed-in user."));
        if (actor.getRole() == null || !"ACCOUNTANT".equals(actor.getRole().getCode())) {
            throw new PayrollException("ACCOUNTANT_REQUIRED", "Only an Accountant can manage payroll.");
        }
        return actor;
    }
}
