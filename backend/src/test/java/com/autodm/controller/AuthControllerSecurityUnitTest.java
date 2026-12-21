package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.repository.UserRepository;
import com.autodm.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100",
        "app.frontend-url="
})
class AuthControllerSecurityUnitTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void shouldRegisterAndResolveTrustedNgrokOrigin() throws Exception {
        when(authService.register(any(), eq("https://demo.ngrok-free.dev")))
                .thenReturn(new AuthService.RegisterResult(true, true));

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .header("Origin", "https://demo.ngrok-free.dev")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "creator@example.com", "password": "StrongPassword123!"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationRequired").value(true))
                .andExpect(jsonPath("$.emailSent").value(false));

        verify(authService).register(any(), eq("https://demo.ngrok-free.dev"));
    }

    @Test
    void shouldIgnoreUntrustedOriginHeaderOnForgotPassword() throws Exception {
        when(authService.requestPasswordReset(eq("creator@example.com"), any()))
                .thenReturn(true);

        mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .header("Origin", "https://evil.example.org")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "creator@example.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isNotEmpty());

        verify(authService).requestPasswordReset(eq("creator@example.com"), eq("http://localhost"));
    }

    @Test
    void shouldVerifyEmailAndResetPasswordWithoutAuthentication() throws Exception {
        when(authService.verifyEmail("tok_123"))
                .thenReturn(new AuthService.VerifyEmailResult(true, "Email verified successfully. You can now log in."));

        mockMvc.perform(post("/api/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": "tok_123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": "reset_123", "password": "NewStrongPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password reset successfully. You can now log in."));

        verify(authService).resetPassword("reset_123", "NewStrongPassword123!");
    }

    @Test
    void wrongPasswordDoesNotDiscloseAccountStatus() throws Exception {
        for (boolean locked : new boolean[]{true, false}) {
            when(userDetailsService.loadUserByUsername("creator@example.com"))
                    .thenReturn(User.withUsername("creator@example.com").roles("USER")
                            .password(passwordEncoder.encode("StrongPassword123!"))
                            .accountLocked(locked).disabled(!locked).build());
            mockMvc.perform(post("/login").with(csrf()).accept(MediaType.APPLICATION_JSON)
                            .param("username", "creator@example.com").param("password", "wrong"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password"))
                    .andExpect(jsonPath("$.code").doesNotExist());
        }
    }

    @Test
    void shouldReturn403EmailNotVerifiedWhenDisabledUserLogsIn() throws Exception {
        when(userDetailsService.loadUserByUsername("creator@example.com"))
                .thenReturn(User.builder()
                        .username("creator@example.com")
                        .password(passwordEncoder.encode("StrongPassword123!"))
                        .disabled(true)
                        .roles("USER")
                        .build());

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .accept(MediaType.APPLICATION_JSON)
                        .param("username", "creator@example.com")
                        .param("password", "StrongPassword123!"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.message").value("Please verify your email address before logging in."));
    }
}
