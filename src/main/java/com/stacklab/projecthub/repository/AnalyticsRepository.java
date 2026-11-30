package com.stacklab.projecthub.repository;

import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.analytics.EmployeePerformanceDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Repository
public class AnalyticsRepository {

    private final EntityManager entityManager;

    public AnalyticsRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public ProjectTotals fetchProjectTotals(Long managerId) {
        String sql = """
                SELECT COUNT(*),
                       COALESCE(SUM(CASE WHEN NOT archived THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN archived THEN 1 ELSE 0 END), 0)
                FROM projects
                """ + (managerId != null ? " WHERE manager_id = :managerId" : "");

        Query query = entityManager.createNativeQuery(sql);
        if (managerId != null) {
            query.setParameter("managerId", managerId);
        }
        Object[] row = (Object[]) query.getSingleResult();
        return new ProjectTotals(
                toLong(row[0]),
                toLong(row[1]),
                toLong(row[2])
        );
    }

    public TaskTotals fetchTaskTotals(Long managerId, Instant now) {
        String sql = """
                SELECT COUNT(*),
                       COALESCE(SUM(CASE WHEN t.status = 'COMPLETED' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' AND t.deadline < :now THEN 1 ELSE 0 END), 0)
                FROM tasks t
                JOIN projects p ON p.id = t.project_id
                """ + (managerId != null ? " WHERE p.manager_id = :managerId" : "");

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("now", now);
        if (managerId != null) {
            query.setParameter("managerId", managerId);
        }
        Object[] row = (Object[]) query.getSingleResult();
        return new TaskTotals(
                toLong(row[0]),
                toLong(row[1]),
                toLong(row[2]),
                toLong(row[3])
        );
    }

    public Map<TaskStatus, Long> fetchCountsByStatus(Long managerId) {
        String sql = """
                SELECT t.status, COUNT(*)
                FROM tasks t
                JOIN projects p ON p.id = t.project_id
                """ + (managerId != null ? " WHERE p.manager_id = :managerId" : "") + """
                 GROUP BY t.status
                """;

        Query query = entityManager.createNativeQuery(sql);
        if (managerId != null) {
            query.setParameter("managerId", managerId);
        }
        Map<TaskStatus, Long> counts = new EnumMap<>(TaskStatus.class);
        for (TaskStatus s : TaskStatus.values()) {
            counts.put(s, 0L);
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        for (Object[] row : rows) {
            TaskStatus status = TaskStatus.valueOf((String) row[0]);
            counts.put(status, toLong(row[1]));
        }
        return counts;
    }

    public Map<TaskPriority, Long> fetchCountsByPriority(Long managerId) {
        String sql = """
                SELECT t.priority, COUNT(*)
                FROM tasks t
                JOIN projects p ON p.id = t.project_id
                """ + (managerId != null ? " WHERE p.manager_id = :managerId" : "") + """
                 GROUP BY t.priority
                """;

        Query query = entityManager.createNativeQuery(sql);
        if (managerId != null) {
            query.setParameter("managerId", managerId);
        }
        Map<TaskPriority, Long> counts = new EnumMap<>(TaskPriority.class);
        for (TaskPriority p : TaskPriority.values()) {
            counts.put(p, 0L);
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        for (Object[] row : rows) {
            TaskPriority priority = TaskPriority.valueOf((String) row[0]);
            counts.put(priority, toLong(row[1]));
        }
        return counts;
    }

    public List<EmployeePerformanceDto> fetchEmployeePerformance(Long managerId, Instant now) {
        String sql;
        if (managerId == null) {
            sql = """
                    SELECT u.id,
                           u.full_name,
                           u.email,
                           u.role,
                           u.active,
                           COUNT(t.id) AS assigned_count,
                           COALESCE(SUM(CASE WHEN t.status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_count,
                           COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' THEN 1 ELSE 0 END), 0) AS pending_count,
                           COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' AND t.deadline < :now THEN 1 ELSE 0 END), 0) AS overdue_count
                    FROM users u
                    LEFT JOIN tasks t ON t.assignee_id = u.id
                    WHERE u.role = 'EMPLOYEE' OR t.id IS NOT NULL
                    GROUP BY u.id, u.full_name, u.email, u.role, u.active
                    ORDER BY assigned_count DESC, u.full_name ASC, u.id ASC
                    """;
        } else {
            sql = """
                    SELECT u.id,
                           u.full_name,
                           u.email,
                           u.role,
                           u.active,
                           COUNT(t.id) AS assigned_count,
                           COALESCE(SUM(CASE WHEN t.status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_count,
                           COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' THEN 1 ELSE 0 END), 0) AS pending_count,
                           COALESCE(SUM(CASE WHEN t.status <> 'COMPLETED' AND t.deadline < :now THEN 1 ELSE 0 END), 0) AS overdue_count
                    FROM users u
                    LEFT JOIN (
                        SELECT t_inner.*
                        FROM tasks t_inner
                        JOIN projects p_inner ON p_inner.id = t_inner.project_id
                        WHERE p_inner.manager_id = :managerId
                    ) t ON t.assignee_id = u.id
                    WHERE (u.role = 'EMPLOYEE' AND u.active = TRUE) OR t.id IS NOT NULL
                    GROUP BY u.id, u.full_name, u.email, u.role, u.active
                    ORDER BY assigned_count DESC, u.full_name ASC, u.id ASC
                    """;
        }

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("now", now);
        if (managerId != null) {
            query.setParameter("managerId", managerId);
        }

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        return rows.stream().map(row -> {
            long assigned = toLong(row[5]);
            long completed = toLong(row[6]);
            long pending = toLong(row[7]);
            long overdue = toLong(row[8]);
            double percentage = assigned == 0L
                    ? 0.0
                    : Math.round((completed * 1000.0) / assigned) / 10.0;
            return new EmployeePerformanceDto(
                    toLong(row[0]),
                    (String) row[1],
                    (String) row[2],
                    UserRole.valueOf((String) row[3]),
                    (Boolean) row[4],
                    assigned,
                    completed,
                    pending,
                    overdue,
                    percentage
            );
        }).toList();
    }

    private static long toLong(Object val) {
        return val == null ? 0L : ((Number) val).longValue();
    }

    public record ProjectTotals(long totalProjects, long activeProjects, long archivedProjects) {
    }

    public record TaskTotals(long totalTasks, long completedTasks, long pendingTasks, long overdueTasks) {
    }
}
