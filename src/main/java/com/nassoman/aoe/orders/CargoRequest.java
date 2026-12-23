package com.nassoman.aoe.orders;

import java.io.Serializable;

/** A cargo order, stored or only entered (notation origin/Ctype/count/destination). */
public record CargoRequest(Long id, int origin, String code, int ships, int destination) implements Serializable {
}
