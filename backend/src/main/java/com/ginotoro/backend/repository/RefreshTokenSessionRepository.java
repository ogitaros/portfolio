package com.ginotoro.backend.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ginotoro.backend.entity.RefreshTokenSession;

/**
 * 更新用トークンセッションの検索、登録および状態更新を行います。
 */
@Repository
public interface RefreshTokenSessionRepository extends CrudRepository<RefreshTokenSession, Long> {

    /**
     * 指定時刻までに期限切れとなった更新用セッションを削除します。
     *
     * @param now 期限切れ判定に用いる時刻
     * @return 削除したセッション数
     */
    @Modifying
    @Query("DELETE FROM RefreshTokenSession s WHERE s.expiresAt <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);

    /**
     * 未失効かつ有効期限内のセッションを更新し、トークンを一度だけ使用可能にします。
     *
     * @param tokenHash 照合する更新用トークンのSHA-256ハッシュ値
     * @param now 失効時刻および有効期限の判定に用いる時刻
     * @return セッションを失効できた場合は1、対象が無効または存在しない場合は0
     */
    @Modifying
    @Query("UPDATE RefreshTokenSession s SET s.revokedAt = :now "
            + "WHERE s.tokenHash = :tokenHash AND s.revokedAt IS NULL AND s.expiresAt > :now")
    int revokeIfActive(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);
}
