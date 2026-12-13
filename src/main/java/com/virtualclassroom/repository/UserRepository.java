package com.virtualclassroom.repository;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AccountStatus;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    List<User> findByRoleAndStatusOrderByCreatedAtDesc(Role role, AccountStatus status);
    List<User> findByRoleOrderByFullNameAsc(Role role);
    List<User> findByStatusOrderByCreatedAtDesc(AccountStatus status);
    long countByRoleAndStatus(Role role, AccountStatus status);
    long countByRoleAndStatusAndBranch(Role role, AccountStatus status, Branch branch);
    List<User> findByRoleAndStatusAndBranch(Role role, AccountStatus status, Branch branch);
}
