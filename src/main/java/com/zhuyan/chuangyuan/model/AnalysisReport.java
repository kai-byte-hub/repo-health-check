package com.zhuyan.chuangyuan.model;

import java.util.List;

/**
 * 体检报告（最终 JSON 输出结构）。
 */
public class AnalysisReport {

    public static final String REPORT_VERSION = "1.0";

    private String reportVersion = REPORT_VERSION;
    private String repoUrl;
    private String owner;
    private String repo;
    private String branch;
    private String commitSha;
    private String commitDate;
    private String analyzedAt;
    private int fileCount;
    private long totalBytes;
    private int score;
    private String grade;
    private String gradeLabel;
    private List<CategoryScore> categories = List.of();
    private List<Finding> findings = List.of();
    private AiAdvice ai;

    public String getReportVersion() { return reportVersion; }
    public String getRepoUrl() { return repoUrl; }
    public void setRepoUrl(String repoUrl) { this.repoUrl = repoUrl; }
    public String getOwner() { return owner; }
    public void setOwner(String owner) { this.owner = owner; }
    public String getRepo() { return repo; }
    public void setRepo(String repo) { this.repo = repo; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    public String getCommitSha() { return commitSha; }
    public void setCommitSha(String commitSha) { this.commitSha = commitSha; }
    public String getCommitDate() { return commitDate; }
    public void setCommitDate(String commitDate) { this.commitDate = commitDate; }
    public String getAnalyzedAt() { return analyzedAt; }
    public void setAnalyzedAt(String analyzedAt) { this.analyzedAt = analyzedAt; }
    public int getFileCount() { return fileCount; }
    public void setFileCount(int fileCount) { this.fileCount = fileCount; }
    public long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(long totalBytes) { this.totalBytes = totalBytes; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getGradeLabel() { return gradeLabel; }
    public void setGradeLabel(String gradeLabel) { this.gradeLabel = gradeLabel; }
    public List<CategoryScore> getCategories() { return categories; }
    public void setCategories(List<CategoryScore> categories) { this.categories = categories; }
    public List<Finding> getFindings() { return findings; }
    public void setFindings(List<Finding> findings) { this.findings = findings; }
    public AiAdvice getAi() { return ai; }
    public void setAi(AiAdvice ai) { this.ai = ai; }
}
