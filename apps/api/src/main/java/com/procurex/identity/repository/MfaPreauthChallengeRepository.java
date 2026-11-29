package com.procurex.identity.repository;

import com.procurex.identity.domain.MfaPreauthChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MfaPreauthChallengeRepository extends JpaRepository<MfaPreauthChallenge, UUID> {

    Optional<MfaPreauthChallenge> findByChallengeHash(String challengeHash);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("UPDATE MfaPreauthChallenge c SET c.consumedAt = :now WHERE c.challengeHash = :hash AND c.consumedAt IS NULL AND c.expiresAt > :now AND c.failedAttempts < :maxAttempts")
    int consumeChallenge(@Param("hash") String hash, @Param("now") Instant now, @Param("maxAttempts") int maxAttempts);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("UPDATE MfaPreauthChallenge c SET c.failedAttempts = c.failedAttempts + 1 WHERE c.challengeHash = :hash")
    int incrementFailedAttempts(@Param("hash") String hash);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("DELETE FROM MfaPreauthChallenge c WHERE c.userId = :userId AND (c.expiresAt < :now OR c.consumedAt IS NOT NULL)")
    int purgeOldChallengesForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
