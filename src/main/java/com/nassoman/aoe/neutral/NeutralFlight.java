package com.nassoman.aoe.neutral;

/** One entry of a strategy's flight plan (UC-027 Main Flow step 1). */
public record NeutralFlight(int destination, int fighters, int transporters) {
}
