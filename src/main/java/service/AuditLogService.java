package service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AuditLogService {

    public static class AuditRecord {
        private final LocalDateTime timestamp;
        private final String actorId;
        private final String action;
        private final String details;

        public AuditRecord(LocalDateTime timestamp, String actorId, String action, String details) {
            this.timestamp = timestamp;
            this.actorId = actorId;
            this.action = action;
            this.details = details;
        }

        public LocalDateTime getTimestamp() {
            return timestamp;
        }

        public String getActorId() {
            return actorId;
        }

        public String getAction() {
            return action;
        }

        public String getDetails() {
            return details;
        }

        public String formatLine() {
            return timestamp + " | actor=" + actorId + " | action=" + action + " | " + details;
        }
    }

    private final List<AuditRecord> records = new ArrayList<>();

    public void recordEvent(String actorId, String action, String details) {
        String safeActor = (actorId == null || actorId.isBlank()) ? "SYSTEM" : actorId.trim();
        String safeAction = (action == null || action.isBlank()) ? "UNKNOWN" : action.trim();
        String safeDetails = (details == null) ? "" : details.trim();

        records.add(new AuditRecord(LocalDateTime.now(), safeActor, safeAction, safeDetails));
    }

    public List<AuditRecord> getRecords() {
        return Collections.unmodifiableList(records);
    }

    public int size() {
        return records.size();
    }

    public String toReportText() {
        if (records.isEmpty()) {
            return "No audit events recorded.";
        }

        StringBuilder sb = new StringBuilder();

        for (AuditRecord r : records) {
            sb.append(r.formatLine()).append(System.lineSeparator());
        }

        return sb.toString().trim();
    }
}
