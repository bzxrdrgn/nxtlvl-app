package com.lmscrm.repository;

import com.lmscrm.domain.AppUser;
import com.lmscrm.domain.Role;
import com.lmscrm.domain.StudentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<AppUser> findByRoleOrderByFullNameAsc(Role role);
    long countByRole(Role role);
    long countByRoleAndStatus(Role role, StudentStatus status);

    /** q is a plain search text; null or blank matches everyone. */
    default List<AppUser> search(Role role, String q, StudentStatus status) {
        String pattern = "%" + (q == null ? "" : q.trim().toLowerCase()) + "%";
        return status == null ? searchAnyStatus(role, pattern) : searchWithStatus(role, pattern, status);
    }

    // PostgreSQL can't infer the type of a null parameter in "lower(:q)", so the null checks live in Java above.
    @Query("""
           select u from AppUser u where u.role = :role
             and (lower(u.fullName) like :pattern or lower(u.email) like :pattern)
           order by u.fullName
           """)
    List<AppUser> searchAnyStatus(@Param("role") Role role, @Param("pattern") String pattern);

    @Query("""
           select u from AppUser u where u.role = :role and u.status = :status
             and (lower(u.fullName) like :pattern or lower(u.email) like :pattern)
           order by u.fullName
           """)
    List<AppUser> searchWithStatus(@Param("role") Role role, @Param("pattern") String pattern,
                                   @Param("status") StudentStatus status);
}
