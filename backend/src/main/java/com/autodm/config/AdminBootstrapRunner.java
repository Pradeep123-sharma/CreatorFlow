package com.autodm.config;

import com.autodm.entity.UserRole;
import com.autodm.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final UserRepository userRepository;
    private final List<String> bootstrapEmails;
    private final boolean requireEmailVerification;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            @Value("${app.admin.bootstrap-emails:}") String bootstrapEmailsCsv,
            @Value("${app.auth.require-email-verification:true}") boolean requireEmailVerification
    ) {
        this.userRepository = userRepository;
        this.bootstrapEmails = parseEmails(bootstrapEmailsCsv);
        this.requireEmailVerification = requireEmailVerification;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (bootstrapEmails.isEmpty()) {
            return;
        }
        for (String email : bootstrapEmails) {
            userRepository.findByEmail(email).ifPresent(user -> {
                if (requireEmailVerification && !user.isEmailVerified()) {
                    log.warn("Bootstrap admin email {} is not verified yet; it will be promoted upon email verification.", email);
                    return;
                }
                if (user.getRole() != UserRole.ADMIN) {
                    user.setRole(UserRole.ADMIN);
                    userRepository.save(user);
                    log.info("Promoted bootstrap admin user {}", email);
                }
            });
        }
    }

    public static List<String> parseEmails(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }
}
