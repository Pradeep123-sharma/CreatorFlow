package com.autodm;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

public final class TestDatabaseGuard {

    private static final Set<String> ALLOWED_TEST_DATABASES = Set.of(
            "auto_dm_test",
            "auto_dm_test_isolated"
    );

    private TestDatabaseGuard() {
    }

    public static void assertTestDatabase(DataSource dataSource) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            String catalog = connection.getCatalog();
            assertTrue(
                    ALLOWED_TEST_DATABASES.contains(catalog),
                    () -> "Tests must run only on auto_dm_test or auto_dm_test_isolated, but was: " + catalog
            );
        }
    }
}
