package com.nassoman.aoe.registration;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the daily cleanup of unconfirmed accounts (UC-028 BR-10).
 */
@Component
public class UnconfirmedAccountCleanup {

    private final RegistrationService registrationService;

    public UnconfirmedAccountCleanup(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @Scheduled(cron = "${aoe.registration.cleanup-cron:0 30 3 * * *}", zone = "UTC")
    public void deleteUnconfirmedAccounts() {
        registrationService.deleteUnconfirmedAccounts();
    }
}
