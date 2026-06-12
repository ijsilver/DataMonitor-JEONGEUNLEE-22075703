package org.example.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class DataRecord {
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String id;
    private final String key;
    private String value;
    private String status;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public DataRecord(String id, String key, String value, String status) {
        this.id = id;
        this.key = key;
        this.value = value;
        this.status = status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public String getId()           { return id; }
    public String getKey()          { return key; }
    public String getValue()        { return value; }
    public String getStatus()       { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    public void setValue(String value) {
        this.value = value;
        this.updatedAt = LocalDateTime.now();
    }

    public void setStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public String getCreatedAtFormatted() { return createdAt.format(DISPLAY_FMT); }
    public String getUpdatedAtFormatted() { return updatedAt.format(DISPLAY_FMT); }
}
