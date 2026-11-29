package service;

import model.Booking;
import model.Enums.BookingStatus;
import model.WaitlistEntry;
import model.Workstation;
import util.ValidationUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes utilization analytics, peak booking hour distributions, no-show rates,
 * software category demand, and exports structured summary reports to CSV.
 */
public class AnalyticsService {

    public static final int OPERATING_MINUTES_PER_DAY = 12 * 60; // 08:00 - 20:00

    /**
     * Per-workstation utilization metrics snapshot.
     */
    public static class StationUtilization {
        private final String stationId;
        private final String category;
        private final String zone;
        private final int bookedMinutes;
        private final double utilizationPercent;
        private final int activeOrCompletedCount;
        private final int noShowCount;

        public StationUtilization(
                String stationId,
                String category,
                String zone,
                int bookedMinutes,
                double utilizationPercent,
                int activeOrCompletedCount,
                int noShowCount) {
            this.stationId = stationId;
            this.category = category;
            this.zone = zone;
            this.bookedMinutes = bookedMinutes;
            this.utilizationPercent = utilizationPercent;
            this.activeOrCompletedCount = activeOrCompletedCount;
            this.noShowCount = noShowCount;
        }

        public String getStationId() {
            return stationId;
        }

        public String getCategory() {
            return category;
        }

        public String getZone() {
            return zone;
        }

        public int getBookedMinutes() {
            return bookedMinutes;
        }

        public double getUtilizationPercent() {
            return utilizationPercent;
        }

        public int getActiveOrCompletedCount() {
            return activeOrCompletedCount;
        }

        public int getNoShowCount() {
            return noShowCount;
        }
    }

    /**
     * High-level analytics report summary across all stations and bookings.
     */
    public static class AnalyticsReport {
        private final LocalDate filterDate;
        private final List<StationUtilization> stationUtilizations;
        private final Map<Integer, Integer> hourlyBookings;
        private final Map<String, Integer> softwareDemand;
        private final int totalBookings;
        private final int activeOrCompletedCount;
        private final int noShowCount;
        private final int cancelledCount;
        private final double overallUtilizationPercent;
        private final double noShowRatePercent;
        private final int peakHour;
        private final int peakHourBookings;
        private final String topSoftwareTag;

        public AnalyticsReport(
                LocalDate filterDate,
                List<StationUtilization> stationUtilizations,
                Map<Integer, Integer> hourlyBookings,
                Map<String, Integer> softwareDemand,
                int totalBookings,
                int activeOrCompletedCount,
                int noShowCount,
                int cancelledCount,
                double overallUtilizationPercent,
                double noShowRatePercent,
                int peakHour,
                int peakHourBookings,
                String topSoftwareTag) {
            this.filterDate = filterDate;
            this.stationUtilizations = stationUtilizations;
            this.hourlyBookings = hourlyBookings;
            this.softwareDemand = softwareDemand;
            this.totalBookings = totalBookings;
            this.activeOrCompletedCount = activeOrCompletedCount;
            this.noShowCount = noShowCount;
            this.cancelledCount = cancelledCount;
            this.overallUtilizationPercent = overallUtilizationPercent;
            this.noShowRatePercent = noShowRatePercent;
            this.peakHour = peakHour;
            this.peakHourBookings = peakHourBookings;
            this.topSoftwareTag = topSoftwareTag;
        }

        public LocalDate getFilterDate() {
            return filterDate;
        }

        public List<StationUtilization> getStationUtilizations() {
            return stationUtilizations;
        }

        public Map<Integer, Integer> getHourlyBookings() {
            return hourlyBookings;
        }

        public Map<String, Integer> getSoftwareDemand() {
            return softwareDemand;
        }

        public int getTotalBookings() {
            return totalBookings;
        }

        public int getActiveOrCompletedCount() {
            return activeOrCompletedCount;
        }

        public int getNoShowCount() {
            return noShowCount;
        }

        public int getCancelledCount() {
            return cancelledCount;
        }

        public double getOverallUtilizationPercent() {
            return overallUtilizationPercent;
        }

        public double getNoShowRatePercent() {
            return noShowRatePercent;
        }

        public int getPeakHour() {
            return peakHour;
        }

        public int getPeakHourBookings() {
            return peakHourBookings;
        }

        public String getTopSoftwareTag() {
            return topSoftwareTag;
        }
    }

    /**
     * Generates a complete analytics report for either a specific date or all recorded dates (when date is null).
     *
     * @param engine     scheduling engine containing workstations, bookings, and waitlist
     * @param filterDate optional date filter; null aggregates across all distinct booking dates
     * @return computed AnalyticsReport
     */
    public AnalyticsReport generateReport(SchedulingEngine engine, LocalDate filterDate) {
        List<Workstation> workstations = engine.getAllWorkstationsSorted();
        List<Booking> relevantBookings = new ArrayList<>();
        long distinctDates = 1;

        if (filterDate == null) {
            relevantBookings.addAll(engine.getAllBookingsSorted());
            distinctDates = Math.max(1, relevantBookings.stream().map(Booking::getDate).distinct().count());
        } else {
            for (Booking b : engine.getAllBookingsSorted()) {
                if (b.getDate().equals(filterDate)) {
                    relevantBookings.add(b);
                }
            }
        }

        long capacityPerStation = OPERATING_MINUTES_PER_DAY * distinctDates;

        Map<Integer, Integer> hourly = new LinkedHashMap<>();
        for (int h = 8; h < 20; h++) {
            hourly.put(h, 0);
        }

        Map<String, Integer> softwareCounts = new LinkedHashMap<>();
        int totalBookings = 0;
        int activeOrCompleted = 0;
        int noShowCount = 0;
        int cancelledCount = 0;

        for (Booking b : relevantBookings) {
            totalBookings++;
            BookingStatus st = b.getStatus();
            if (st == BookingStatus.NO_SHOW) {
                noShowCount++;
            } else if (st == BookingStatus.CANCELLED) {
                cancelledCount++;
            } else if (st.countsTowardUtilization()) {
                activeOrCompleted++;
                for (int h = 8; h < 20; h++) {
                    LocalTime hs = LocalTime.of(h, 0);
                    LocalTime he = hs.plusHours(1);
                    if (b.getStartTime().isBefore(he) && b.getEndTime().isAfter(hs)) {
                        hourly.put(h, hourly.get(h) + 1);
                    }
                }
            }
            String sw = b.getRequiredSoftware();
            if (sw != null && !sw.isBlank()) {
                softwareCounts.put(sw, softwareCounts.getOrDefault(sw, 0) + 1);
            }
        }

        // Also factor waitlist software demand
        for (WaitlistEntry wl : engine.getActiveWaitlistInOrder()) {
            if (filterDate == null || wl.getDate().equals(filterDate)) {
                String tag = wl.getRequiredTag();
                if (tag != null && !tag.isBlank() && !"Any".equalsIgnoreCase(tag)) {
                    softwareCounts.put(tag, softwareCounts.getOrDefault(tag, 0) + 1);
                }
            }
        }

        List<StationUtilization> stationUtils = new ArrayList<>();
        long sumBookedMinutes = 0;
        for (Workstation ws : workstations) {
            int mins = 0;
            int count = 0;
            int stationNoShows = 0;
            for (Booking b : relevantBookings) {
                if (!b.getWorkstationId().equalsIgnoreCase(ws.getId())) {
                    continue;
                }
                if (b.getStatus().countsTowardUtilization()) {
                    mins += b.getDurationMinutes();
                    count++;
                } else if (b.getStatus() == BookingStatus.NO_SHOW) {
                    stationNoShows++;
                }
            }
            sumBookedMinutes += mins;
            double pct = capacityPerStation == 0 ? 0.0 : Math.min(100.0, (mins * 100.0) / capacityPerStation);
            stationUtils.add(new StationUtilization(
                    ws.getId(), ws.getCategoryLabel(), ws.getZone(), mins, pct, count, stationNoShows));
        }

        long totalCapacity = capacityPerStation * Math.max(1, workstations.size());
        double overallUtil = totalCapacity == 0 ? 0.0 : Math.min(100.0, (sumBookedMinutes * 100.0) / totalCapacity);
        double noShowRate = totalBookings == 0 ? 0.0 : (noShowCount * 100.0) / totalBookings;

        int peakHour = 8;
        int peakCount = -1;
        for (Map.Entry<Integer, Integer> entry : hourly.entrySet()) {
            if (entry.getValue() > peakCount) {
                peakCount = entry.getValue();
                peakHour = entry.getKey();
            }
        }
        if (peakCount < 0) {
            peakCount = 0;
        }

        // Sort softwareCounts descending
        List<Map.Entry<String, Integer>> swList = new ArrayList<>(softwareCounts.entrySet());
        swList.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));
        Map<String, Integer> sortedSoftware = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : swList) {
            sortedSoftware.put(e.getKey(), e.getValue());
        }
        String topSoftware = swList.isEmpty() ? "N/A" : swList.get(0).getKey();

        return new AnalyticsReport(
                filterDate,
                stationUtils,
                hourly,
                sortedSoftware,
                totalBookings,
                activeOrCompleted,
                noShowCount,
                cancelledCount,
                overallUtil,
                noShowRate,
                peakHour,
                peakCount,
                topSoftware);
    }

    /**
     * Exports the analytics summary report (KPIs, workstation utilization, peak hours, software demand)
     * to a UTF-8 CSV file.
     *
     * @param report     computed report
     * @param outputFile destination CSV path
     * @throws IOException if writing fails
     */
    public void exportReportToCsv(AnalyticsReport report, Path outputFile) throws IOException {
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Digital Library Computer Scheduling System - Analytics Report\n");
        sb.append("Scope,").append(report.getFilterDate() == null ? "All Dates" : report.getFilterDate()).append("\n");
        sb.append("Total Bookings,").append(report.getTotalBookings()).append("\n");
        sb.append("Active/Completed Bookings,").append(report.getActiveOrCompletedCount()).append("\n");
        sb.append("No-Show Count,").append(report.getNoShowCount()).append("\n");
        sb.append("Cancelled Count,").append(report.getCancelledCount()).append("\n");
        sb.append(String.format("No-Show Rate (%%),%.2f\n", report.getNoShowRatePercent()));
        sb.append(String.format("Overall Utilization (%%),%.2f\n", report.getOverallUtilizationPercent()));
        sb.append(String.format("Peak Hour,%02d:00-%02d:00 (%d bookings)\n",
                report.getPeakHour(), report.getPeakHour() + 1, report.getPeakHourBookings()));
        sb.append("Top Requested Software,").append(ValidationUtil.csvEscape(report.getTopSoftwareTag())).append("\n\n");

        sb.append("Workstation ID,Category,Zone,Booked Minutes,Utilization (%),Active/Completed Sessions,No-Shows\n");
        for (StationUtilization su : report.getStationUtilizations()) {
            sb.append(ValidationUtil.csvEscape(su.getStationId())).append(",")
                    .append(ValidationUtil.csvEscape(su.getCategory())).append(",")
                    .append(ValidationUtil.csvEscape(su.getZone())).append(",")
                    .append(su.getBookedMinutes()).append(",")
                    .append(String.format("%.2f", su.getUtilizationPercent())).append(",")
                    .append(su.getActiveOrCompletedCount()).append(",")
                    .append(su.getNoShowCount()).append("\n");
        }

        sb.append("\nHour Block,Booking Count\n");
        for (Map.Entry<Integer, Integer> entry : report.getHourlyBookings().entrySet()) {
            sb.append(String.format("%02d:00-%02d:00,%d\n", entry.getKey(), entry.getKey() + 1, entry.getValue()));
        }

        sb.append("\nSoftware Category,Request Count\n");
        for (Map.Entry<String, Integer> entry : report.getSoftwareDemand().entrySet()) {
            sb.append(ValidationUtil.csvEscape(entry.getKey())).append(",").append(entry.getValue()).append("\n");
        }

        Files.writeString(outputFile, sb.toString(), StandardCharsets.UTF_8);
    }
}
