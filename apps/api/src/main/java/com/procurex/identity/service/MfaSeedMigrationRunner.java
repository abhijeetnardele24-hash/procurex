package com.procurex.identity.service;

import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class MfaSeedMigrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MfaSeedMigrationRunner.class);

    private final UserRepository userRepository;
    private final MfaEncryptionService mfaEncryptionService;

    @Autowired
    public MfaSeedMigrationRunner(UserRepository userRepository, MfaEncryptionService mfaEncryptionService) {
        this.userRepository = userRepository;
        this.mfaEncryptionService = mfaEncryptionService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<User> users = userRepository.findAll();
        int migratedCount = 0;
        for (User u : users) {
            if (u.getMfaSecret() != null && !u.getMfaSecret().isBlank() && !mfaEncryptionService.isEncrypted(u.getMfaSecret())) {
                String encrypted = mfaEncryptionService.encrypt(u.getMfaSecret());
                u.setMfaSecret(encrypted);
                userRepository.save(u);
                migratedCount++;
            }
        }
        if (migratedCount > 0) {
            log.info("MFA Seed Migration: successfully migrated {} legacy plaintext seed(s) to encrypted envelope.", migratedCount);
        }
    }
}
