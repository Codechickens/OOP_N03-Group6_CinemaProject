package utils;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class IdGeneratorTest {
    @Test
    void idsAreUniqueAndFitDatabaseColumns() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String id = IdGenerator.generateId("TKT");
            assertTrue(id.matches("^TKT-[0-9a-f]{32}$"));
            assertTrue(id.length() <= 36);
            assertTrue(ids.add(id), "ID collision at iteration " + i);
        }
    }

    @Test
    void handlesMalformedPrefixes() {
        assertTrue(IdGenerator.generateId(null).startsWith("ID-"));
        assertTrue(IdGenerator.generateId("very-long-prefix").startsWith("VER-"));
    }
}
