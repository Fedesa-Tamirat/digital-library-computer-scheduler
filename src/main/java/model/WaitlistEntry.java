package model;

import model.Enums.WaitlistStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Represents a student request queued in the FIFO waitlist (ArrayDeque) when no workstation is free.
 */
public class WaitlistEntry {

    private final String entryId;
    private final String studentId;
    private final String requiredTag;
    private final String preferredWorkstationId;
    private final LocalDate date;
    private final LocalTime desiredStart;
    private final int durationMinutes;
    private final LocalDateTime createdAt;
    private WaitlistStatus status;
    private String promotedBookingId;
    private boolean sampleData;

    /**
     * Constructs a FIFO waitlist entry.
     *
     * @param entryId                unique waitlist entry ID
     * @param studentId              requesting student ID
     * @param requiredTag            required software tag (e.g., "CAD", "MATLAB")
     * @param preferredWorkstationId optional preferred station ID (nullable)
     * @param date                   desired booking date
     * @param desiredStart           desired session start time
     * @param durationMinutes        requested duration in minutes
     * @param createdAt              queue insertion timestamp
     * @param status                 waitlist status
     * @param promotedBookingId      promoted booking ID if fulfilled
     * @param sampleData             true if seeded sample data
     */
    public WaitlistEntry(
            String entryId,
            String studentId,
            String requiredTag,
            String preferredWorkstationId,
            LocalDate date,
            LocalTime desiredStart,
            int durationMinutes,
            LocalDateTime createdAt,
            WaitlistStatus status,
            String promotedBookingId,
            boolean sampleData) {
        this.entryId = Objects.requireNonNull(entryId, "Entry ID cannot be null").trim();
        this.studentId = Objects.requireNonNull(studentId, "Student ID cannot be null").trim();
        this.requiredTag = (requiredTag == null || requiredTag.isBlank()) ? "Any" : requiredTag.trim();
        this.preferredWorkstationId = (preferredWorkstationId == null || preferredWorkstationId.isBlank())
                ? "" : preferredWorkstationId.trim().toUpperCase();
        this.date = Objects.requireNonNull(date, "Desired date cannot be null");
        this.desiredStart = Objects.requireNonNull(desiredStart, "Desired start cannot be null");
        this.durationMinutes = durationMinutes;
        this.createdAt = createdAt == null ? LocalDateTime.now() : createdAt;
        this.status = status == null ? WaitlistStatus.WAITING : status;
        this.promotedBookingId = promotedBookingId == null ? "" : promotedBookingId.trim();
        this.sampleData = sampleData;
    }

    public LocalTime getDesiredEnd() {
        return desiredStart.plusMinutes(durationMinutes);
    }

    public String getEntryId() {
        return entryId;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getRequiredTag() {
        return requiredTag;
    }

    public String getPreferredWorkstationId() {
        return preferredWorkstationId;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getDesiredStart() {
        return desiredStart;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public WaitlistStatus getStatus() {
        return status;
    }

    public void setStatus(WaitlistStatus status) {
        this.status = Objects.requireNonNull(status);
    }

    public String getPromotedBookingId() {
        return promotedBookingId;
    }

    public void setPromotedBookingId(String promotedBookingId) {
        this.promotedBookingId = promotedBookingId == null ? "" : promotedBookingId.trim();
    }

    public boolean isSampleData() {
        return sampleData;
    }

    public void setSampleData(boolean sampleData) {
        this.sampleData = sampleData;
    }
}
