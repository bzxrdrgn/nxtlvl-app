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

    @Query("""
           select u from AppUser u where u.role = :role
             and (:q is null or lower(u.fullName) like lower(concat('%', :q, '%'))
                             or lower(u.email) like lower(concat('%', :q, '%')))
             and (:status is null or u.status = :status)
           order by u.fullName
           """)
    List<AppUser> search(@Param("role") Role role, @Param("q") String q, @Param("status") StudentStatus status);
}
