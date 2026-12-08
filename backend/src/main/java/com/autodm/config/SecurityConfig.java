package com.autodm.config;

import com.autodm.filter.AuthRateLimitFilter;
import com.autodm.filter.AuthRateLimitStore;
import com.autodm.filter.InMemoryAuthRateLimitStore;
import com.autodm.filter.JdbcAuthRateLimitStore;
import com.autodm.service.InMemoryOAuthStateStore;
import com.autodm.service.JdbcOAuthStateStore;
import com.autodm.service.OAuthStateStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${app.rate-limit.auth.enabled:true}")
    private boolean authRateLimitEnabled;

    @Value("${app.rate-limit.auth.max-requests:20}")
    private int authRateLimitMaxRequests;

    @Value("${app.rate-limit.auth.window-seconds:60}")
    private int authRateLimitWindowSeconds;

    @Value("${app.rate-limit.auth.store:jdbc}")
    private String authRateLimitStoreType;

    @Value("${app.oauth.state.store:jdbc}")
    private String oauthStateStoreType;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthRateLimitStore authRateLimitStore(JdbcTemplate jdbcTemplate) {
        if ("memory".equalsIgnoreCase(authRateLimitStoreType)) {
            return new InMemoryAuthRateLimitStore(50_000);
        }
        return new JdbcAuthRateLimitStore(jdbcTemplate);
    }

    @Bean
    public OAuthStateStore oauthStateStore(JdbcTemplate jdbcTemplate) {
        if ("memory".equalsIgnoreCase(oauthStateStoreType)) {
            return new InMemoryOAuthStateStore();
        }
        return new JdbcOAuthStateStore(jdbcTemplate);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthRateLimitStore authRateLimitStore
    ) throws Exception {
        RequestMatcher apiRequestMatcher = SecurityConfig::isApiRequest;


        http.addFilterBefore(
                new AuthRateLimitFilter(
                        authRateLimitEnabled,
                        authRateLimitMaxRequests,
                        authRateLimitWindowSeconds,
                        authRateLimitStore
                ),
                UsernamePasswordAuthenticationFilter.class
        );


        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/login",
                        "/error",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/api/auth/login",
                        "/api/auth/register",
                        "/api/auth/csrf"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/instagram/oauth/callback").permitAll()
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
        );


        http.formLogin(form -> form
                .loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, authentication) -> {
                    if (isApiRequest(request)) {
                        writeJson(
                                response,
                                HttpStatus.OK,
                                "{\"authenticated\":true,\"email\":\""
                                        + escapeJson(authentication.getName()) + "\"}"
                        );
                    } else {
                        response.sendRedirect("/dashboard");
                    }
                })
                .failureHandler((request, response, exception) -> {
                    if (isApiRequest(request)) {
                        writeJsonError(response, HttpStatus.UNAUTHORIZED, "Invalid email or password");
                    } else {
                        response.sendRedirect("/login?error");
                    }
                })
                .permitAll()
        );


        http.logout(logout -> logout
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID", "SESSION")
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

    private static boolean isApiRequest(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        if ("XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
            return true;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE);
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
