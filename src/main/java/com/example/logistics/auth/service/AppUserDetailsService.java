package com.example.logistics.auth.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AppUserDetailsService implements UserDetailsService {
    private final UserAccountRepository users;

    @Override
    public UserDetails loadUserByUsername(String email) {
        UserAccount u = users.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new UsernameNotFoundException(email));
        return User.withUsername(u.getEmail())
                .password(u.getPasswordHash())
                // chưa đổi mật khẩu tạm thì chưa cấp role thật
                .roles(u.isMustChangePassword() ? "PASSWORD_CHANGE" : u.getRole().getCode())
                .accountLocked(u.getStatus() == UserStatus.LOCKED)
                .disabled(u.getStatus() == UserStatus.DISABLED || u.getEmailVerifiedAt() == null)
                .build();
    }
}
