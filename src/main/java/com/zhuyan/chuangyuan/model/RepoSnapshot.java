package com.zhuyan.chuangyuan.model;

import java.nio.file.Path;
import java.util.List;

/**
 * 仓库快照：元信息 + 解压后的本地文件清单，供规则引擎读取。
 */
public class RepoSnapshot {

    private String owner;
    private String repo;
    private String branch;
    private String commitSha;
    private String commitDate;
    private String htmlUrl;
    private String description;
    private Path root;
    private List<RepoFile> files = List.of();
    private long totalBytes;
    private int skippedLargeFiles;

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
    public String getHtmlUrl() { return htmlUrl; }
    public void setHtmlUrl(String htmlUrl) { this.htmlUrl = htmlUrl; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Path getRoot() { return root; }
    public void setRoot(Path root) { this.root = root; }
    public List<RepoFile> getFiles() { return files; }
    public void setFiles(List<RepoFile> files) { this.files = files; }
    public long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(long totalBytes) { this.totalBytes = totalBytes; }
    public int getSkippedLargeFiles() { return skippedLargeFiles; }
    public void setSkippedLargeFiles(int skippedLargeFiles) { this.skippedLargeFiles = skippedLargeFiles; }

    public String fullName() {
        return owner + "/" + repo;
    }

    public String cacheKey() {
        return fullName() + "@" + commitSha;
    }
}
