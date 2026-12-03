package com.ginotoro.backend.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ginotoro.backend.entity.RefreshTokenSession;

@Repository
public interface RefreshTokenSessionRepository extends CrudRepository<RefreshTokenSession, Long> {

    @Modifying
    @Query("DELETE FROM RefreshTokenSession s WHERE s.expiresAt <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE RefreshTokenSession s SET s.revokedAt = :now "
            + "WHERE s.tokenHash = :tokenHash AND s.revokedAt IS NULL AND s.expiresAt > :now")
    int revokeIfActive(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);
}
