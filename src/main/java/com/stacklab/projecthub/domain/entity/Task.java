package com.stacklab.projecthub.domain.entity;

import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignee_id", nullable = false)
    private User assignee;

    @Column(name = "deadline", nullable = false)
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 20)
    private TaskPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TaskStatus status;

    @Column(name = "version", nullable = false)
    private Long version = 1L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected Task() {
    }

    public Task(String title,
                String description,
                Project project,
                User assignee,
                Instant deadline,
                TaskPriority priority,
                TaskStatus status,
                Instant now) {
        this.title = title;
        this.description = description;
        this.project = project;
        this.assignee = assignee;
        this.deadline = deadline;
        this.priority = priority;
        this.status = status;
        this.version = 1L;
        this.createdAt = now;
        this.updatedAt = now;
        this.completedAt = status == TaskStatus.COMPLETED ? now : null;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Project getProject() {
        return project;
    }

    public User getAssignee() {
        return assignee;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public boolean isOverdue(Instant now) {
        return status != TaskStatus.COMPLETED && deadline.isBefore(now);
    }
}
