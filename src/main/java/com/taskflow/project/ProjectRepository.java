package com.taskflow.project;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    /**
     * Projects the user owns or is a member of, optionally filtered by name.
     * An empty query string matches every project.
     */
    @Query("""
            select distinct p from Project p
            left join p.members m
            where (p.owner.id = :userId or m.id = :userId)
              and lower(p.name) like lower(concat('%', :query, '%'))
            """)
    Page<Project> findAccessibleByUser(@Param("userId") Long userId,
                                       @Param("query") String query,
                                       Pageable pageable);

    Page<Project> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
