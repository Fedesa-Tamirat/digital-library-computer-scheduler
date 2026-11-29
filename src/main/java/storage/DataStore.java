package storage;

import model.Booking;
import model.Enums.BookingStatus;
import model.Enums.StationStatus;
import model.Enums.WaitlistStatus;
import model.GeneralPc;
import model.SpecializedStation;
import model.WaitlistEntry;
import model.Workstation;
import service.SchedulingEngine;
import util.ValidationUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Handles structured CSV persistence for workstations, bookings, and FIFO waitlist entries,
 * and seeds realistic library demonstration records on first launch.
 */
public class DataStore {

    private final Path dataDir;
    private final Path stationsFile;
    private final Path bookingsFile;
    private final Path waitlistFile;

    /**
     * Creates a DataStore backed by the default {@code data/} directory.
     */
    public DataStore() {
        this(Paths.get("data"));
    }

    /**
     * Creates a DataStore backed by a custom directory (useful for isolated testing).
     *
     * @param dataDir directory path for CSV persistence files
     */
    public DataStore(Path dataDir) {
        this.dataDir = dataDir;
        this.stationsFile = dataDir.resolve("workstations.csv");
        this.bookingsFile = dataDir.resolve("bookings.csv");
        this.waitlistFile = dataDir.resolve("waitlist.csv");
    }

    /**
     * Loads persisted data if present; otherwise seeds realistic demonstration data.
     *
     * @param engine scheduling engine to populate
     */
    public void loadOrSeed(SchedulingEngine engine) {
        engine.clearAll();
        if (Files.exists(stationsFile)) {
            loadAll(engine);
        } else {
            seedDemoData(engine);
            saveAll(engine);
        }
    }

    /**
     * Resets the system back to the initial demonstration dataset and persists it.
     *
     * @param engine scheduling engine to reset
     */
    public void resetToDemoData(SchedulingEngine engine) {
        engine.clearAll();
        seedDemoData(engine);
        saveAll(engine);
    }

    /**
     * Persists all workstations, bookings, and waitlist entries to CSV files.
     *
     * @param engine scheduling engine state to serialize
     */
    public synchronized void saveAll(SchedulingEngine engine) {
        try {
            Files.createDirectories(dataDir);
            saveWorkstations(engine.getAllWorkstationsSorted());
            saveBookings(engine.getAllBookingsSorted());
            saveWaitlist(engine.getAllWaitlistHistory());
        } catch (IOException e) {
            System.err.println("Failed to save persistent data: " + e.getMessage());
        }
    }

    private void saveWorkstations(List<Workstation> stations) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("id,category,name,zone,status,hardwareSpec,gpuTier,softwareTags,sampleData\n");
        for (Workstation ws : stations) {
            String gpuTier = (ws instanceof SpecializedStation) ? ((SpecializedStation) ws).getGpuTier() : "";
            String tagsJoined = String.join(";", ws.getSoftwareTags());
            sb.append(ValidationUtil.csvEscape(ws.getId())).append(",")
                    .append(ValidationUtil.csvEscape(ws.getCategoryLabel())).append(",")
                    .append(ValidationUtil.csvEscape(ws.getName())).append(",")
                    .append(ValidationUtil.csvEscape(ws.getZone())).append(",")
                    .append(ws.getStatus().name()).append(",")
                    .append(ValidationUtil.csvEscape(ws.getHardwareSpec())).append(",")
                    .append(ValidationUtil.csvEscape(gpuTier)).append(",")
                    .append(ValidationUtil.csvEscape(tagsJoined)).append(",")
                    .append(ws.isSampleData()).append("\n");
        }
        Files.writeString(stationsFile, sb.toString(), StandardCharsets.UTF_8);
    }

    private void saveBookings(List<Booking> bookings) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("bookingId,studentId,workstationId,date,startTime,endTime,status,requiredSoftware,createdAt,checkedInAt,sampleData\n");
        for (Booking b : bookings) {
            sb.append(ValidationUtil.csvEscape(b.getBookingId())).append(",")
                    .append(ValidationUtil.csvEscape(b.getStudentId())).append(",")
                    .append(ValidationUtil.csvEscape(b.getWorkstationId())).append(",")
                    .append(b.getDate().toString()).append(",")
                    .append(b.getStartTime().format(ValidationUtil.TIME_FMT)).append(",")
                    .append(b.getEndTime().format(ValidationUtil.TIME_FMT)).append(",")
                    .append(b.getStatus().name()).append(",")
                    .append(ValidationUtil.csvEscape(b.getRequiredSoftware())).append(",")
                    .append(b.getCreatedAt().toString()).append(",")
                    .append(b.getCheckedInAt() == null ? "" : b.getCheckedInAt().toString()).append(",")
                    .append(b.isSampleData()).append("\n");
        }
        Files.writeString(bookingsFile, sb.toString(), StandardCharsets.UTF_8);
    }

    private void saveWaitlist(List<WaitlistEntry> entries) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("entryId,studentId,requiredTag,preferredWorkstationId,date,desiredStart,durationMinutes,createdAt,status,promotedBookingId,sampleData\n");
        for (WaitlistEntry w : entries) {
            sb.append(ValidationUtil.csvEscape(w.getEntryId())).append(",")
                    .append(ValidationUtil.csvEscape(w.getStudentId())).append(",")
                    .append(ValidationUtil.csvEscape(w.getRequiredTag())).append(",")
                    .append(ValidationUtil.csvEscape(w.getPreferredWorkstationId())).append(",")
                    .append(w.getDate().toString()).append(",")
                    .append(w.getDesiredStart().format(ValidationUtil.TIME_FMT)).append(",")
                    .append(w.getDurationMinutes()).append(",")
                    .append(w.getCreatedAt().toString()).append(",")
                    .append(w.getStatus().name()).append(",")
                    .append(ValidationUtil.csvEscape(w.getPromotedBookingId())).append(",")
                    .append(w.isSampleData()).append("\n");
        }
        Files.writeString(waitlistFile, sb.toString(), StandardCharsets.UTF_8);
    }

    private void loadAll(SchedulingEngine engine) {
        try {
            if (Files.exists(stationsFile)) {
                List<String> lines = Files.readAllLines(stationsFile, StandardCharsets.UTF_8);
                for (int i = 1; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.isEmpty()) continue;
                    List<String> cols = ValidationUtil.parseCsvLine(line);
                    if (cols.size() < 9) continue;
                    String id = cols.get(0);
                    String category = cols.get(1);
                    String name = cols.get(2);
                    String zone = cols.get(3);
                    StationStatus status = StationStatus.valueOf(cols.get(4));
                    String hwSpec = cols.get(5);
                    String gpuTier = cols.get(6);
                    List<String> tags = ValidationUtil.parseTags(cols.get(7));
                    boolean sample = Boolean.parseBoolean(cols.get(8));

                    Workstation ws = "SpecializedStation".equalsIgnoreCase(category)
                            ? new SpecializedStation(id, name, zone, status, hwSpec, tags, gpuTier, sample)
                            : new GeneralPc(id, name, zone, status, hwSpec, tags, sample);
                    engine.putWorkstationDirect(ws);
                }
            }

            if (Files.exists(bookingsFile)) {
                List<String> lines = Files.readAllLines(bookingsFile, StandardCharsets.UTF_8);
                for (int i = 1; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.isEmpty()) continue;
                    List<String> cols = ValidationUtil.parseCsvLine(line);
                    if (cols.size() < 11) continue;
                    Booking b = new Booking(
                            cols.get(0),
                            cols.get(1),
                            cols.get(2),
                            LocalDate.parse(cols.get(3)),
                            ValidationUtil.parseTime(cols.get(4)),
                            ValidationUtil.parseTime(cols.get(5)),
                            BookingStatus.valueOf(cols.get(6)),
                            cols.get(7),
                            LocalDateTime.parse(cols.get(8)),
                            cols.get(9).isEmpty() ? null : LocalDateTime.parse(cols.get(9)),
                            Boolean.parseBoolean(cols.get(10)));
                    engine.putBookingDirect(b);
                }
            }

            if (Files.exists(waitlistFile)) {
                List<String> lines = Files.readAllLines(waitlistFile, StandardCharsets.UTF_8);
                for (int i = 1; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.isEmpty()) continue;
                    List<String> cols = ValidationUtil.parseCsvLine(line);
                    if (cols.size() < 11) continue;
                    WaitlistEntry entry = new WaitlistEntry(
                            cols.get(0),
                            cols.get(1),
                            cols.get(2),
                            cols.get(3),
                            LocalDate.parse(cols.get(4)),
                            ValidationUtil.parseTime(cols.get(5)),
                            Integer.parseInt(cols.get(6)),
                            LocalDateTime.parse(cols.get(7)),
                            WaitlistStatus.valueOf(cols.get(8)),
                            cols.get(9),
                            Boolean.parseBoolean(cols.get(10)));
                    engine.putWaitlistDirect(entry);
                }
            }
        } catch (Exception e) {
            System.err.println("Error loading persisted data; re-seeding demo data: " + e.getMessage());
            engine.clearAll();
            seedDemoData(engine);
            saveAll(engine);
        }
    }

    /**
     * Seeds 12 workstations across 3 zones, 30 realistic bookings (marked sampleData=true),
     * and 3 FIFO waitlist requests so the application launches fully populated.
     *
     * @param engine scheduling engine to populate
     */
    public void seedDemoData(SchedulingEngine engine) {
        // 12 workstations across 3 zones (Zone A, Zone B, Zone C)
        engine.putWorkstationDirect(new GeneralPc(
                "PC-01", "North Quiet 01", "Zone A - Quiet Study", StationStatus.AVAILABLE,
                "Intel i5-13400 / 16GB RAM / 512GB SSD",
                Arrays.asList("Browser", "MS Office", "MATLAB"), true));
        engine.putWorkstationDirect(new GeneralPc(
                "PC-02", "North Quiet 02", "Zone A - Quiet Study", StationStatus.AVAILABLE,
                "Intel i5-13400 / 16GB RAM / 512GB SSD",
                Arrays.asList("Browser", "MS Office", "PDF Reader"), true));
        engine.putWorkstationDirect(new GeneralPc(
                "PC-03", "North Quiet 03", "Zone A - Quiet Study", StationStatus.AVAILABLE,
                "Intel i5-13400 / 16GB RAM / 512GB SSD",
                Arrays.asList("Browser", "MS Office", "SPSS"), true));
        engine.putWorkstationDirect(new GeneralPc(
                "PC-04", "North Quiet 04", "Zone A - Quiet Study", StationStatus.AVAILABLE,
                "Intel i5-13400 / 16GB RAM / 512GB SSD",
                Arrays.asList("Browser", "MS Office", "LaTeX"), true));

        engine.putWorkstationDirect(new SpecializedStation(
                "LAB-01", "Engineering Sim 01", "Zone B - Engineering Lab", StationStatus.AVAILABLE,
                "Intel i7-14700 / 32GB RAM / 1TB NVMe",
                Arrays.asList("MATLAB", "Simulink", "Python IDE"), "RTX 4070 Lab", true));
        engine.putWorkstationDirect(new SpecializedStation(
                "LAB-02", "CAD Design 02", "Zone B - Engineering Lab", StationStatus.AVAILABLE,
                "Intel i7-14700 / 32GB RAM / 1TB NVMe",
                Arrays.asList("CAD", "AutoCAD", "SolidWorks"), "RTX 4070 Lab", true));
        engine.putWorkstationDirect(new SpecializedStation(
                "LAB-03", "Computational 03", "Zone B - Engineering Lab", StationStatus.AVAILABLE,
                "Intel i7-14700 / 32GB RAM / 1TB NVMe",
                Arrays.asList("MATLAB", "CAD", "ANSYS"), "RTX 4070 Lab", true));
        engine.putWorkstationDirect(new SpecializedStation(
                "LAB-04", "High-Memory CAD 04", "Zone B - Engineering Lab", StationStatus.MAINTENANCE,
                "Intel i9-14900 / 64GB RAM / 2TB NVMe",
                Arrays.asList("CAD", "Blender", "MATLAB"), "RTX 4080 Pro", true));

        engine.putWorkstationDirect(new SpecializedStation(
                "DEV-01", "Java & CS Studio 01", "Zone C - CS & Media Studio", StationStatus.AVAILABLE,
                "Ryzen 9 7900 / 32GB RAM / 1TB NVMe",
                Arrays.asList("IDE", "IntelliJ IDEA", "VS Code", "Java JDK"), "RTX 4060 Studio", true));
        engine.putWorkstationDirect(new SpecializedStation(
                "DEV-02", "Data & Cloud 02", "Zone C - CS & Media Studio", StationStatus.AVAILABLE,
                "Ryzen 9 7900 / 32GB RAM / 1TB NVMe",
                Arrays.asList("IDE", "Python IDE", "VS Code", "Docker"), "RTX 4060 Studio", true));
        engine.putWorkstationDirect(new GeneralPc(
                "DEV-03", "CS General 03", "Zone C - CS & Media Studio", StationStatus.AVAILABLE,
                "Intel i5-13400 / 16GB RAM / 512GB SSD",
                Arrays.asList("IDE", "VS Code", "MS Office", "Browser"), true));
        engine.putWorkstationDirect(new GeneralPc(
                "DEV-04", "Media Terminal 04", "Zone C - CS & Media Studio", StationStatus.MAINTENANCE,
                "Intel i5-12400 / 16GB RAM / 512GB SSD",
                Arrays.asList("Browser", "MS Office", "SPSS"), true));

        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);
        LocalDate twoDaysAgo = today.minusDays(2);

        List<Booking> sampleBookings = new ArrayList<>();
        // Today's 18 non-overlapping bookings across stations (leaving PC-01 morning open for interactive demo)
        sampleBookings.add(sampleBooking("BK-S001", "STU-2041", "PC-01", today, 14, 0, 15, 30, BookingStatus.RESERVED, "MS Office"));
        sampleBookings.add(sampleBooking("BK-S002", "STU-2042", "PC-01", today, 16, 0, 17, 30, BookingStatus.RESERVED, "Browser"));

        sampleBookings.add(sampleBooking("BK-S003", "STU-2043", "PC-02", today, 8, 30, 10, 0, BookingStatus.COMPLETED, "MS Office"));
        sampleBookings.add(sampleBooking("BK-S004", "STU-2044", "PC-02", today, 10, 0, 11, 30, BookingStatus.CHECKED_IN, "Browser"));
        sampleBookings.add(sampleBooking("BK-S005", "STU-2045", "PC-02", today, 13, 0, 14, 30, BookingStatus.RESERVED, "PDF Reader"));

        sampleBookings.add(sampleBooking("BK-S006", "STU-2046", "PC-03", today, 9, 0, 10, 30, BookingStatus.NO_SHOW, "SPSS"));
        sampleBookings.add(sampleBooking("BK-S007", "STU-2047", "PC-03", today, 12, 0, 13, 30, BookingStatus.RESERVED, "SPSS"));

        sampleBookings.add(sampleBooking("BK-S008", "STU-2048", "PC-04", today, 9, 0, 10, 30, BookingStatus.CHECKED_IN, "LaTeX"));
        sampleBookings.add(sampleBooking("BK-S009", "STU-2049", "PC-04", today, 14, 0, 15, 30, BookingStatus.CANCELLED, "MS Office"));
        sampleBookings.add(sampleBooking("BK-S010", "STU-2050", "PC-04", today, 16, 0, 17, 30, BookingStatus.RESERVED, "LaTeX"));

        sampleBookings.add(sampleBooking("BK-S011", "STU-3011", "LAB-01", today, 8, 0, 10, 0, BookingStatus.COMPLETED, "MATLAB"));
        sampleBookings.add(sampleBooking("BK-S012", "STU-3012", "LAB-01", today, 13, 0, 15, 30, BookingStatus.RESERVED, "MATLAB"));
        sampleBookings.add(sampleBooking("BK-S013", "STU-3013", "LAB-01", today, 16, 0, 18, 0, BookingStatus.RESERVED, "Simulink"));

        sampleBookings.add(sampleBooking("BK-S014", "STU-3014", "LAB-02", today, 9, 0, 11, 0, BookingStatus.CHECKED_IN, "CAD"));
        sampleBookings.add(sampleBooking("BK-S015", "STU-3015", "LAB-02", today, 11, 30, 13, 30, BookingStatus.RESERVED, "AutoCAD"));
        sampleBookings.add(sampleBooking("BK-S016", "STU-3016", "LAB-02", today, 15, 0, 17, 30, BookingStatus.RESERVED, "SolidWorks"));

        sampleBookings.add(sampleBooking("BK-S017", "STU-3017", "LAB-03", today, 10, 0, 12, 0, BookingStatus.NO_SHOW, "MATLAB"));
        sampleBookings.add(sampleBooking("BK-S018", "STU-3018", "LAB-03", today, 14, 0, 16, 30, BookingStatus.RESERVED, "CAD"));

        sampleBookings.add(sampleBooking("BK-S019", "STU-4001", "DEV-01", today, 9, 0, 11, 30, BookingStatus.CHECKED_IN, "IDE"));
        sampleBookings.add(sampleBooking("BK-S020", "STU-4002", "DEV-01", today, 13, 0, 15, 0, BookingStatus.RESERVED, "IntelliJ IDEA"));
        sampleBookings.add(sampleBooking("BK-S021", "STU-4003", "DEV-02", today, 10, 0, 12, 30, BookingStatus.CHECKED_IN, "Python IDE"));
        sampleBookings.add(sampleBooking("BK-S022", "STU-4004", "DEV-02", today, 15, 0, 17, 0, BookingStatus.RESERVED, "Docker"));
        sampleBookings.add(sampleBooking("BK-S023", "STU-4005", "DEV-03", today, 11, 0, 12, 30, BookingStatus.RESERVED, "IDE"));

        // Historical bookings from yesterday and two days ago (bringing total sample records to 30)
        sampleBookings.add(sampleBooking("BK-S024", "STU-2041", "PC-01", yesterday, 10, 0, 11, 30, BookingStatus.COMPLETED, "MATLAB"));
        sampleBookings.add(sampleBooking("BK-S025", "STU-3012", "LAB-01", yesterday, 11, 0, 13, 30, BookingStatus.COMPLETED, "MATLAB"));
        sampleBookings.add(sampleBooking("BK-S026", "STU-3014", "LAB-02", yesterday, 14, 0, 16, 30, BookingStatus.COMPLETED, "CAD"));
        sampleBookings.add(sampleBooking("BK-S027", "STU-4001", "DEV-01", yesterday, 15, 0, 17, 30, BookingStatus.NO_SHOW, "IDE"));
        sampleBookings.add(sampleBooking("BK-S028", "STU-2046", "PC-03", twoDaysAgo, 9, 0, 10, 30, BookingStatus.COMPLETED, "SPSS"));
        sampleBookings.add(sampleBooking("BK-S029", "STU-3017", "LAB-03", twoDaysAgo, 13, 0, 15, 0, BookingStatus.CANCELLED, "CAD"));
        sampleBookings.add(sampleBooking("BK-S030", "STU-4003", "DEV-02", twoDaysAgo, 10, 0, 12, 30, BookingStatus.COMPLETED, "Python IDE"));

        for (Booking b : sampleBookings) {
            engine.putBookingDirect(b);
        }

        // Sample FIFO waitlist entries
        engine.putWaitlistDirect(new WaitlistEntry(
                "WL-S001", "STU-5011", "CAD", "LAB-02", today, LocalTime.of(9, 0), 90,
                LocalDateTime.now().minusMinutes(25), WaitlistStatus.WAITING, "", true));
        engine.putWaitlistDirect(new WaitlistEntry(
                "WL-S002", "STU-5012", "MATLAB", "", today, LocalTime.of(13, 0), 120,
                LocalDateTime.now().minusMinutes(18), WaitlistStatus.WAITING, "", true));
        engine.putWaitlistDirect(new WaitlistEntry(
                "WL-S003", "STU-5013", "IDE", "DEV-01", today, LocalTime.of(13, 0), 90,
                LocalDateTime.now().minusMinutes(10), WaitlistStatus.WAITING, "", true));
    }

    private Booking sampleBooking(
            String id,
            String studentId,
            String stationId,
            LocalDate date,
            int sh, int sm,
            int eh, int em,
            BookingStatus status,
            String software) {
        LocalTime start = LocalTime.of(sh, sm);
        LocalTime end = LocalTime.of(eh, em);
        LocalDateTime created = LocalDateTime.of(date, start).minusHours(2);
        LocalDateTime checkedIn = (status == BookingStatus.CHECKED_IN || status == BookingStatus.COMPLETED)
                ? LocalDateTime.of(date, start).plusMinutes(4)
                : null;
        return new Booking(id, studentId, stationId, date, start, end, status, software, created, checkedIn, true);
    }
}
