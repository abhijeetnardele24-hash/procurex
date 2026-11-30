package com.procurex.identity.service;

import com.procurex.audit.service.AuditService;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.MfaPreauthChallengeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Persists MFA failures independently from the rejected authentication transaction. */
@Service
public class MfaChallengeFailureRecorder {

    private final MfaPreauthChallengeRepository challengeRepository;
    private final AuditService auditService;

    public MfaChallengeFailureRecorder(MfaPreauthChallengeRepository challengeRepository, AuditService auditService) {
        this.challengeRepository = challengeRepository;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String challengeHash, User user) {
        challengeRepository.incrementFailedAttempts(challengeHash);
        auditService.recordEvent(user.getOrganizationId(), "MFA_FAILURE", user.getId(), user.getEmail(),
                null, "USER", user.getId().toString(), "MFA_CHALLENGE", "FAILURE",
                "MFA challenge failed", null);
    }
}
