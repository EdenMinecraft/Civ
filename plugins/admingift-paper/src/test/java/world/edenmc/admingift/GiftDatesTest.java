package world.edenmc.admingift;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class GiftDatesTest {

    private static boolean includes(Object raw, String day) {
        return GiftDates.parse(raw).includes(LocalDate.parse(day));
    }

    @Test
    void missingDatesAreAlwaysAvailable() {
        assertTrue(includes(null, "2026-12-25"));
    }

    @Test
    void fixedDayAndRangeAreInclusive() {
        assertTrue(includes("2026-12-25", "2026-12-25"));
        assertFalse(includes("2026-12-25", "2027-12-25"));
        assertFalse(includes("2026-12-24 to 2026-12-26", "2026-12-23"));
        assertTrue(includes("2026-12-24 to 2026-12-26", "2026-12-24"));
        assertTrue(includes("2026-12-24 to 2026-12-26", "2026-12-26"));
        assertFalse(includes("2026-12-24 to 2026-12-26", "2026-12-27"));
    }

    @Test
    void yearlyDatesRepeatAndCanCrossNewYear() {
        assertTrue(includes("12-25", "2026-12-25"));
        assertTrue(includes("12-25", "2031-12-25"));
        assertFalse(includes("12-25", "2026-12-26"));
        assertTrue(includes("12-30 to 01-02", "2026-12-31"));
        assertTrue(includes("12-30 to 01-02", "2027-01-02"));
        assertFalse(includes("12-30 to 01-02", "2027-01-03"));
    }

    @Test
    void anyListedDateMatches() {
        List<String> dates = List.of("10-31", "2026-12-25");
        assertTrue(includes(dates, "2026-10-31"));
        assertTrue(includes(dates, "2026-12-25"));
        assertFalse(includes(dates, "2026-11-01"));
    }

    @Test
    void unquotedYamlDatesWork() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("one: 2026-12-25\nmany:\n  - 2026-12-25\n  - 10-31\n");
        assertEquals("2026-12-25", GiftDates.parse(config.get("one")).toString());
        assertEquals("2026-12-25, 10-31 yearly", GiftDates.parse(config.get("many")).toString());
    }

    @Test
    void invalidDatesAreRejected() {
        for (Object raw : List.of("christmas", "2026-13-01", "02-30", "2026-12-26 to 2026-12-24",
            "12-24 to 2026-12-26", "12-24 to 12-25 to 12-26", "", List.of())) {
            assertThrows(IllegalArgumentException.class, () -> GiftDates.parse(raw), () -> "accepted " + raw);
        }
    }
}
