package com.autodm.service;

import com.autodm.entity.UserRole;
import com.autodm.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final boolean requireEmailVerification;

    public CustomUserDetailsService(UserRepository userRepository) {
        this(userRepository, true);
    }

    @Autowired
    public CustomUserDetailsService(
            UserRepository userRepository,
            @Value("${app.auth.require-email-verification:true}") boolean requireEmailVerification
    ) {
        this.userRepository = userRepository;
        this.requireEmailVerification = requireEmailVerification;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        var user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        UserRole role = user.getRole() != null ? user.getRole() : UserRole.USER;
        return User.builder()
                .username(user.getEmail())
                .password(user.getPasswordHash())
                .disabled(requireEmailVerification && !user.isEmailVerified())
                .accountLocked(user.isSuspended())
                .roles(role.name())
                .build();
    }
}
