package com.nassoman.aoe.media;

import java.io.Serializable;

/** The outcome of a change on the Galactic Media page (UC-025). */
public sealed interface MediaResult extends Serializable {

    record Done(String message) implements MediaResult {
    }

    record Rejected(String message) implements MediaResult {
    }

    /** Not the game master, no open turn, or the item is not there (any more). */
    record NotFound() implements MediaResult {
    }
}
