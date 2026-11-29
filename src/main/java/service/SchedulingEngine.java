package service;

import model.Booking;
import model.Enums.BookingStatus;
import model.Enums.StationStatus;
import model.Enums.TimelineSlotState;
import model.Enums.WaitlistStatus;
import model.WaitlistEntry;
import model.Workstation;
import storage.DataStore;
import util.ValidationUtil;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;

/**
 * Core scheduling engine managing workstation lookup (HashMap), conflict-free booking intervals,
 * Smart Conflict Advisor suggestions, 15-minute check-in grace / no-show transitions, and
 * strict FIFO waitlist promotion (ArrayDeque).
 */
public class SchedulingEngine {

    private final Map<String, Workstation> stations = new HashMap<>();
    private final Map<String, List<Booking>> bookingsByStation = new HashMap<>();
    private final Map<String, Booking> bookingsById = new HashMap<>();
    private final Queue<WaitlistEntry> waitlist = new ArrayDeque<>();
    private final List<WaitlistEntry> waitlistHistory = new ArrayList<>();

    private DataStore dataStore;

    /**
     * Represents Smart Conflict Advisor recommendations when a requested slot conflicts.
     */
    public static class ConflictSuggestion {
        private final String requestedStationId;
        private final LocalDate date;
        private final int durationMinutes;
        private final String requiredSoftware;
        private final LocalTime nearestStartOnSameStation;
        private final LocalTime nearestEndOnSameStation;
        private final Workstation alternativeStation;
        private final LocalTime requestedStart;
        private final LocalTime requestedEnd;

        public ConflictSuggestion(
                String requestedStationId,
                LocalDate date,
                int durationMinutes,
                String requiredSoftware,
                LocalTime nearestStartOnSameStation,
                LocalTime nearestEndOnSameStation,
                Workstation alternativeStation,
                LocalTime requestedStart,
                LocalTime requestedEnd) {
            this.requestedStationId = requestedStationId;
            this.date = date;
            this.durationMinutes = durationMinutes;
            this.requiredSoftware = requiredSoftware;
            this.nearestStartOnSameStation = nearestStartOnSameStation;
            this.nearestEndOnSameStation = nearestEndOnSameStation;
            this.alternativeStation = alternativeStation;
            this.requestedStart = requestedStart;
            this.requestedEnd = requestedEnd;
        }

        public String getRequestedStationId() {
            return requestedStationId;
        }

        public LocalDate getDate() {
            return date;
        }

        public int getDurationMinutes() {
            return durationMinutes;
        }

        public String getRequiredSoftware() {
            return requiredSoftware;
        }

        public LocalTime getNearestStartOnSameStation() {
            return nearestStartOnSameStation;
        }

        public LocalTime getNearestEndOnSameStation() {
            return nearestEndOnSameStation;
        }

        public boolean hasNearestSlot() {
            return nearestStartOnSameStation != null && nearestEndOnSameStation != null;
        }

        public Workstation getAlternativeStation() {
            return alternativeStation;
        }

        public boolean hasAlternativeStation() {
            return alternativeStation != null;
        }

        public LocalTime getRequestedStart() {
            return requestedStart;
        }

        public LocalTime getRequestedEnd() {
            return requestedEnd;
        }
    }

    /**
     * Outcome returned by booking creation, check-in, or cancellation operations.
     */
    public static class OperationResult {
        private final boolean success;
        private final String message;
        private final Booking booking;
        private final ConflictSuggestion suggestion;
        private final List<Booking> promotedBookings;

        private OperationResult(
                boolean success,
                String message,
                Booking booking,
                ConflictSuggestion suggestion,
                List<Booking> promotedBookings) {
            this.success = success;
            this.message = message;
            this.booking = booking;
            this.suggestion = suggestion;
            this.promotedBookings = promotedBookings == null ? Collections.emptyList() : promotedBookings;
        }

        public static OperationResult ok(String message, Booking booking) {
            return new OperationResult(true, message, booking, null, null);
        }

        public static OperationResult okWithPromotions(String message, Booking booking, List<Booking> promoted) {
            return new OperationResult(true, message, booking, null, promoted);
        }

        public static OperationResult error(String message) {
            return new OperationResult(false, message, null, null, null);
        }

        public static OperationResult conflict(String message, ConflictSuggestion suggestion) {
            return new OperationResult(false, message, null, suggestion, null);
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public Booking getBooking() {
            return booking;
        }

        public ConflictSuggestion getSuggestion() {
            return suggestion;
        }

        public boolean isConflict() {
            return suggestion != null;
        }

        public List<Booking> getPromotedBookings() {
            return promotedBookings;
        }
    }

    /**
     * Attaches a DataStore instance for automatic persistence on state changes.
     *
     * @param dataStore persistence store
     */
    public void attachDataStore(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Clears all in-memory collections prior to loading or seeding data.
     */
    public void clearAll() {
        stations.clear();
        bookingsByStation.clear();
        bookingsById.clear();
        waitlist.clear();
        waitlistHistory.clear();
    }

    /**
     * Loads a workstation directly during persistence restore or seeding.
     *
     * @param station workstation entity
     */
    public void putWorkstationDirect(Workstation station) {
        stations.put(station.getId(), station);
        bookingsByStation.computeIfAbsent(station.getId(), k -> new ArrayList<>());
    }

    /**
     * Loads a booking directly during persistence restore or seeding.
     *
     * @param booking booking entity
     */
    public void putBookingDirect(Booking booking) {
        bookingsById.put(booking.getBookingId(), booking);
        bookingsByStation.computeIfAbsent(booking.getWorkstationId(), k -> new ArrayList<>()).add(booking);
    }

    /**
     * Loads a waitlist entry directly during persistence restore or seeding.
     *
     * @param entry waitlist entry
     */
    public void putWaitlistDirect(WaitlistEntry entry) {
        waitlistHistory.add(entry);
        if (entry.getStatus() == WaitlistStatus.WAITING) {
            waitlist.offer(entry);
        }
    }

    /**
     * Registers a new workstation after checking ID uniqueness and required fields.
     *
     * @param station workstation to register
     * @return operation result
     */
    public OperationResult registerWorkstation(Workstation station) {
        if (station == null) {
            return OperationResult.error("Workstation cannot be null.");
        }
        String idErr = ValidationUtil.validateWorkstationId(station.getId());
        if (idErr != null) {
            return OperationResult.error(idErr);
        }
        if (stations.containsKey(station.getId())) {
            return OperationResult.error("Duplicate workstation ID: " + station.getId() + " already exists.");
        }
        if (station.getZone().isBlank()) {
            return OperationResult.error("Zone cannot be empty.");
        }
        stations.put(station.getId(), station);
        bookingsByStation.computeIfAbsent(station.getId(), k -> new ArrayList<>());
        persistSafe();
        return OperationResult.ok("Workstation " + station.getId() + " registered successfully.", null);
    }

    /**
     * Updates mutable attributes of an existing workstation.
     *
     * @param stationId existing workstation ID
     * @param name      updated name
     * @param zone      updated zone
     * @param hwSpec    updated hardware spec
     * @param tags      updated software tags
     * @param status    updated operational status
     * @return operation result
     */
    public OperationResult updateWorkstation(
            String stationId,
            String name,
            String zone,
            String hwSpec,
            List<String> tags,
            StationStatus status) {
        Workstation ws = getWorkstation(stationId);
        if (ws == null) {
            return OperationResult.error("Workstation not found: " + stationId);
        }
        if (zone == null || zone.isBlank()) {
            return OperationResult.error("Zone cannot be empty.");
        }
        ws.setName(name);
        ws.setZone(zone);
        ws.setHardwareSpec(hwSpec);
        ws.setSoftwareTags(tags);
        ws.setStatus(status);
        persistSafe();
        return OperationResult.ok("Workstation " + ws.getId() + " updated.", null);
    }

    /**
     * Toggles a workstation between AVAILABLE and MAINTENANCE.
     *
     * @param stationId workstation ID
     * @return operation result
     */
    public OperationResult toggleStationStatus(String stationId) {
        Workstation ws = getWorkstation(stationId);
        if (ws == null) {
            return OperationResult.error("Workstation not found: " + stationId);
        }
        StationStatus next = ws.getStatus() == StationStatus.AVAILABLE
                ? StationStatus.MAINTENANCE
                : StationStatus.AVAILABLE;
        ws.setStatus(next);
        List<Booking> promoted = new ArrayList<>();
        if (next == StationStatus.AVAILABLE) {
            promoted.addAll(tryPromoteWaitlist());
        }
        persistSafe();
        return OperationResult.okWithPromotions(
                "Workstation " + ws.getId() + " set to " + next.name() + ".", null, promoted);
    }

    /**
     * Sets a workstation's operational status explicitly.
     *
     * @param stationId workstation ID
     * @param status    new status
     * @return operation result
     */
    public OperationResult setStationStatus(String stationId, StationStatus status) {
        Workstation ws = getWorkstation(stationId);
        if (ws == null) {
            return OperationResult.error("Workstation not found: " + stationId);
        }
        ws.setStatus(status);
        List<Booking> promoted = new ArrayList<>();
        if (status == StationStatus.AVAILABLE) {
            promoted.addAll(tryPromoteWaitlist());
        }
        persistSafe();
        return OperationResult.okWithPromotions(
                "Workstation " + ws.getId() + " status updated to " + status.name() + ".", null, promoted);
    }

    /**
     * Deletes a workstation with safeguard checks preventing deletion if active bookings exist.
     *
     * @param stationId workstation ID
     * @return operation result
     */
    public OperationResult deleteWorkstation(String stationId) {
        Workstation ws = getWorkstation(stationId);
        if (ws == null) {
            return OperationResult.error("Workstation not found: " + stationId);
        }
        List<Booking> stationBookings = bookingsByStation.getOrDefault(ws.getId(), Collections.emptyList());
        for (Booking b : stationBookings) {
            if (b.getStatus().occupiesSlot()) {
                return OperationResult.error("Cannot delete " + ws.getId()
                        + ": active reservation " + b.getBookingId() + " exists. Cancel active bookings first.");
            }
        }
        stations.remove(ws.getId());
        for (Booking b : stationBookings) {
            bookingsById.remove(b.getBookingId());
        }
        bookingsByStation.remove(ws.getId());
        persistSafe();
        return OperationResult.ok("Workstation " + ws.getId() + " deleted.", null);
    }

    /**
     * Attempts to create a conflict-free booking. If an overlap conflict occurs, automatically
     * computes Smart Conflict Advisor recommendations (nearest free slot + alternative matching station).
     *
     * @param studentId        student identifier
     * @param workstationId    target workstation ID
     * @param date             booking date
     * @param startTime        requested start time
     * @param endTime          requested end time
     * @param requiredSoftware optional software tag required by the student
     * @return OperationResult with booking or conflict suggestion
     */
    public OperationResult createBooking(
            String studentId,
            String workstationId,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            String requiredSoftware) {
        return createBookingInternal(studentId, workstationId, date, startTime, endTime, requiredSoftware, false);
    }

    private OperationResult createBookingInternal(
            String studentId,
            String workstationId,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            String requiredSoftware,
            boolean sampleData) {

        String studentErr = ValidationUtil.validateStudentId(studentId);
        if (studentErr != null) {
            return OperationResult.error(studentErr);
        }
        if (workstationId == null || workstationId.isBlank()) {
            return OperationResult.error("Please select a workstation.");
        }
        Workstation station = getWorkstation(workstationId);
        if (station == null) {
            return OperationResult.error("Workstation not found: " + workstationId);
        }
        if (!station.isOperational()) {
            return OperationResult.error("Workstation " + station.getId()
                    + " is currently under MAINTENANCE and out of service.");
        }
        String windowErr = ValidationUtil.validateBookingWindow(station, date, startTime, endTime);
        if (windowErr != null) {
            return OperationResult.error(windowErr);
        }

        String reqTag = (requiredSoftware == null || requiredSoftware.isBlank()) ? "General" : requiredSoftware.trim();
        if (!"General".equalsIgnoreCase(reqTag) && !"Any".equalsIgnoreCase(reqTag)
                && !station.supportsSoftware(reqTag)) {
            Workstation alt = findAlternativeAvailableStation(station.getId(), date, startTime, endTime, reqTag);
            String msg = "Workstation " + station.getId() + " does not have required software \"" + reqTag + "\".";
            if (alt != null) {
                msg += " Alternative available station: " + alt.getId() + " (" + alt.getZone() + ").";
            }
            return OperationResult.error(msg);
        }

        if (hasConflict(station.getId(), date, startTime, endTime)) {
            int duration = (int) Duration.between(startTime, endTime).toMinutes();
            ConflictSuggestion suggestion = buildConflictSuggestion(station, date, startTime, endTime, duration, reqTag);
            String msg = "Time conflict on " + station.getId() + " for "
                    + startTime.format(ValidationUtil.TIME_FMT) + "-" + endTime.format(ValidationUtil.TIME_FMT) + ".";
            return OperationResult.conflict(msg, suggestion);
        }

        Booking booking = new Booking(
                ValidationUtil.generateId("BK"),
                studentId.trim(),
                station.getId(),
                date,
                startTime,
                endTime,
                BookingStatus.RESERVED,
                reqTag,
                LocalDateTime.now(),
                null,
                sampleData);
        putBookingDirect(booking);
        persistSafe();
        return OperationResult.ok("Booking " + booking.getBookingId() + " confirmed on "
                + station.getId() + " (" + startTime.format(ValidationUtil.TIME_FMT)
                + "-" + endTime.format(ValidationUtil.TIME_FMT) + ").", booking);
    }

    /**
     * Checks whether [start, end) overlaps any active booking on the given workstation and date.
     *
     * @param workstationId workstation ID
     * @param date          target date
     * @param start         interval start
     * @param end           interval end
     * @return true if an overlapping active booking exists
     */
    public boolean hasConflict(String workstationId, LocalDate date, LocalTime start, LocalTime end) {
        List<Booking> list = bookingsByStation.getOrDefault(workstationId.toUpperCase(), Collections.emptyList());
        for (Booking existing : list) {
            if (existing.conflictsWith(date, start, end)) {
                return true;
            }
        }
        return false;
    }

    private ConflictSuggestion buildConflictSuggestion(
            Workstation station,
            LocalDate date,
            LocalTime requestedStart,
            LocalTime requestedEnd,
            int durationMinutes,
            String requiredSoftware) {

        LocalTime[] nearest = findNearestAvailableSlot(station, date, requestedStart, durationMinutes);
        LocalTime nearestStart = nearest == null ? null : nearest[0];
        LocalTime nearestEnd = nearest == null ? null : nearest[1];

        Workstation altStation = findAlternativeAvailableStation(
                station.getId(), date, requestedStart, requestedEnd, requiredSoftware);

        return new ConflictSuggestion(
                station.getId(),
                date,
                durationMinutes,
                requiredSoftware,
                nearestStart,
                nearestEnd,
                altStation,
                requestedStart,
                requestedEnd);
    }

    /**
     * Finds the nearest available contiguous slot of durationMinutes on the given workstation and date.
     */
    private LocalTime[] findNearestAvailableSlot(
            Workstation station,
            LocalDate date,
            LocalTime preferredStart,
            int durationMinutes) {

        // Gather candidate start anchors: preferredStart, existing booking end times, and 30-min grid ticks
        TreeSet<LocalTime> candidates = new TreeSet<>();
        LocalTime latestStart = ValidationUtil.LIBRARY_CLOSE.minusMinutes(durationMinutes);
        if (latestStart.isBefore(ValidationUtil.LIBRARY_OPEN)) {
            return null;
        }
        LocalTime cursor = ValidationUtil.LIBRARY_OPEN;
        while (!cursor.isAfter(latestStart)) {
            candidates.add(cursor);
            cursor = cursor.plusMinutes(30);
        }
        for (Booking b : bookingsByStation.getOrDefault(station.getId(), Collections.emptyList())) {
            if (b.getDate().equals(date) && b.getStatus().occupiesSlot()) {
                if (!b.getEndTime().isAfter(latestStart) && !b.getEndTime().isBefore(ValidationUtil.LIBRARY_OPEN)) {
                    candidates.add(b.getEndTime());
                }
            }
        }

        LocalTime bestStart = null;
        long bestDistance = Long.MAX_VALUE;
        boolean bestIsForward = false;

        for (LocalTime candidate : candidates) {
            LocalTime candidateEnd = candidate.plusMinutes(durationMinutes);
            if (candidateEnd.isAfter(ValidationUtil.LIBRARY_CLOSE)) {
                continue;
            }
            if (durationMinutes > station.getMaxAllowedMinutes(candidate)) {
                continue;
            }
            if (!hasConflict(station.getId(), date, candidate, candidateEnd)) {
                long distance = Math.abs(Duration.between(preferredStart, candidate).toMinutes());
                boolean isForward = !candidate.isBefore(preferredStart);
                if (distance < bestDistance || (distance == bestDistance && isForward && !bestIsForward)) {
                    bestDistance = distance;
                    bestStart = candidate;
                    bestIsForward = isForward;
                }
            }
        }
        return bestStart == null ? null : new LocalTime[]{bestStart, bestStart.plusMinutes(durationMinutes)};
    }

    /**
     * Finds an alternative operational workstation with matching software tags and no overlap at [start, end).
     */
    private Workstation findAlternativeAvailableStation(
            String excludedStationId,
            LocalDate date,
            LocalTime start,
            LocalTime end,
            String requiredSoftware) {

        int duration = (int) Duration.between(start, end).toMinutes();
        List<Workstation> sorted = getAllWorkstationsSorted();
        for (Workstation candidate : sorted) {
            if (candidate.getId().equalsIgnoreCase(excludedStationId)) {
                continue;
            }
            if (!candidate.isOperational()) {
                continue;
            }
            if (!candidate.supportsSoftware(requiredSoftware)) {
                continue;
            }
            if (duration > candidate.getMaxAllowedMinutes(start)) {
                continue;
            }
            if (!hasConflict(candidate.getId(), date, start, end)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Checks a student in for an active RESERVED booking within the 15-minute grace window.
     *
     * @param bookingId booking ID
     * @param now       reference timestamp
     * @return operation result
     */
    public OperationResult checkInBooking(String bookingId, LocalDateTime now) {
        Booking booking = bookingsById.get(bookingId);
        if (booking == null) {
            return OperationResult.error("Booking not found: " + bookingId);
        }
        if (booking.getStatus() != BookingStatus.RESERVED) {
            return OperationResult.error("Only RESERVED bookings can check in (current status: "
                    + booking.getStatus().getDisplayName() + ").");
        }
        LocalDateTime refNow = now == null ? LocalDateTime.now() : now;
        if (booking.isNoShowExpired(refNow)) {
            List<Booking> promoted = markNoShowAndPromote(booking);
            persistSafe();
            String msg = "Grace period (15 min) expired for " + booking.getBookingId()
                    + ". Marked NO_SHOW and workstation released.";
            if (!promoted.isEmpty()) {
                msg += " Promoted waitlisted student " + promoted.get(0).getStudentId() + ".";
            }
            return OperationResult.error(msg);
        }
        booking.setStatus(BookingStatus.CHECKED_IN);
        booking.setCheckedInAt(refNow);
        persistSafe();
        return OperationResult.ok("Student " + booking.getStudentId() + " checked in to "
                + booking.getWorkstationId() + " (" + booking.getBookingId() + ").", booking);
    }

    /**
     * Marks a checked-in or reserved booking as COMPLETED.
     *
     * @param bookingId booking ID
     * @return operation result
     */
    public OperationResult completeBooking(String bookingId) {
        Booking booking = bookingsById.get(bookingId);
        if (booking == null) {
            return OperationResult.error("Booking not found: " + bookingId);
        }
        if (!booking.getStatus().occupiesSlot()) {
            return OperationResult.error("Booking " + bookingId + " is already " + booking.getStatus().getDisplayName() + ".");
        }
        booking.setStatus(BookingStatus.COMPLETED);
        persistSafe();
        return OperationResult.ok("Booking " + bookingId + " marked COMPLETED.", booking);
    }

    /**
     * Cancels an active booking and triggers FIFO waitlist auto-promotion.
     *
     * @param bookingId booking ID
     * @return operation result including any promoted bookings
     */
    public OperationResult cancelBooking(String bookingId) {
        Booking booking = bookingsById.get(bookingId);
        if (booking == null) {
            return OperationResult.error("Booking not found: " + bookingId);
        }
        if (!booking.getStatus().occupiesSlot()) {
            return OperationResult.error("Booking " + bookingId + " cannot be cancelled (status: "
                    + booking.getStatus().getDisplayName() + ").");
        }
        booking.setStatus(BookingStatus.CANCELLED);
        List<Booking> promoted = tryPromoteWaitlist();
        persistSafe();

        StringBuilder sb = new StringBuilder("Booking " + bookingId + " cancelled and slot released.");
        if (!promoted.isEmpty()) {
            sb.append(" Waitlist promoted: ");
            for (int i = 0; i < promoted.size(); i++) {
                Booking pb = promoted.get(i);
                if (i > 0) sb.append(", ");
                sb.append(pb.getStudentId()).append(" -> ").append(pb.getWorkstationId())
                        .append(" (").append(pb.getBookingId()).append(")");
            }
        }
        return OperationResult.okWithPromotions(sb.toString(), booking, promoted);
    }

    /**
     * Evaluates all RESERVED bookings against the 15-minute grace window at the given reference time.
     * Transitions expired unconfirmed reservations to NO_SHOW and promotes eligible FIFO waitlist requests.
     *
     * @param referenceNow current or simulated timestamp
     * @return summary list of newly promoted bookings
     */
    public NoShowSweepResult processNoShows(LocalDateTime referenceNow) {
        LocalDateTime now = referenceNow == null ? LocalDateTime.now() : referenceNow;
        List<Booking> markedNoShow = new ArrayList<>();
        List<Booking> promoted = new ArrayList<>();

        List<Booking> snapshot = new ArrayList<>(bookingsById.values());
        for (Booking b : snapshot) {
            if (b.isNoShowExpired(now)) {
                b.setStatus(BookingStatus.NO_SHOW);
                markedNoShow.add(b);
            }
        }
        if (!markedNoShow.isEmpty()) {
            promoted.addAll(tryPromoteWaitlist());
            persistSafe();
        }
        return new NoShowSweepResult(markedNoShow, promoted);
    }

    /**
     * Simulates a 16-minute no-show expiration for a specific RESERVED booking (for testing/demo).
     *
     * @param bookingId target RESERVED booking ID
     * @return sweep result containing the no-show booking and any promoted waitlist booking
     */
    public NoShowSweepResult simulateNoShowExpiration(String bookingId) {
        Booking booking = bookingsById.get(bookingId);
        if (booking == null || booking.getStatus() != BookingStatus.RESERVED) {
            return new NoShowSweepResult(Collections.emptyList(), Collections.emptyList());
        }
        LocalDateTime simulatedNow = LocalDateTime.of(booking.getDate(), booking.getStartTime()).plusMinutes(16);
        List<Booking> marked = markNoShowAndPromoteSingle(booking, simulatedNow);
        return new NoShowSweepResult(List.of(booking), marked);
    }

    private List<Booking> markNoShowAndPromoteSingle(Booking booking, LocalDateTime simulatedNow) {
        if (!booking.isNoShowExpired(simulatedNow)) {
            return Collections.emptyList();
        }
        booking.setStatus(BookingStatus.NO_SHOW);
        List<Booking> promoted = tryPromoteWaitlist();
        persistSafe();
        return promoted;
    }

    private List<Booking> markNoShowAndPromote(Booking booking) {
        booking.setStatus(BookingStatus.NO_SHOW);
        return tryPromoteWaitlist();
    }

    /**
     * Result summary for a no-show sweep pass.
     */
    public static class NoShowSweepResult {
        private final List<Booking> noShowBookings;
        private final List<Booking> promotedBookings;

        public NoShowSweepResult(List<Booking> noShowBookings, List<Booking> promotedBookings) {
            this.noShowBookings = noShowBookings;
            this.promotedBookings = promotedBookings;
        }

        public List<Booking> getNoShowBookings() {
            return noShowBookings;
        }

        public List<Booking> getPromotedBookings() {
            return promotedBookings;
        }
    }

    /**
     * Enqueues a student request into the strict FIFO ArrayDeque waitlist.
     *
     * @param studentId              student ID
     * @param requiredTag            software tag required
     * @param preferredWorkstationId optional preferred station ID
     * @param date                   desired booking date
     * @param desiredStart           desired start time
     * @param durationMinutes        requested duration in minutes
     * @return operation result
     */
    public OperationResult joinWaitlist(
            String studentId,
            String requiredTag,
            String preferredWorkstationId,
            LocalDate date,
            LocalTime desiredStart,
            int durationMinutes) {

        String studentErr = ValidationUtil.validateStudentId(studentId);
        if (studentErr != null) {
            return OperationResult.error(studentErr);
        }
        if (date == null || desiredStart == null) {
            return OperationResult.error("Date and desired start time are required.");
        }
        if (durationMinutes < ValidationUtil.MIN_BOOKING_MINUTES || durationMinutes > 180) {
            return OperationResult.error("Waitlist duration must be between 30 and 180 minutes.");
        }
        LocalTime desiredEnd = desiredStart.plusMinutes(durationMinutes);
        if (desiredStart.isBefore(ValidationUtil.LIBRARY_OPEN) || desiredEnd.isAfter(ValidationUtil.LIBRARY_CLOSE)) {
            return OperationResult.error("Desired slot must stay within library hours (08:00 - 20:00).");
        }
        String prefId = preferredWorkstationId == null ? "" : preferredWorkstationId.trim().toUpperCase();
        if (!prefId.isEmpty() && getWorkstation(prefId) == null) {
            return OperationResult.error("Preferred workstation not found: " + prefId);
        }

        WaitlistEntry entry = new WaitlistEntry(
                ValidationUtil.generateId("WL"),
                studentId.trim(),
                (requiredTag == null || requiredTag.isBlank()) ? "Any" : requiredTag.trim(),
                prefId,
                date,
                desiredStart,
                durationMinutes,
                LocalDateTime.now(),
                WaitlistStatus.WAITING,
                "",
                false);
        waitlist.offer(entry);
        waitlistHistory.add(entry);
        persistSafe();
        return OperationResult.ok("Added " + entry.getStudentId() + " to FIFO waitlist (#"
                + waitlist.size() + " in queue, ID: " + entry.getEntryId() + ").", null);
    }

    /**
     * Cancels a waiting entry in the FIFO queue.
     *
     * @param entryId waitlist entry ID
     * @return operation result
     */
    public OperationResult cancelWaitlistEntry(String entryId) {
        Iterator<WaitlistEntry> it = waitlist.iterator();
        while (it.hasNext()) {
            WaitlistEntry entry = it.next();
            if (entry.getEntryId().equals(entryId)) {
                it.remove();
                entry.setStatus(WaitlistStatus.CANCELLED);
                persistSafe();
                return OperationResult.ok("Waitlist request " + entryId + " cancelled.", null);
            }
        }
        return OperationResult.error("Active waitlist entry not found: " + entryId);
    }

    /**
     * Scans the FIFO ArrayDeque waitlist in strict insertion order and promotes any earliest
     * eligible entries that now have an available, conflict-free matching workstation.
     *
     * @return list of newly created bookings from promoted entries
     */
    public List<Booking> tryPromoteWaitlist() {
        List<Booking> promoted = new ArrayList<>();
        if (waitlist.isEmpty()) {
            return promoted;
        }

        Iterator<WaitlistEntry> it = waitlist.iterator();
        List<Workstation> sortedStations = getAllWorkstationsSorted();

        while (it.hasNext()) {
            WaitlistEntry entry = it.next();
            if (entry.getStatus() != WaitlistStatus.WAITING) {
                it.remove();
                continue;
            }
            Workstation matched = findEligibleStationForWaitlist(entry, sortedStations);
            if (matched != null) {
                LocalTime start = entry.getDesiredStart();
                LocalTime end = entry.getDesiredEnd();
                Booking promotedBooking = new Booking(
                        ValidationUtil.generateId("BK"),
                        entry.getStudentId(),
                        matched.getId(),
                        entry.getDate(),
                        start,
                        end,
                        BookingStatus.RESERVED,
                        entry.getRequiredTag(),
                        LocalDateTime.now(),
                        null,
                        false);
                putBookingDirect(promotedBooking);
                entry.setStatus(WaitlistStatus.PROMOTED);
                entry.setPromotedBookingId(promotedBooking.getBookingId());
                it.remove();
                promoted.add(promotedBooking);
            }
        }
        if (!promoted.isEmpty()) {
            persistSafe();
        }
        return promoted;
    }

    private Workstation findEligibleStationForWaitlist(WaitlistEntry entry, List<Workstation> sortedStations) {
        LocalTime start = entry.getDesiredStart();
        LocalTime end = entry.getDesiredEnd();
        if (start.isBefore(ValidationUtil.LIBRARY_OPEN) || end.isAfter(ValidationUtil.LIBRARY_CLOSE)) {
            return null;
        }
        String prefId = entry.getPreferredWorkstationId();
        if (!prefId.isEmpty()) {
            Workstation pref = getWorkstation(prefId);
            if (pref != null && pref.isOperational()
                    && pref.supportsSoftware(entry.getRequiredTag())
                    && entry.getDurationMinutes() <= pref.getMaxAllowedMinutes(start)
                    && !hasConflict(pref.getId(), entry.getDate(), start, end)) {
                return pref;
            }
            return null;
        }
        for (Workstation ws : sortedStations) {
            if (ws.isOperational()
                    && ws.supportsSoftware(entry.getRequiredTag())
                    && entry.getDurationMinutes() <= ws.getMaxAllowedMinutes(start)
                    && !hasConflict(ws.getId(), entry.getDate(), start, end)) {
                return ws;
            }
        }
        return null;
    }

    /**
     * Determines the visual state of an hourly block [hourStart, hourStart+1h) on a workstation.
     *
     * @param stationId workstation ID
     * @param date      target date
     * @param hour      hour of day (8..19)
     * @param now       current reference timestamp
     * @return visual slot state
     */
    public TimelineSlotState getTimelineSlotState(String stationId, LocalDate date, int hour, LocalDateTime now) {
        Workstation ws = getWorkstation(stationId);
        if (ws == null || !ws.isOperational()) {
            return TimelineSlotState.MAINTENANCE;
        }
        LocalTime blockStart = LocalTime.of(hour, 0);
        LocalTime blockEnd = blockStart.plusHours(1);
        List<Booking> list = bookingsByStation.getOrDefault(ws.getId(), Collections.emptyList());

        boolean hasBooked = false;
        for (Booking b : list) {
            if (b.conflictsWith(date, blockStart, blockEnd)) {
                if (b.isInGracePeriod(now)) {
                    return TimelineSlotState.GRACE_PERIOD;
                }
                hasBooked = true;
            }
        }
        return hasBooked ? TimelineSlotState.BOOKED : TimelineSlotState.AVAILABLE;
    }

    /**
     * Finds the first active booking overlapping the given hourly block on a workstation.
     *
     * @param stationId workstation ID
     * @param date      target date
     * @param hour      hour of day
     * @return overlapping Booking or null
     */
    public Booking getBookingAtHour(String stationId, LocalDate date, int hour) {
        LocalTime blockStart = LocalTime.of(hour, 0);
        LocalTime blockEnd = blockStart.plusHours(1);
        for (Booking b : bookingsByStation.getOrDefault(stationId.toUpperCase(), Collections.emptyList())) {
            if (b.conflictsWith(date, blockStart, blockEnd)) {
                return b;
            }
        }
        return null;
    }

    public Workstation getWorkstation(String stationId) {
        if (stationId == null) {
            return null;
        }
        return stations.get(stationId.trim().toUpperCase());
    }

    public Booking getBooking(String bookingId) {
        return bookingsById.get(bookingId);
    }

    public List<Workstation> getAllWorkstationsSorted() {
        List<Workstation> list = new ArrayList<>(stations.values());
        list.sort(Comparator.comparing(Workstation::getZone).thenComparing(Workstation::getId));
        return list;
    }

    public List<Booking> getAllBookingsSorted() {
        List<Booking> list = new ArrayList<>(bookingsById.values());
        list.sort(Comparator.comparing(Booking::getDate).reversed()
                .thenComparing(Booking::getStartTime)
                .thenComparing(Booking::getWorkstationId));
        return list;
    }

    public List<Booking> getBookingsForStation(String stationId) {
        return Collections.unmodifiableList(
                bookingsByStation.getOrDefault(stationId.toUpperCase(), Collections.emptyList()));
    }

    public List<WaitlistEntry> getActiveWaitlistInOrder() {
        return new ArrayList<>(waitlist);
    }

    public List<WaitlistEntry> getAllWaitlistHistory() {
        return Collections.unmodifiableList(waitlistHistory);
    }

    public Set<String> getAllZones() {
        Set<String> zones = new TreeSet<>();
        for (Workstation ws : stations.values()) {
            zones.add(ws.getZone());
        }
        return zones;
    }

    public Set<String> getAllSoftwareTags() {
        Set<String> tags = new TreeSet<>();
        for (Workstation ws : stations.values()) {
            tags.addAll(ws.getSoftwareTags());
        }
        return tags;
    }

    public int getTotalWorkstations() {
        return stations.size();
    }

    public int getAvailableWorkstationsCount() {
        int count = 0;
        for (Workstation ws : stations.values()) {
            if (ws.isOperational()) {
                count++;
            }
        }
        return count;
    }

    public int getMaintenanceWorkstationsCount() {
        return getTotalWorkstations() - getAvailableWorkstationsCount();
    }

    public int getCurrentlyBookedStationsCount(LocalDate date, LocalTime time) {
        int count = 0;
        for (Workstation ws : stations.values()) {
            if (!ws.isOperational()) {
                continue;
            }
            for (Booking b : bookingsByStation.getOrDefault(ws.getId(), Collections.emptyList())) {
                if (b.getDate().equals(date) && b.getStatus().occupiesSlot()
                        && !time.isBefore(b.getStartTime()) && time.isBefore(b.getEndTime())) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    public int getActiveBookingsCount() {
        int count = 0;
        for (Booking b : bookingsById.values()) {
            if (b.getStatus().occupiesSlot()) {
                count++;
            }
        }
        return count;
    }

    public int getPendingWaitlistCount() {
        return waitlist.size();
    }

    public int getBookingsCountForDate(LocalDate date) {
        int count = 0;
        for (Booking b : bookingsById.values()) {
            if (b.getDate().equals(date)) {
                count++;
            }
        }
        return count;
    }

    private void persistSafe() {
        if (dataStore != null) {
            dataStore.saveAll(this);
        }
    }
}
