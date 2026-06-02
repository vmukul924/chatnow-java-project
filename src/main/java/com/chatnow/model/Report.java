package com.chatnow.model;

import lombok.Data;

@Data
public class Report {
    private int id;
    private String reporter;
    private String reportedUsername;
    private String reason;
    private String details;
    private String ts;
    private String status = "pending";
}
