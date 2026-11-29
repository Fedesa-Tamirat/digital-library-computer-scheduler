package util;

import model.Workstation;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Centralized validation guards, time-window checks, CSV helpers, and ID generators.
 */
public final class ValidationUtil {

    public static final LocalTime LIBRARY_OPEN = LocalTime.of(8, 0);
    public static final LocalTime LIBRARY_CLOSE = LocalTime.of(20, 0);
    public static final int MIN_BOOKING_MINUTES = 30;
    public static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private ValidationUtil() {
    }

    /**
     * Validates a student ID (non-empty, alphanumeric with optional hyphens/underscores, 3-20 chars).
     *
     * @param studentId raw student ID
     * @return null if valid, or descriptive validation error message
     */
    public static String validateStudentId(String studentId) {
        if (studentId == null || studentId.isBlank()) {
            return "Student ID cannot be empty.";
        }
        String trimmed = studentId.trim();
        if (!trimmed.matches("[A-Za-z0-9_-]{3,20}")) {
            return "Student ID must be 3-20 characters (letters, digits, '-' or '_').";
        }
        return null;
    }

    /**
     * Validates a workstation ID (non-empty, 2-16 uppercase alphanumeric/hyphen chars).
     *
     * @param stationId raw workstation ID
     * @return null if valid, or descriptive error message
     */
    public static String validateWorkstationId(String stationId) {
        if (stationId == null || stationId.isBlank()) {
            return "Workstation ID cannot be empty.";
        }
        String trimmed = stationId.trim().toUpperCase();
        if (!trimmed.matches("[A-Z0-9_-]{2,16}")) {
            return "Workstation ID must be 2-16 characters (letters, digits, '-' or '_').";
        }
        return null;
    }

    /**
     * Validates a requested booking interval against ordering, library opening hours, and station cap.
     *
     * @param station   target workstation
     * @param date      requested date
     * @param startTime requested start time
     * @param endTime   requested end time
     * @return null if valid, or descriptive validation error message
     */
    public static String validateBookingWindow(
            Workstation station,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime) {
        if (station == null) {
            return "Please select a valid workstation.";
        }
        if (date == null) {
            return "Booking date cannot be empty.";
        }
        if (startTime == null || endTime == null) {
            return "Start time and end time are required.";
        }
        if (!endTime.isAfter(startTime)) {
            return "Invalid time interval: end time (" + endTime.format(TIME_FMT)
                    + ") must be strictly after start time (" + startTime.format(TIME_FMT) + ").";
        }
        if (startTime.isBefore(LIBRARY_OPEN) || endTime.isAfter(LIBRARY_CLOSE)) {
            return "Booking must stay within library operating hours ("
                    + LIBRARY_OPEN.format(TIME_FMT) + " - " + LIBRARY_CLOSE.format(TIME_FMT) + ").";
        }
        long minutes = Duration.between(startTime, endTime).toMinutes();
        if (minutes < MIN_BOOKING_MINUTES) {
            return "Minimum booking duration is " + MIN_BOOKING_MINUTES + " minutes.";
        }
        int maxAllowed = station.getMaxAllowedMinutes(startTime);
        if (minutes > maxAllowed) {
            return "Duration (" + minutes + " min) exceeds " + station.getCategoryLabel()
                    + " cap of " + maxAllowed + " minutes for this time slot.";
        }
        return null;
    }

    /**
     * Parses a HH:mm time string safely.
     *
     * @param text time string
     * @return parsed LocalTime or null if invalid
     */
    public static LocalTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(text.trim(), TIME_FMT);
        } catch (DateTimeParseException ex) {
            try {
                return LocalTime.parse(text.trim());
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }

    /**
     * Parses a yyyy-MM-dd date string safely.
     *
     * @param text date string
     * @return parsed LocalDate or null if invalid
     */
    public static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim(), DATE_FMT);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    /**
     * Splits a comma- or semicolon-delimited software tag string into a clean list.
     *
     * @param raw raw tag text
     * @return list of trimmed tags
     */
    public static List<String> parseTags(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return result;
        }
        String[] parts = raw.split("[,;|]");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /**
     * Generates a short unique ID with a domain prefix (e.g., "BK-A1B2C3").
     *
     * @param prefix prefix string
     * @return generated identifier
     */
    public static String generateId(String prefix) {
        String shortHex = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return prefix + "-" + shortHex;
    }

    /**
     * Escapes a string field for safe CSV serialization.
     *
     * @param value raw field value
     * @return CSV-safe string
     */
    public static String csvEscape(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }

    /**
     * Parses a single CSV line handling RFC-4180 quoted fields.
     *
     * @param line CSV line
     * @return list of parsed field values
     */
    public static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        if (line == null) {
            return fields;
        }
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(ch);
                }
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
