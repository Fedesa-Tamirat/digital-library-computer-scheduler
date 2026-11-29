package model;

import model.Enums.StationStatus;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Abstract base class representing a computer workstation in the digital library.
 * Demonstrates encapsulation, abstraction, and polymorphism via category-specific
 * duration caps and priority metadata implemented by subclasses.
 */
public abstract class Workstation {

    private final String id;
    private String name;
    private String zone;
    private StationStatus status;
    private String hardwareSpec;
    private final List<String> softwareTags;
    private boolean sampleData;

    /**
     * Constructs a workstation with the required identity, zone, status, and software tags.
     *
     * @param id           unique workstation identifier (e.g., "PC-01", "LAB-01")
     * @param name         friendly station title
     * @param zone         library floor or zone name
     * @param status       operational status (AVAILABLE or MAINTENANCE)
     * @param hardwareSpec concise hardware summary (CPU/RAM/GPU)
     * @param softwareTags installed software tags (e.g., "MATLAB", "CAD", "IDE")
     * @param sampleData   true if seeded demonstration data
     */
    protected Workstation(
            String id,
            String name,
            String zone,
            StationStatus status,
            String hardwareSpec,
            List<String> softwareTags,
            boolean sampleData) {
        this.id = Objects.requireNonNull(id, "Workstation ID cannot be null").trim().toUpperCase();
        this.name = (name == null || name.isBlank()) ? this.id : name.trim();
        this.zone = Objects.requireNonNull(zone, "Zone cannot be null").trim();
        this.status = status == null ? StationStatus.AVAILABLE : status;
        this.hardwareSpec = hardwareSpec == null ? "" : hardwareSpec.trim();
        this.softwareTags = new ArrayList<>();
        setSoftwareTags(softwareTags);
        this.sampleData = sampleData;
    }

    /**
     * Returns the polymorphic workstation category label (e.g., "General PC", "Specialized Station").
     *
     * @return category label
     */
    public abstract String getCategoryLabel();

    /**
     * Returns the maximum single-session booking duration in minutes permitted on this station type.
     *
     * @return maximum allowed minutes
     */
    public abstract int getMaxAllowedMinutes();

    /**
     * Returns the maximum allowed booking duration in minutes considering the requested start time.
     * Subclasses may enforce stricter caps during peak library hours.
     *
     * @param startTime requested booking start time
     * @return maximum allowed minutes for that start time
     */
    public int getMaxAllowedMinutes(LocalTime startTime) {
        return getMaxAllowedMinutes();
    }

    /**
     * Returns a short policy description explaining this station tier's booking rule.
     *
     * @return policy summary
     */
    public abstract String getPolicyDescription();

    /**
     * Checks whether this workstation has the requested software tag (case-insensitive).
     *
     * @param requiredTag tag to check; null or blank matches any workstation
     * @return true if supported
     */
    public boolean supportsSoftware(String requiredTag) {
        if (requiredTag == null || requiredTag.isBlank() || "Any".equalsIgnoreCase(requiredTag.trim())) {
            return true;
        }
        String target = requiredTag.trim().toLowerCase();
        for (String tag : softwareTags) {
            if (tag.toLowerCase().equals(target) || tag.toLowerCase().contains(target)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether the workstation is currently operational and available for booking.
     *
     * @return true if status is AVAILABLE
     */
    public boolean isOperational() {
        return status == StationStatus.AVAILABLE;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
    }

    public String getZone() {
        return zone;
    }

    public void setZone(String zone) {
        if (zone != null && !zone.isBlank()) {
            this.zone = zone.trim();
        }
    }

    public StationStatus getStatus() {
        return status;
    }

    public void setStatus(StationStatus status) {
        this.status = Objects.requireNonNull(status, "Status cannot be null");
    }

    public String getHardwareSpec() {
        return hardwareSpec;
    }

    public void setHardwareSpec(String hardwareSpec) {
        this.hardwareSpec = hardwareSpec == null ? "" : hardwareSpec.trim();
    }

    public List<String> getSoftwareTags() {
        return Collections.unmodifiableList(softwareTags);
    }

    public void setSoftwareTags(List<String> tags) {
        this.softwareTags.clear();
        if (tags != null) {
            for (String tag : tags) {
                if (tag != null && !tag.isBlank()) {
                    String normalized = tag.trim();
                    if (!this.softwareTags.contains(normalized)) {
                        this.softwareTags.add(normalized);
                    }
                }
            }
        }
    }

    public String getSoftwareTagsAsString() {
        return String.join(", ", softwareTags);
    }

    public boolean isSampleData() {
        return sampleData;
    }

    public void setSampleData(boolean sampleData) {
        this.sampleData = sampleData;
    }

    @Override
    public String toString() {
        return id + " (" + getCategoryLabel() + " - " + zone + ")";
    }
}
