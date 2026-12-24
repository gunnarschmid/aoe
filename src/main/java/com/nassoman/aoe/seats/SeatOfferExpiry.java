package com.nassoman.aoe.seats;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Passes on seat offers that were not answered in time (UC-024, 2026-12-24). Runs every hour.
 */
@Component
public class SeatOfferExpiry {

    private final SeatService seats;

    public SeatOfferExpiry(SeatService seats) {
        this.seats = seats;
    }

    @Scheduled(cron = "${aoe.seats.offer-expiry-cron:0 15 * * * *}", zone = "UTC")
    public void expireOffers() {
        seats.expireOffers();
    }
}
