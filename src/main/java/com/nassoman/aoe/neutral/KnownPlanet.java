package com.nassoman.aoe.neutral;

/**
 * Another planet as the neutral side may know it, no more than a player could (UC-027 BR-06):
 * its owner is public (home planets and the Galactic Media). Its strength is what the
 * neutrals saw in their latest combat report there, or else its starting values from the
 * planet table.
 *
 * @param owner      the owner's player number, or null for a neutral planet
 * @param fighters   the fighters of the side holding the planet that were left after that combat
 * @param pdu        the PDU the combat report showed
 * @param seenInTurn the turn of that combat report, or null for the starting values
 */
public record KnownPlanet(int number, String name, Integer owner, int fighters, int pdu, Integer seenInTurn) {

    public boolean neutral() {
        return owner == null;
    }
}
