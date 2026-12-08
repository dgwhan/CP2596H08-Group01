package com.example.logistics.sender.service;

import com.example.logistics.auth.repository.RoleRepository;
import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.constant.RoleConstant;
import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.ContractStatus;
import com.example.logistics.sender.repository.SenderAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class SenderProvisioningService {
    private final SenderAccountRepository senders;
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher events;

    /** Điểm nối với ADM-2: gọi ngay sau khi chuyển hợp đồng sang ACTIVE, trong cùng giao dịch. */
    @Transactional
    public void provision(Contract contract) {
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new IllegalStateException("The contract is not active.");
        }
        Customer customer = contract.getCustomer();
        // khách đã có tài khoản (gia hạn) thì chỉ trỏ sang hợp đồng mới
        senders.findByCustomerId(customer.getId()).ifPresentOrElse(
                sender -> sender.setContract(contract),
                () -> createAccount(customer, contract));
    }

    private void createAccount(Customer customer, Contract contract) {
        String email = Forms.email(customer.getEmail());
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new IllegalStateException("The customer email already belongs to another account.");
        }
        byte[] random = new byte[9];
        new SecureRandom().nextBytes(random);
        String tempPassword = Base64.getUrlEncoder().encodeToString(random);

        UserAccount user = new UserAccount();
        user.setRole(roles.findByCode(RoleConstant.Sender).orElseThrow());
        user.setCustomer(customer);
        user.setEmail(email);
        user.setPhone(customer.getPhone());
        user.setPasswordHash(encoder.encode(tempPassword));
        user.setMustChangePassword(true);
        users.save(user);

        SenderAccount sender = new SenderAccount();
        sender.setCustomer(customer);
        sender.setContract(contract);
        sender.setCode("SND" + customer.getId());
        sender.setDisplayName(customer.getName());
        sender.setPhone(customer.getPhone());
        senders.save(sender);

        events.publishEvent(new SenderCreated(email, tempPassword));
    }
}
