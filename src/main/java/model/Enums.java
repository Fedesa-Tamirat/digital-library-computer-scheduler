package model;

/**
 * Domain enumerations used across the Digital Library Computer Scheduling System.
 */
public final class Enums {

    private Enums() {
        // Prevent instantiation of utility enum container.
    }

    /**
     * Operational availability status of a library workstation.
     */
    public enum StationStatus {
        AVAILABLE("Available"),
        MAINTENANCE("Maintenance");

        private final String displayName;

        StationStatus(String displayName) {
            this.displayName = displayName;
        }

        /**
         * Returns a human-readable status label for UI rendering.
         *
         * @return display name
         */
        public String getDisplayName() {
            return displayName;
        }
    }

    /**
     * Lifecycle state of a student workstation reservation.
     */
    public enum BookingStatus {
        RESERVED("Reserved"),
        CHECKED_IN("Checked In"),
        COMPLETED("Completed"),
        CANCELLED("Cancelled"),
        NO_SHOW("No-Show");

        private final String displayName;

        BookingStatus(String displayName) {
            this.displayName = displayName;
        }

        /**
         * Returns a human-readable status label for tables and badges.
         *
         * @return display name
         */
        public String getDisplayName() {
            return displayName;
        }

        /**
         * Indicates whether this booking occupies the workstation schedule slot.
         *
         * @return true if RESERVED or CHECKED_IN
         */
        public boolean occupiesSlot() {
            return this == RESERVED || this == CHECKED_IN;
        }

        /**
         * Indicates whether this booking counts toward actual utilization analytics.
         *
         * @return true if RESERVED, CHECKED_IN, or COMPLETED
         */
        public boolean countsTowardUtilization() {
            return this == RESERVED || this == CHECKED_IN || this == COMPLETED;
        }
    }

    /**
     * Status of an entry inside the FIFO waitlist queue.
     */
    public enum WaitlistStatus {
        WAITING("Waiting"),
        PROMOTED("Promoted"),
        CANCELLED("Cancelled");

        private final String displayName;

        WaitlistStatus(String displayName) {
            this.displayName = displayName;
        }

        /**
         * Returns a human-readable waitlist status label.
         *
         * @return display name
         */
        public String getDisplayName() {
            return displayName;
        }
    }

    /**
     * Visual state of a single hourly cell in the interactive schedule timeline.
     */
    public enum TimelineSlotState {
        AVAILABLE("Available"),
        BOOKED("Booked"),
        GRACE_PERIOD("Grace Period"),
        MAINTENANCE("Maintenance");

        private final String displayName;

        TimelineSlotState(String displayName) {
            this.displayName = displayName;
        }

        /**
         * Returns the label shown in timeline legends and tooltips.
         *
         * @return display name
         */
        public String getDisplayName() {
            return displayName;
        }
    }
}
