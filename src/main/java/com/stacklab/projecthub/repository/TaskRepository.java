package com.stacklab.projecthub.repository;

import com.stacklab.projecthub.domain.entity.Task;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long>, JpaSpecificationExecutor<Task> {

    @Override
    @EntityGraph(attributePaths = {"project", "project.manager", "assignee"})
    Page<Task> findAll(Specification<Task> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "project.manager", "assignee"})
    Optional<Task> findWithDetailsById(Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE tasks
            SET title = :title,
                description = :description,
                project_id = :projectId,
                assignee_id = :assigneeId,
                deadline = :deadline,
                priority = :priority,
                status = :status,
                completed_at = :completedAt,
                updated_at = :updatedAt,
                version = version + 1
            WHERE id = :id
              AND version = :expectedVersion
            """, nativeQuery = true)
    int updateWithVersionCheck(
            @Param("id") Long id,
            @Param("expectedVersion") Long expectedVersion,
            @Param("title") String title,
            @Param("description") String description,
            @Param("projectId") Long projectId,
            @Param("assigneeId") Long assigneeId,
            @Param("deadline") Instant deadline,
            @Param("priority") String priority,
            @Param("status") String status,
            @Param("completedAt") Instant completedAt,
            @Param("updatedAt") Instant updatedAt
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM tasks WHERE id = :id AND version = :expectedVersion", nativeQuery = true)
    int deleteWithVersionCheck(@Param("id") Long id, @Param("expectedVersion") Long expectedVersion);

    @Query("SELECT t.project.manager.id FROM Task t WHERE t.id = :taskId")
    Optional<Long> findProjectManagerIdByTaskId(@Param("taskId") Long taskId);

    @Query("SELECT t.assignee.id FROM Task t WHERE t.id = :taskId")
    Optional<Long> findAssigneeIdByTaskId(@Param("taskId") Long taskId);
}
