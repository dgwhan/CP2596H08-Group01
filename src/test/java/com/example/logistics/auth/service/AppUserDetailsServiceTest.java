package com.example.logistics.auth.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.entities.Role;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppUserDetailsServiceTest {
    @Mock UserAccountRepository users;
    @InjectMocks AppUserDetailsService service;

    private UserAccount account(UserStatus status) {
        Role role = new Role();
        role.setCode("ADMIN");
        UserAccount u = new UserAccount();
        u.setEmail("admin@kargo.vn");
        u.setPasswordHash("$2a$10$hash");
        u.setRole(role);
        u.setStatus(status);
        return u;
    }

    @Test
    void activeUserGetsRoleAndHash() {
        when(users.findByEmailIgnoreCase("admin@kargo.vn"))
                .thenReturn(Optional.of(account(UserStatus.ACTIVE)));

        UserDetails d = service.loadUserByUsername("admin@kargo.vn");

        assertThat(d.getPassword()).isEqualTo("$2a$10$hash");
        assertThat(d.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(d.isAccountNonLocked()).isTrue();
        assertThat(d.isEnabled()).isTrue();
    }

    @Test
    void lockedUserIsLocked() {
        when(users.findByEmailIgnoreCase("admin@kargo.vn"))
                .thenReturn(Optional.of(account(UserStatus.LOCKED)));

        assertThat(service.loadUserByUsername("admin@kargo.vn").isAccountNonLocked()).isFalse();
    }

    @Test
    void disabledUserIsDisabled() {
        when(users.findByEmailIgnoreCase("admin@kargo.vn"))
                .thenReturn(Optional.of(account(UserStatus.DISABLED)));

        assertThat(service.loadUserByUsername("admin@kargo.vn").isEnabled()).isFalse();
    }

    @Test
    void unverifiedEmailIsDisabled() {
        UserAccount u = account(UserStatus.ACTIVE);
        u.setEmailVerifiedAt(null);
        when(users.findByEmailIgnoreCase("admin@kargo.vn")).thenReturn(Optional.of(u));

        assertThat(service.loadUserByUsername("admin@kargo.vn").isEnabled()).isFalse();
    }

    @Test
    void temporaryPasswordGivesNoRealRole() {
        UserAccount u = account(UserStatus.ACTIVE);
        u.setMustChangePassword(true);
        when(users.findByEmailIgnoreCase("admin@kargo.vn")).thenReturn(Optional.of(u));

        assertThat(service.loadUserByUsername("admin@kargo.vn").getAuthorities())
                .extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_PASSWORD_CHANGE");
    }

    @Test
    void unknownEmailThrows() {
        when(users.findByEmailIgnoreCase("x@y.z")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("x@y.z"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void bcryptHashesWithSalt() {
        PasswordEncoder enc = new BCryptPasswordEncoder();
        String h1 = enc.encode("Admin@123"), h2 = enc.encode("Admin@123");
        assertThat(h1).isNotEqualTo(h2).startsWith("$2a$"); // mỗi lần băm một salt khác
        assertThat(enc.matches("Admin@123", h1)).isTrue();
        assertThat(enc.matches("sai", h1)).isFalse();
    }
}
