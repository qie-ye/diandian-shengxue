package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AdminUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 管理员用户 Repository
 */
public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    /**
     * 按用户名查询
     */
    Optional<AdminUser> findByUsername(String username);

    /**
     * 检查用户名是否存在
     */
    boolean existsByUsername(String username);
}
