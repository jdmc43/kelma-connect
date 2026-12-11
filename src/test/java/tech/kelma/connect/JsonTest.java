package tech.kelma.connect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void readsWhatClientsSend() throws Exception {
        Object parsed = Json.parse(" {\"action\": \"version\", \"version\": 6, \"id\": 1700000000000, \"x\": 1.5,"
                + " \"big\": 123456789012345678901234567890, \"ok\": true, \"none\": null,"
                + " \"list\": [1, \"a\\u00e9\\n\"]} ");
        Map<?, ?> map = (Map<?, ?>) parsed;
        assertEquals("version", map.get("action"));
        assertEquals(6L, map.get("version"));
        assertEquals(1700000000000L, map.get("id"));
        assertEquals(1.5, map.get("x"));
        assertEquals(new BigInteger("123456789012345678901234567890"), map.get("big"));
        assertEquals(true, map.get("ok"));
        assertEquals(List.of(1L, "aé\n"), map.get("list"));
        assertEquals(List.of("action", "version", "id", "x", "big", "ok", "none", "list"), List.copyOf(map.keySet()));
    }

    @Test
    void writesLikeAnkiConnectsReplies() {
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("result", List.of(1L, 2.0, "Défaut \"x\"\n"));
        reply.put("error", null);
        assertEquals("{\"result\": [1, 2.0, \"Défaut \\\"x\\\"\\n\"], \"error\": null}", Json.write(reply));
    }

    @Test
    void refusesWhatIsNotJson() {
        for (String broken : new String[] {"", "{", "{\"a\" 1}", "[1,]", "01", "tru", "\"\\x\"", "{} {}",
                "[".repeat(600) + "]".repeat(600)}) {
            assertThrows(Json.ParseException.class, () -> Json.parse(broken), broken);
        }
    }
}
