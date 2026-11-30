package com.stacklab.projecthub.repository;

import com.stacklab.projecthub.domain.entity.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long>, JpaSpecificationExecutor<Project> {

    @Override
    @EntityGraph(attributePaths = {"manager"})
    Page<Project> findAll(Specification<Project> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"manager"})
    Optional<Project> findWithManagerById(Long id);

    long countByArchived(boolean archived);

    long countByManagerId(Long managerId);

    long countByManagerIdAndArchived(Long managerId, boolean archived);
}
