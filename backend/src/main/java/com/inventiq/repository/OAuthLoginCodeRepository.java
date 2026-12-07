package com.inventiq.repository;

import com.inventiq.entity.OAuthLoginCode;
import java.time.Instant;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OAuthLoginCodeRepository extends JpaRepository<OAuthLoginCode, String> {

    @Modifying
    @Query("delete from OAuthLoginCode code where code.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select code from OAuthLoginCode code
            where code.codeHash = :codeHash and code.expiresAt > :now
            """)
    Optional<OAuthLoginCode> findUsableForUpdate(
            @Param("codeHash") String codeHash,
            @Param("now") Instant now);
}
