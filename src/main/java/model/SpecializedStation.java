package model;

import model.Enums.StationStatus;

import java.util.List;

/**
 * Represents a high-performance specialized workstation equipped with GPU/CAD/engineering software.
 * Supports extended sessions up to 180 minutes for computational, CAD, and IDE workloads.
 */
public class SpecializedStation extends Workstation {

    public static final int MAX_MINUTES = 180;

    private String gpuTier;

    /**
     * Creates a new SpecializedStation workstation instance.
     *
     * @param id           unique workstation ID
     * @param name         friendly station name
     * @param zone         library zone
     * @param status       operational status
     * @param hardwareSpec hardware configuration summary
     * @param softwareTags installed specialized software tags
     * @param gpuTier      GPU/accelerator tier label (e.g., "RTX 4070 Lab Tier")
     * @param sampleData   whether seeded as demo data
     */
    public SpecializedStation(
            String id,
            String name,
            String zone,
            StationStatus status,
            String hardwareSpec,
            List<String> softwareTags,
            String gpuTier,
            boolean sampleData) {
        super(id, name, zone, status, hardwareSpec, softwareTags, sampleData);
        this.gpuTier = (gpuTier == null || gpuTier.isBlank()) ? "Dedicated GPU" : gpuTier.trim();
    }

    @Override
    public String getCategoryLabel() {
        return "SpecializedStation";
    }

    @Override
    public int getMaxAllowedMinutes() {
        return MAX_MINUTES;
    }

    @Override
    public String getPolicyDescription() {
        return "Specialized Lab (" + gpuTier + "): max 180 min per session";
    }

    public String getGpuTier() {
        return gpuTier;
    }

    public void setGpuTier(String gpuTier) {
        if (gpuTier != null && !gpuTier.isBlank()) {
            this.gpuTier = gpuTier.trim();
        }
    }
}
