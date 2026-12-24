package world.edenmc.admingift;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jetbrains.annotations.Nullable;

/**
 * The days a gift can be redeemed on. Each entry is a day or an inclusive range written as {@code <day> to <day>},
 * where a day is {@code yyyy-MM-dd}, or {@code MM-dd} to repeat every year.
 */
public final class GiftDates {

    /**
     * No restriction, always available
     */
    public static final GiftDates ALWAYS = new GiftDates(List.of());

    private static final Pattern RANGE_SEPARATOR = Pattern.compile("\\s+to\\s+");
    private static final Pattern YEARLY_DAY = Pattern.compile("\\d{2}-\\d{2}");

    private final List<Window> windows;

    private GiftDates(List<Window> windows) {
        this.windows = windows;
    }

    /**
     * @param raw Config value, either a single entry or a list of them. Null means no restriction
     * @throws IllegalArgumentException If any entry is invalid, or the list is empty
     */
    public static GiftDates parse(@Nullable Object raw) {
        if (raw == null) {
            return ALWAYS;
        }
        Collection<?> entries = raw instanceof Collection<?> collection ? collection : List.of(raw);
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("dates is empty, remove it to make the gift always available");
        }
        List<Window> windows = new ArrayList<>();
        for (Object entry : entries) {
            windows.add(parseWindow(entry));
        }
        return new GiftDates(List.copyOf(windows));
    }

    private static Window parseWindow(@Nullable Object entry) {
        // YAML turns an unquoted yyyy-MM-dd into a Date at midnight UTC
        String text = entry instanceof Date date
            ? date.toInstant().atZone(ZoneOffset.UTC).toLocalDate().toString()
            : String.valueOf(entry).trim();
        String[] days = RANGE_SEPARATOR.split(text, -1);
        if (days.length > 2) {
            throw invalid(text);
        }
        String from = days[0];
        String to = days[days.length - 1];
        boolean yearly = YEARLY_DAY.matcher(from).matches();
        if (yearly != YEARLY_DAY.matcher(to).matches()) {
            throw new IllegalArgumentException("Date range '" + text + "' must have a year on both days or neither");
        }
        try {
            if (yearly) {
                return new YearlyWindow(MonthDay.parse("--" + from), MonthDay.parse("--" + to));
            }
            FixedWindow window = new FixedWindow(LocalDate.parse(from), LocalDate.parse(to));
            if (window.to().isBefore(window.from())) {
                throw new IllegalArgumentException("Date range '" + text + "' ends before it starts");
            }
            return window;
        } catch (DateTimeException e) {
            throw invalid(text);
        }
    }

    private static IllegalArgumentException invalid(String text) {
        return new IllegalArgumentException("Invalid date '" + text
            + "', use yyyy-MM-dd, MM-dd, or a range like '12-24 to 12-26'");
    }

    public boolean includes(LocalDate day) {
        return this.windows.isEmpty() || this.windows.stream().anyMatch(window -> window.includes(day));
    }

    public boolean isRestricted() {
        return !this.windows.isEmpty();
    }

    @Override
    public String toString() {
        return this.windows.stream().map(Window::toString).collect(Collectors.joining(", "));
    }

    private interface Window {

        boolean includes(LocalDate day);
    }

    private record FixedWindow(LocalDate from, LocalDate to) implements Window {

        @Override
        public boolean includes(LocalDate day) {
            return !day.isBefore(this.from) && !day.isAfter(this.to);
        }

        @Override
        public String toString() {
            return this.from.equals(this.to) ? this.from.toString() : this.from + " to " + this.to;
        }
    }

    private record YearlyWindow(MonthDay from, MonthDay to) implements Window {

        @Override
        public boolean includes(LocalDate day) {
            MonthDay monthDay = MonthDay.from(day);
            boolean started = !monthDay.isBefore(this.from);
            boolean notEnded = !monthDay.isAfter(this.to);
            // A range like 12-30 to 01-02 runs over new year
            return this.from.isAfter(this.to) ? started || notEnded : started && notEnded;
        }

        @Override
        public String toString() {
            // MonthDay prints as --MM-dd
            String start = this.from.toString().substring(2);
            return (this.from.equals(this.to) ? start : start + " to " + this.to.toString().substring(2)) + " yearly";
        }
    }
}
