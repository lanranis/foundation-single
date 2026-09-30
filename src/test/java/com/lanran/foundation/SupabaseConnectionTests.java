package com.lanran.foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("supabase")
@EnabledIfSystemProperty(named = "supabase.integration", matches = "true")
class SupabaseConnectionTests {
    @Autowired
    private DataSource dataSource;

    @Test
    void connectsAndExecutesReadOnlyQuery() throws Exception {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("SELECT 1");
                var result = statement.executeQuery()) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }
    }
}
