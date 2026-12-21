package com.autodm.config;

import com.autodm.filter.SessionRevocationFilter;
import com.autodm.filter.AuthRateLimitFilter;
import com.autodm.filter.AuthRateLimitStore;
import com.autodm.filter.InMemoryAuthRateLimitStore;
import com.autodm.filter.JdbcAuthRateLimitStore;
import com.autodm.filter.WebhookPayloadSizeFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${meta.webhook.max-payload-bytes:1048576}")
    private int maxWebhookPayloadBytes;

    @Value("${app.rate-limit.auth.enabled:true}")
    private boolean authRateLimitEnabled;

    @Value("${app.rate-limit.auth.max-requests:20}")
    private int authRateLimitMaxRequests;

    @Value("${app.rate-limit.auth.window-seconds:60}")
    private int authRateLimitWindowSeconds;

    @Value("${app.rate-limit.auth.store:jdbc}")
    private String authRateLimitStoreType;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private DaoAuthenticationProvider passwordAuthentication(
            UserDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        // Only disclose account status after the password has been verified.
        provider.setPreAuthenticationChecks(user -> {});
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration configuration,
            ObjectProvider<UserDetailsService> usersProvider,
            PasswordEncoder encoder
    ) throws Exception {
        UserDetailsService users = usersProvider.getIfAvailable();
        if (users == null) {
            return configuration.getAuthenticationManager();
        }
        return new ProviderManager(passwordAuthentication(users, encoder));
    }

    @Bean
    public AuthRateLimitStore authRateLimitStore(JdbcTemplate jdbcTemplate) {
        if ("memory".equalsIgnoreCase(authRateLimitStoreType)) {
            return new InMemoryAuthRateLimitStore(50_000);
        }
        return new JdbcAuthRateLimitStore(jdbcTemplate);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JdbcTemplate jdbcTemplate,
            AuthRateLimitStore authRateLimitStore,
            AuthenticationManager authenticationManager
    ) throws Exception {
        RequestMatcher apiRequestMatcher = SecurityConfig::isApiRequest;

        http.authenticationManager(authenticationManager);


        http.addFilterBefore(new SessionRevocationFilter(jdbcTemplate), CsrfFilter.class);
        http.addFilterBefore(
                new WebhookPayloadSizeFilter(maxWebhookPayloadBytes),
                CsrfFilter.class
        );


        http.addFilterBefore(
                new AuthRateLimitFilter(
                        authRateLimitEnabled,
                        authRateLimitMaxRequests,
                        authRateLimitWindowSeconds,
                        authRateLimitStore
                ),
                UsernamePasswordAuthenticationFilter.class
        );


        http.csrf(csrf -> csrf
                .ignoringRequestMatchers(request -> {
                    if (!"POST".equals(request.getMethod())) {
                        return false;
                    }
                    String path = resolveApplicationPath(request);
                    return "/api/webhooks/instagram".equals(path)
                            || "/api/meta/deauthorize".equals(path)
                            || "/api/meta/data-deletion".equals(path)
                            || "/api/payments/payu/callback/success".equals(path)
                            || "/api/payments/payu/callback/failure".equals(path)
                            || "/api/payments/payu/webhook".equals(path);
                })
        );


        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/login",
                        "/error",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/api/auth/register",
                        "/api/auth/csrf",
                        "/api/auth/verify-email",
                        "/api/auth/resend-verification",
                        "/api/auth/forgot-password",
                        "/api/auth/reset-password",
                        "/api/account/email/confirm"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/webhooks/instagram").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/plans").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/contact").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/webhooks/instagram").permitAll()
                .requestMatchers(HttpMethod.POST,
                        "/api/payments/payu/callback/success",
                        "/api/payments/payu/callback/failure",
                        "/api/payments/payu/webhook").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/meta/deauthorize", "/api/meta/data-deletion").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/meta/data-deletion/status").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/instagram/oauth/callback").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
        );


        http.exceptionHandling(ex -> ex
                .defaultAuthenticationEntryPointFor(
                        (request, response, authException) ->
                                writeJsonError(response, HttpStatus.UNAUTHORIZED, "Authentication required"),
                        apiRequestMatcher
                )
                .defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        AnyRequestMatcher.INSTANCE
                )
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    if (isApiRequest(request)) {
                        writeJsonError(response, HttpStatus.FORBIDDEN, "Access denied");
                    } else {
                        response.sendError(HttpStatus.FORBIDDEN.value(), "Access denied");
                    }
                })
        );


        http.formLogin(form -> form
                .successHandler((request, response, authentication) -> {
                    if (isApiRequest(request)) {
                        writeJson(
                                response,
                                HttpStatus.OK,
                                "{\"authenticated\":true,\"email\":\""
                                        + escapeJson(authentication.getName()) + "\"}"
                        );
                    } else {
                        response.sendRedirect("/api/instagram/status");
                    }
                })
                .failureHandler((request, response, exception) -> {
                    boolean unverified = exception instanceof DisabledException;
                    boolean suspended = exception instanceof LockedException;
                    if (isApiRequest(request)) {
                        if (suspended) {
                            writeJson(
                                    response,
                                    HttpStatus.FORBIDDEN,
                                    "{\"message\":\"Your account has been suspended. Please contact support.\",\"code\":\"ACCOUNT_SUSPENDED\"}"
                            );
                        } else if (unverified) {
                            writeJson(
                                    response,
                                    HttpStatus.FORBIDDEN,
                                    "{\"message\":\"Please verify your email address before logging in.\",\"code\":\"EMAIL_NOT_VERIFIED\"}"
                            );
                        } else {
                            writeJsonError(response, HttpStatus.UNAUTHORIZED, "Invalid email or password");
                        }
                    } else {
                        if (suspended) {
                            response.sendRedirect("/login?error=suspended");
                        } else {
                            response.sendRedirect(unverified ? "/login?error=unverified" : "/login?error");
                        }
                    }
                })
                .permitAll()
        );


        http.logout(logout -> logout
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> {
                    if (isApiRequest(request)) {
                        writeJson(response, HttpStatus.OK, "{\"message\":\"Logged out successfully\"}");
                    } else {
                        response.sendRedirect("/login");
                    }
                })
        );

        return http.build();
    }

    private static String resolveApplicationPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        if (requestUri == null) {
            return "";
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }

    private static boolean isApiRequest(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        if ("XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
            return true;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && (
                accept.contains(MediaType.APPLICATION_JSON_VALUE)
                        || accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE)
        );
    }

    private static void writeJsonError(
            HttpServletResponse response,
            HttpStatus status,
            String message
    ) throws IOException {
        writeJson(response, status, "{\"message\":\"" + escapeJson(message) + "\"}");
    }

    private static void writeJson(
            HttpServletResponse response,
            HttpStatus status,
            String jsonBody
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getWriter().write(jsonBody);
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }
}
