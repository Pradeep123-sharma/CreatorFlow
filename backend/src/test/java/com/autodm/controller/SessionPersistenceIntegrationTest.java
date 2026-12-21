package com.autodm.controller;

import com.autodm.AutoDmApplication;
import com.autodm.TestDatabaseGuard;
import com.autodm.entity.User;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SessionPersistenceIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void verifyTestDb() throws SQLException {
        TestDatabaseGuard.assertTestDatabase(dataSource);
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    @Test
    void loginSetsPersistentJsessionIdCookieThatSurvivesNewClientSessionAndClearsOnLogout() throws Exception {
        String email = "session-persist-" + UUID.randomUUID() + "@example.com";
        String password = "StrongPassword123!";
        User user = userRepository.saveAndFlush(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .emailVerified(true)
                .build());

        try {
            CookieManager initialCookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
            HttpClient initialClient = HttpClient.newBuilder().cookieHandler(initialCookies).build();

            HttpResponse<String> csrfRes = initialClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/api/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, csrfRes.statusCode());
            JsonNode csrfJson = objectMapper.readTree(csrfRes.body());
            String csrfToken = csrfJson.get("token").asText();
            String csrfParam = csrfJson.get("parameterName").asText();

            String form = "username=" + URLEncoder.encode(email, StandardCharsets.UTF_8)
                    + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)
                    + "&" + URLEncoder.encode(csrfParam, StandardCharsets.UTF_8)
                    + "=" + URLEncoder.encode(csrfToken, StandardCharsets.UTF_8);

            HttpResponse<String> loginRes = initialClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/login"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Accept", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(form))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, loginRes.statusCode());

            List<String> setCookies = loginRes.headers().allValues("Set-Cookie");
            String jsessionCookie = setCookies.stream()
                    .filter(c -> c.startsWith("JSESSIONID="))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Expected JSESSIONID Set-Cookie on login, got: " + setCookies));

            assertTrue(jsessionCookie.contains("Max-Age=604800"),
                    "Expected persistent Max-Age=604800 on JSESSIONID cookie, got: " + jsessionCookie);
            assertTrue(jsessionCookie.contains("HttpOnly"),
                    "Expected HttpOnly on JSESSIONID cookie, got: " + jsessionCookie);
            assertTrue(jsessionCookie.contains("SameSite=Lax"),
                    "Expected SameSite=Lax on JSESSIONID cookie, got: " + jsessionCookie);

            String cookiePair = jsessionCookie.split(";", 2)[0];

            // Simulate a reopened tab / new client sending only the persisted JSESSIONID cookie
            HttpClient reopenedTabClient = HttpClient.newBuilder().build();
            HttpResponse<String> meRes = reopenedTabClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/api/auth/me"))
                            .header("Accept", "application/json")
                            .header("Cookie", cookiePair)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, meRes.statusCode());
            JsonNode meJson = objectMapper.readTree(meRes.body());
            assertEquals(email, meJson.get("email").asText());

            // Logout must still invalidate the session and expire JSESSIONID
            HttpResponse<String> logoutCsrfRes = reopenedTabClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/api/auth/csrf"))
                            .header("Accept", "application/json")
                            .header("Cookie", cookiePair)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, logoutCsrfRes.statusCode());
            JsonNode logoutCsrfJson = objectMapper.readTree(logoutCsrfRes.body());

            HttpResponse<String> logoutRes = reopenedTabClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/logout"))
                            .header("Accept", "application/json")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .header(logoutCsrfJson.get("headerName").asText(), logoutCsrfJson.get("token").asText())
                            .header("Cookie", cookiePair)
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(200, logoutRes.statusCode());

            List<String> logoutCookies = logoutRes.headers().allValues("Set-Cookie");
            boolean expiredOnLogout = logoutCookies.stream()
                    .anyMatch(c -> c.startsWith("JSESSIONID=")
                            && (c.contains("Max-Age=0") || c.contains("Expires=Thu, 01 Jan 1970") || c.startsWith("JSESSIONID=;")));
            assertTrue(expiredOnLogout, "Expected JSESSIONID deletion cookie on logout, got: " + logoutCookies);

            HttpResponse<String> afterLogoutMe = reopenedTabClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl() + "/api/auth/me"))
                            .header("Accept", "application/json")
                            .header("Cookie", cookiePair)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertEquals(401, afterLogoutMe.statusCode());
        } finally {
            userRepository.deleteById(user.getId());
        }
    }

    @Test
    void sessionPersistsInMysqlAcrossRealBackendRestart() throws Exception {
        String email = "session-restart-" + UUID.randomUUID() + "@example.com";
        String password = "StrongPassword123!";
        User user = userRepository.saveAndFlush(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .emailVerified(true)
                .build());

        try {
            String cookiePair;
            try (ConfigurableApplicationContext server1 = SpringApplication.run(
                    AutoDmApplication.class,
                    "--spring.profiles.active=test",
                    "--server.port=0"
            )) {
                int port1 = server1.getEnvironment().getProperty("local.server.port", Integer.class);
                String url1 = "http://localhost:" + port1;
                CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
                HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

                HttpResponse<String> csrfRes = client.send(
                        HttpRequest.newBuilder(URI.create(url1 + "/api/auth/csrf")).GET().build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                JsonNode csrfJson = objectMapper.readTree(csrfRes.body());
                String form = "username=" + URLEncoder.encode(email, StandardCharsets.UTF_8)
                        + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)
                        + "&" + URLEncoder.encode(csrfJson.get("parameterName").asText(), StandardCharsets.UTF_8)
                        + "=" + URLEncoder.encode(csrfJson.get("token").asText(), StandardCharsets.UTF_8);

                HttpResponse<String> loginRes = client.send(
                        HttpRequest.newBuilder(URI.create(url1 + "/login"))
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .header("Accept", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(form))
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(200, loginRes.statusCode());
                cookiePair = loginRes.headers().allValues("Set-Cookie").stream()
                        .filter(c -> c.startsWith("JSESSIONID="))
                        .findFirst()
                        .orElseThrow()
                        .split(";", 2)[0];
            }

            Integer rowCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?",
                    Integer.class,
                    email
            );
            assertNotNull(rowCount);
            assertTrue(rowCount >= 1, "Expected persisted session row in SPRING_SESSION");

            try (ConfigurableApplicationContext server2 = SpringApplication.run(
                    AutoDmApplication.class,
                    "--spring.profiles.active=test",
                    "--server.port=0"
            )) {
                int port2 = server2.getEnvironment().getProperty("local.server.port", Integer.class);
                String url2 = "http://localhost:" + port2;
                HttpClient clientAfterRestart = HttpClient.newBuilder().build();
                HttpResponse<String> meRes = clientAfterRestart.send(
                        HttpRequest.newBuilder(URI.create(url2 + "/api/auth/me"))
                                .header("Accept", "application/json")
                                .header("Cookie", cookiePair)
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertEquals(200, meRes.statusCode());
                assertEquals(email, objectMapper.readTree(meRes.body()).get("email").asText());
            }
        } finally {
            jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", email);
            userRepository.deleteById(user.getId());
        }
    }
}
