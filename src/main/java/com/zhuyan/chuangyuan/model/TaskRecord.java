package com.zhuyan.chuangyuan.model;

/**
 * 异步分析任务状态。
 */
public class TaskRecord {

    public enum Status { PENDING, RUNNING, DONE, FAILED }

    private final String id;
    private final String repoUrl;
    private final String createdAt;
    private volatile Status status = Status.PENDING;
    private volatile String stage = "排队中";
    private volatile AnalysisReport report;
    private volatile String error;

    public TaskRecord(String id, String repoUrl, String createdAt) {
        this.id = id;
        this.repoUrl = repoUrl;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getRepoUrl() { return repoUrl; }
    public String getCreatedAt() { return createdAt; }
    public Status getStatus() { return status; }
    public String getStage() { return stage; }
    public AnalysisReport getReport() { return report; }
    public String getError() { return error; }

    public void running(String stage) {
        this.status = Status.RUNNING;
        this.stage = stage;
    }

    public void done(AnalysisReport report) {
        this.report = report;
        this.status = Status.DONE;
        this.stage = "完成";
    }

    public void failed(String error) {
        this.error = error;
        this.status = Status.FAILED;
        this.stage = "失败";
    }
}
