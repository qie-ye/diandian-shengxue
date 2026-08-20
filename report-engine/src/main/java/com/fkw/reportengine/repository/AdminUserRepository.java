package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AdminUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * 分页搜索：keyword 匹配 username 或 displayName（模糊），role 精确匹配（空=不筛选）
     */
    @Query("SELECT u FROM AdminUser u WHERE " +
            "(:keyword IS NULL OR :keyword = '' OR u.username LIKE %:keyword% OR u.displayName LIKE %:keyword%) " +
            "AND (:role IS NULL OR :role = '' OR u.role = :role)")
    Page<AdminUser> search(@Param("keyword") String keyword, @Param("role") String role, Pageable pageable);
}
