package model;

import model.Enums.StationStatus;

import java.time.LocalTime;
import java.util.List;

/**
 * Represents a standard general-purpose browsing and office workstation.
 * Enforces a 90-minute cap during peak library hours (09:00-17:00) and up to 120 minutes off-peak.
 */
public class GeneralPc extends Workstation {

    public static final int PEAK_MAX_MINUTES = 90;
    public static final int OFF_PEAK_MAX_MINUTES = 120;
    private static final LocalTime PEAK_START = LocalTime.of(9, 0);
    private static final LocalTime PEAK_END = LocalTime.of(17, 0);

    /**
     * Creates a new GeneralPc workstation instance.
     *
     * @param id           unique workstation ID
     * @param name         friendly station name
     * @param zone         library zone
     * @param status       operational status
     * @param hardwareSpec hardware configuration summary
     * @param softwareTags installed software tags
     * @param sampleData   whether seeded as demo data
     */
    public GeneralPc(
            String id,
            String name,
            String zone,
            StationStatus status,
            String hardwareSpec,
            List<String> softwareTags,
            boolean sampleData) {
        super(id, name, zone, status, hardwareSpec, softwareTags, sampleData);
    }

    @Override
    public String getCategoryLabel() {
        return "GeneralPc";
    }

    @Override
    public int getMaxAllowedMinutes() {
        return PEAK_MAX_MINUTES;
    }

    @Override
    public int getMaxAllowedMinutes(LocalTime startTime) {
        if (startTime != null && !startTime.isBefore(PEAK_START) && startTime.isBefore(PEAK_END)) {
            return PEAK_MAX_MINUTES;
        }
        return OFF_PEAK_MAX_MINUTES;
    }

    @Override
    public String getPolicyDescription() {
        return "Standard Study PC: max 90 min peak (09:00-17:00), 120 min off-peak";
    }
}
