package model;

import model.Enums.BookingStatus;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Represents a student reservation for a library workstation on a specific date and time interval.
 */
public class Booking {

    public static final int GRACE_PERIOD_MINUTES = 15;

    private final String bookingId;
    private final String studentId;
    private final String workstationId;
    private final LocalDate date;
    private final LocalTime startTime;
    private final LocalTime endTime;
    private BookingStatus status;
    private final String requiredSoftware;
    private final LocalDateTime createdAt;
    private LocalDateTime checkedInAt;
    private boolean sampleData;

    /**
     * Constructs a new Booking entity.
     *
     * @param bookingId        unique booking identifier
     * @param studentId        student identifier
     * @param workstationId    assigned workstation ID
     * @param date             booking date
     * @param startTime        session start time
     * @param endTime          session end time
     * @param status           initial or loaded booking status
     * @param requiredSoftware optional software tag requested by the student
     * @param createdAt        timestamp when booking was created
     * @param checkedInAt      timestamp when student checked in (nullable)
     * @param sampleData       true if generated as sample demonstration data
     */
    public Booking(
            String bookingId,
            String studentId,
            String workstationId,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            BookingStatus status,
            String requiredSoftware,
            LocalDateTime createdAt,
            LocalDateTime checkedInAt,
            boolean sampleData) {
        this.bookingId = Objects.requireNonNull(bookingId, "Booking ID cannot be null").trim();
        this.studentId = Objects.requireNonNull(studentId, "Student ID cannot be null").trim();
        this.workstationId = Objects.requireNonNull(workstationId, "Workstation ID cannot be null").trim().toUpperCase();
        this.date = Objects.requireNonNull(date, "Booking date cannot be null");
        this.startTime = Objects.requireNonNull(startTime, "Start time cannot be null");
        this.endTime = Objects.requireNonNull(endTime, "End time cannot be null");
        this.status = status == null ? BookingStatus.RESERVED : status;
        this.requiredSoftware = (requiredSoftware == null || requiredSoftware.isBlank()) ? "General" : requiredSoftware.trim();
        this.createdAt = createdAt == null ? LocalDateTime.now() : createdAt;
        this.checkedInAt = checkedInAt;
        this.sampleData = sampleData;
    }

    /**
     * Computes booking duration in minutes.
     *
     * @return duration in minutes
     */
    public int getDurationMinutes() {
        return (int) Duration.between(startTime, endTime).toMinutes();
    }

    /**
     * Evaluates strict half-open interval overlap [start, end) against another time window on the same date.
     * Back-to-back bookings (e.g., 10:00-11:30 and 11:30-12:30) do NOT overlap.
     *
     * @param targetDate date to compare
     * @param newStart   candidate start time
     * @param newEnd     candidate end time
     * @return true if this booking occupies the workstation and strictly overlaps [newStart, newEnd)
     */
    public boolean conflictsWith(LocalDate targetDate, LocalTime newStart, LocalTime newEnd) {
        if (!status.occupiesSlot() || !this.date.equals(targetDate)) {
            return false;
        }
        return newStart.isBefore(this.endTime) && newEnd.isAfter(this.startTime);
    }

    /**
     * Checks whether this booking is currently within its 15-minute check-in grace window.
     *
     * @param now current reference timestamp
     * @return true if RESERVED and within [start, start + 15 min]
     */
    public boolean isInGracePeriod(LocalDateTime now) {
        if (status != BookingStatus.RESERVED || now == null) {
            return false;
        }
        LocalDateTime startDt = LocalDateTime.of(date, startTime);
        LocalDateTime graceEnd = startDt.plusMinutes(GRACE_PERIOD_MINUTES);
        return !now.isBefore(startDt) && !now.isAfter(graceEnd);
    }

    /**
     * Checks whether the 15-minute check-in grace period has expired without check-in.
     *
     * @param now current reference timestamp
     * @return true if RESERVED and strictly after start + 15 minutes
     */
    public boolean isNoShowExpired(LocalDateTime now) {
        if (status != BookingStatus.RESERVED || now == null) {
            return false;
        }
        LocalDateTime startDt = LocalDateTime.of(date, startTime);
        return now.isAfter(startDt.plusMinutes(GRACE_PERIOD_MINUTES));
    }

    public String getBookingId() {
        return bookingId;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getWorkstationId() {
        return workstationId;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = Objects.requireNonNull(status, "Status cannot be null");
    }

    public String getRequiredSoftware() {
        return requiredSoftware;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public void setCheckedInAt(LocalDateTime checkedInAt) {
        this.checkedInAt = checkedInAt;
    }

    public boolean isSampleData() {
        return sampleData;
    }

    public void setSampleData(boolean sampleData) {
        this.sampleData = sampleData;
    }
}
