package com.risk.dshr.repository;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SysUserRepository extends JpaRepository<SysUser, Long> {

    Optional<SysUser> findByUsername(String username);

    boolean existsByUsername(String username);

    List<SysUser> findAllByOrderByIdAsc();

    /**
     * 获取指定用户的排他锁。
     *
     * 用于归属转移时避免目标账号同时被禁用或修改。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u
            from SysUser u
            where u.id = :id
            """)
    Optional<SysUser> findByIdForUpdate(
            @Param("id") Long id
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u
            from SysUser u
            where u.role = :role
              and u.status = :status
            order by u.id
            """)
    List<SysUser> findByRoleAndStatusForUpdate(
            @Param("role") UserRole role,
            @Param("status") UserStatus status
    );
}
