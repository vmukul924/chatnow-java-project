package com.chatnow.model;

public class Report {
    private int id;
    private String reporter;
    private String reportedUsername;
    private String reason;
    private String details;
    private String ts;
    private String status = "pending";

    public int getId()                      { return id; }
    public void setId(int v)                { this.id = v; }
    public String getReporter()             { return reporter; }
    public void setReporter(String v)       { this.reporter = v; }
    public String getReportedUsername()     { return reportedUsername; }
    public void setReportedUsername(String v){ this.reportedUsername = v; }
    public String getReason()               { return reason; }
    public void setReason(String v)         { this.reason = v; }
    public String getDetails()              { return details; }
    public void setDetails(String v)        { this.details = v; }
    public String getTs()                   { return ts; }
    public void setTs(String v)             { this.ts = v; }
    public String getStatus()               { return status; }
    public void setStatus(String v)         { this.status = v; }
}
