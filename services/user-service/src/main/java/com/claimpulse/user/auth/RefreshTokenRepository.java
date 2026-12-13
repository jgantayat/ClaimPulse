package com.claimpulse.user.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends  JpaRepository<RefreshToken, UUID> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByFamilyId(UUID familyId);

    /**
     * Theft response: revoke every still-active token of one login, in ONE statement.
     * JPQL (entity and field names), not SQL. @Modifying marks it as an UPDATE.
     * clearAutomatically: bulk updates skip the persistence context, so any RefreshToken
     * already loaded in this transaction would still show revokedAt = null. Clearing it
     * forces a fresh read. The caller must run inside a @Transactional method.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
           update RefreshToken t
              set t.revokedAt = :now
            where t.familyId = :familyId
              and t.revokedAt is null
           """)
    int revokeFamily(UUID familyId, Instant now);

    /** "Log out everywhere" and account disable. Uses the refresh_tokens_user_id_idx index. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
           update RefreshToken t
              set t.revokedAt = :now
            where t.user.id = :userId
              and t.revokedAt is null
           """)
    int revokeAllForUser(UUID userId, Instant now);
}
