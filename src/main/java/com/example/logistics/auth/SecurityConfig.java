package com.example.logistics.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        // "/login" ở đây để mọi query (vd ?verified) đều mở, formLogin().permitAll() chỉ mở ?error và ?logout
                        .requestMatchers("/", "/tracking", "/error", "/login", "/register", "/register/**",
                                "/css/**", "/js/**", "/img/**", "/video/**", "/vendor/**",
                                "/accountant/styles/**", "/accountant/scripts/**").permitAll()
                        .requestMatchers("/sender/**", "/orders/**", "/change-requests/**", "/complaints/**")
                        .hasRole("SENDER")
                        .requestMatchers("/api/v1/sender/**").hasRole("SENDER")
                        .requestMatchers("/api/v1/dispatcher/**").hasRole("DISPATCHER")
                        .requestMatchers("/dispatch/**", "/trips/**", "/incidents/**", "/scan/**",
                                "/staff/**", "/vehicles/**", "/schedules/**")
                        .hasRole("DISPATCHER")
                        .requestMatchers("/my/**").hasAnyRole("DRIVER", "DELIVERYPERSON")
                        .requestMatchers("/finance/**", "/price-table-list/**", "/cod/**", "/accountant/cod/**", "/receivables/**",
                                "/payroll/**", "/bank-verifications/**")
                        .hasRole("ACCOUNTANT")
                        .requestMatchers("/admin/**", "/hubs/**", "/contracts/**", "/users/**").hasRole("ADMIN")
                        .anyRequest().authenticated())   // /home, /profile... chỉ cần đăng nhập
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler((req, res, auth) -> {
                        // mỗi user chỉ có một role (user_account.role_id)
                        String role = auth.getAuthorities().iterator().next().getAuthority();
                        res.sendRedirect(req.getContextPath() + switch (role) {
                                case "ROLE_ADMIN" -> "/admin";
                                case "ROLE_SENDER" -> "/sender";
                                case "ROLE_DISPATCHER" -> "/dispatch";
                                case "ROLE_ACCOUNTANT" -> "/finance";
                                //sua dong de test thu
                             //   case "ROLE_DRIVER", "ROLE_DELIVERYPERSON" -> "/my/trips";
                             case "ROLE_DRIVER", "ROLE_DELIVERYPERSON" -> "/my/leave-requests";
                                case "ROLE_PASSWORD_CHANGE" -> "/password/change";
                                default -> "/home";
                        });
                        })
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout").permitAll())
                .build();
    }
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
