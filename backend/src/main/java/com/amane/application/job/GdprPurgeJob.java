package com.amane.application.job;

import com.amane.domain.model.User;
import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.GdprPurgePort;
import com.amane.domain.port.out.UserRepositoryPort;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates irreversible GDPR purge of accounts whose 30-day grace period has expired (RN-022).
 */
@Service
public class GdprPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(GdprPurgeJob.class);

    private final UserRepositoryPort userRepositoryPort;
    private final GdprPurgePort gdprPurgePort;
    private final ClockPort clockPort;

    public GdprPurgeJob(
            UserRepositoryPort userRepositoryPort,
            GdprPurgePort gdprPurgePort,
            ClockPort clockPort
    ) {
        this.userRepositoryPort = userRepositoryPort;
        this.gdprPurgePort = gdprPurgePort;
        this.clockPort = clockPort;
    }

    /**
     * Purges all accounts in PENDING_DELETION with scheduled_deletion_at <= nowUtc().
     *
     * @return number of accounts purged
     */
    @Transactional
    public int purgeExpiredAccounts() {
        Instant now = clockPort.nowUtc();
        List<User> dueAccounts = userRepositoryPort.findPendingDeletionDueAtOrBefore(now);
        for (User user : dueAccounts) {
            gdprPurgePort.purgePersonalDataAndOrphans(user.getId());
            user.anonymizeForGdpr();
            userRepositoryPort.save(user);
            log.info("GDPR purge completed for userId={}", user.getId());
        }
        return dueAccounts.size();
    }
}
