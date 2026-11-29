# Digital Library Computer Scheduling System

A Java Object-Oriented Programming (CS 2010) desktop application built with **Java Swing**, **OOP domain modeling**, **HashMap-indexed scheduling**, **ArrayDeque FIFO waitlist automation**, and **CSV data persistence**.

---

## Features Implemented

- **Dashboard Overview**: Live KPI cards (total, available, currently booked, maintenance, active bookings, pending waitlist), today's activity summary, Java2D workstation utilization bar chart, booking lifecycle distribution chart, and recent activity feed.
- **Interactive Schedule Timeline**: Hourly matrix (`08:00–20:00`) across all workstations with color-coded slots (**Green** = Available, **Blue** = Booked, **Amber** = 15-minute Grace Period, **Gray** = Maintenance), zone/software filters, and one-click slot reservation or inspection.
- **Workstation Management**: Register, edit, toggle `AVAILABLE` / `MAINTENANCE`, search/filter by zone/category/software tag, and delete workstations with active-booking safeguards.
- **Conflict-Free Booking & Smart Conflict Advisor**: Enforces library hours (`08:00–20:00`), strict overlap detection (`newStart.isBefore(existingEnd) && newEnd.isAfter(existingStart)`) allowing back-to-back bookings, polymorphic duration caps (`GeneralPc` 90m peak / 120m off-peak vs `SpecializedStation` 180m), and automatic suggestions for the nearest free slot + alternative workstation with matching software tags.
- **15-Minute Grace Check-In & No-Show Release**: Students check in within 15 minutes of start time; unconfirmed bookings transition to `NO_SHOW`, immediately releasing the workstation and triggering waitlist promotion. Includes a **Simulate +16m No-Show** button for demonstration.
- **FIFO Waitlist Queue (`ArrayDeque`)**: Enqueues student requests in strict First-In, First-Out order and automatically promotes the earliest eligible request on booking cancellation, no-show release, or maintenance recovery.
- **Analytics & CSV Export**: Per-workstation utilization percentage, peak booking hours chart, software demand chart, no-show rate metrics, and UTF-8 CSV report export.
- **Persistent CSV Storage & Demo Seeding**: Automatically seeds **12 workstations across 3 zones**, **30 sample bookings**, and **3 waitlist entries** on first launch (`data/` folder), clearly badged as `Sample` vs `Live`, and persists all mutations across restarts.

---

## Project Architecture & UML Class Diagram

```text
src/
├── main/java/
│   ├── model/
│   │   ├── Enums.java               (StationStatus, BookingStatus, WaitlistStatus, TimelineSlotState)
│   │   ├── Workstation.java         (Abstract base class)
│   │   ├── GeneralPc.java           (Subclass: 90m peak / 120m off-peak cap)
│   │   ├── SpecializedStation.java  (Subclass: GPU tier, 180m cap)
│   │   ├── Booking.java             (Overlap & 15-min grace logic)
│   │   └── WaitlistEntry.java       (FIFO queue request entity)
│   ├── service/
│   │   ├── SchedulingEngine.java    (HashMap lookups, Smart Conflict Advisor, ArrayDeque FIFO waitlist)
│   │   └── AnalyticsService.java    (Utilization %, peak hours, software demand, CSV export)
│   ├── storage/
│   │   └── DataStore.java           (CSV load/save & 12-station / 30-booking demo seeder)
│   ├── ui/
│   │   ├── Theme.java               (Navy/light palette, rounded cards, status badges)
│   │   ├── MainDashboardFrame.java  (Main Swing window, sidebar navigation, toast bar)
│   │   ├── DashboardPanel.java      (KPIs, Java2D charts, recent activity)
│   │   ├── TimelineGridPanel.java   (Color-coded hourly matrix & one-click slot booking)
│   │   ├── WorkstationsPanel.java   (Station CRUD & maintenance toggle)
│   │   ├── BookingsPanel.java       (Reservation form, check-in, no-show simulation)
│   │   ├── ConflictDialog.java      (Smart Conflict Advisor dialog)
│   │   ├── WaitlistPanel.java       (ArrayDeque FIFO viewer & enrollment)
│   │   └── AnalyticsPanel.java      (Metrics, charts, CSV export)
│   └── util/
│       └── ValidationUtil.java      (Input guards, time-window checks, CSV escaping, ID generator)
└── test/java/
    └── VerificationTestSuite.java   (Automated TC-01 through TC-08 test runner)
```

```mermaid
classDiagram
    class Workstation {
        <<abstract>>
        -String id
        -String name
        -String zone
        -StationStatus status
        -String hardwareSpec
        -List~String~ softwareTags
        +getCategoryLabel()* String
        +getMaxAllowedMinutes()* int
        +getMaxAllowedMinutes(LocalTime) int
        +supportsSoftware(String) boolean
        +isOperational() boolean
    }
    class GeneralPc {
        +getCategoryLabel() String
        +getMaxAllowedMinutes() int
        +getMaxAllowedMinutes(LocalTime) int
    }
    class SpecializedStation {
        -String gpuTier
        +getCategoryLabel() String
        +getMaxAllowedMinutes() int
    }
    class Booking {
        -String bookingId
        -String studentId
        -String workstationId
        -LocalDate date
        -LocalTime startTime
        -LocalTime endTime
        -BookingStatus status
        +conflictsWith(LocalDate, LocalTime, LocalTime) boolean
        +isInGracePeriod(LocalDateTime) boolean
        +isNoShowExpired(LocalDateTime) boolean
    }
    class WaitlistEntry {
        -String entryId
        -String studentId
        -String requiredTag
        -LocalDate date
        -LocalTime desiredStart
        -int durationMinutes
        -WaitlistStatus status
    }
    class SchedulingEngine {
        -Map~String, Workstation~ stations
        -Map~String, List~Booking~~ bookingsByStation
        -Map~String, Booking~ bookingsById
        -Queue~WaitlistEntry~ waitlist
        +createBooking(...) OperationResult
        +checkInBooking(String, LocalDateTime) OperationResult
        +cancelBooking(String) OperationResult
        +processNoShows(LocalDateTime) NoShowSweepResult
        +joinWaitlist(...) OperationResult
        +tryPromoteWaitlist() List~Booking~
    }
    class AnalyticsService {
        +generateReport(SchedulingEngine, LocalDate) AnalyticsReport
        +exportReportToCsv(AnalyticsReport, Path) void
    }
    class DataStore {
        +loadOrSeed(SchedulingEngine) void
        +saveAll(SchedulingEngine) void
        +seedDemoData(SchedulingEngine) void
    }

    Workstation <|-- GeneralPc
    Workstation <|-- SpecializedStation
    SchedulingEngine o-- Workstation
    SchedulingEngine o-- Booking
    SchedulingEngine o-- WaitlistEntry
    SchedulingEngine --> DataStore
    AnalyticsService ..> SchedulingEngine
```

---

## Build & Run Instructions

### Option 1: Using Maven (Recommended when Maven is installed)
```bash
mvn compile
mvn exec:java
```

### Option 2: Using Pure JDK 17+ (Zero External Dependencies)
On Windows PowerShell:
```powershell
New-Item -ItemType Directory -Force -Path target\classes | Out-Null
$files = Get-ChildItem -Path src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d target\classes $files
java -cp target\classes ui.MainDashboardFrame
```
Or simply double-click `run.bat` if `javac`/`java` are on your `PATH`.

---

## Running Automated Verification Tests (TC-01 to TC-08)

```powershell
New-Item -ItemType Directory -Force -Path target\classes,target\test-classes | Out-Null
$files = Get-ChildItem -Path src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d target\classes $files
javac --release 17 -encoding UTF-8 -cp target\classes -d target\test-classes src\test\java\VerificationTestSuite.java
java -cp "target\classes;target\test-classes" VerificationTestSuite
```

| Test ID | Scenario Verified |
| --- | --- |
| **TC-01** | Successful booking (`PC-01`, `10:00–11:30`, `RESERVED` status, timeline blue, CSV persisted) |
| **TC-02** | Back-to-back booking (`11:30–12:30` immediately following `10:00–11:30`) |
| **TC-03** | Overlapping booking rejection + Smart Conflict Advisor (`12:30–13:30` on `PC-01` & alternative `MATLAB` station) |
| **TC-04** | `MAINTENANCE` workstation booking rejection |
| **TC-05** | 16-minute no-show expiration (`NO_SHOW`) + strict FIFO `ArrayDeque` waitlist promotion |
| **TC-06** | Validation of empty student ID, reversed interval (`14:00–13:00`), peak cap overflow, and library closing hours |
| **TC-07** | Utilization %, peak hour ranking, no-show metrics, and CSV report export |
| **TC-08** | Full state reload across simulated application restart |

---

## Key OOP Design Decisions (Presentation Defense Notes)

1. **Polymorphism (`Workstation` hierarchy)**: `GeneralPc` overrides `getMaxAllowedMinutes(LocalTime)` to enforce a 90-minute peak cap (`09:00–17:00`) and 120-minute off-peak cap, while `SpecializedStation` allows 180-minute engineering/CAD sessions and adds `gpuTier` metadata. `SchedulingEngine` operates on the `Workstation` abstraction without branching on concrete types.
2. **O(1) HashMap Indexing**: `stations` (`Map<String, Workstation>`) and `bookingsById` (`Map<String, Booking>`) provide constant-time lookup, while `bookingsByStation` (`Map<String, List<Booking>>`) avoids scanning unrelated stations during conflict checks.
3. **Strict Half-Open Overlap Formula**: `newStart.isBefore(existingEnd) && newEnd.isAfter(existingStart)` guarantees accurate overlap detection while allowing back-to-back sessions (`11:30` end followed by `11:30` start).
4. **FIFO Waitlist (`Queue<WaitlistEntry> = new ArrayDeque<>()`)**: Preserves insertion order so cancellations and no-show releases promote the earliest eligible student first.
5. **Strict Separation of Concerns**: All validation, scheduling, conflict resolution, waitlist promotion, and CSV persistence reside in `service/`, `storage/`, and `util/`—Swing listeners only collect inputs, invoke service methods, and refresh views.
