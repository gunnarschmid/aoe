package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.galaxy.CargoGood;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Cargo section (UC-015): where cargo can be loaded, the ship types, the planets it can go
 * to, and the orders so far with what they would load. Orders load in the order they were
 * given, each from what the earlier ones left (BR-02).
 */
public record CargoPlan(int turnNumber, List<CargoOrigin> origins, List<CargoKind> kinds, Map<Integer, CargoPlanet> planets,
                        List<CargoRequest> requests, List<CargoItem> orders) implements Serializable {

    static final String NOT_AN_ORIGIN = "Nothing can be loaded at %s: you need own FI and TR in orbit there.";
    static final String NOTHING = "No ship can be loaded: %s.";
    static final String PARTLY = "Only %d of %d ships can be loaded: %s. Ships are never partly loaded.";
    static final String BELOW_HD = "PDU at %s drop to %d, below HD %d, so the planet may revolt.";
    static final String STORAGE = "%s has room for only %d more %s now; what does not fit on unloading is lost.";
    static final String NO_FIGHTERS = "You have no FI in orbit at %s now; the cargo waits there until you have.";
    static final String NOT_YOURS = "%s is not yours: the cargo and its ships go to whoever owns it on unloading.";

    public static CargoPlan none(int turnNumber) {
        return new CargoPlan(turnNumber, List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    static CargoPlan of(int turnNumber, List<CargoOrigin> origins, List<CargoKind> kinds, Map<Integer, CargoPlanet> planets,
                        List<CargoRequest> requests) {
        CargoPlan base = new CargoPlan(turnNumber, origins, kinds, planets, requests, List.of());
        return new CargoPlan(turnNumber, origins, kinds, planets, requests, base.simulate(requests));
    }

    public Optional<CargoOrigin> origin(int planet) {
        return origins.stream().filter(o -> o.planet() == planet).findFirst();
    }

    public Optional<CargoKind> kind(String code) {
        return kinds.stream().filter(k -> k.code().equals(code)).findFirst();
    }

    /** Main Flow steps 3–4: the orders so far plus one more, as it would be loaded. */
    public CargoItem preview(CargoRequest request) {
        List<CargoRequest> all = new ArrayList<>(requests);
        all.add(request);
        return simulate(all).getLast();
    }

    /** TR at an origin left after the cargo orders so far. */
    public int transportersLeft(int planet) {
        return origin(planet).map(o -> o.transporters() - transportersUsed(planet)).orElse(0);
    }

    public int transportersUsed(int planet) {
        return orders.stream().filter(o -> o.origin() == planet).mapToInt(CargoItem::loaded).sum();
    }

    /** UC-013 BR-06: what the orders so far take away from a planet before production. */
    public Map<CargoGood, Integer> loadedAt(int planet) {
        EnumMap<CargoGood, Integer> loaded = new EnumMap<>(CargoGood.class);
        for (CargoItem item : orders) {
            if (item.origin() == planet) {
                loaded.merge(item.kind().good(), item.loaded() * item.kind().perShip(), Integer::sum);
            }
        }
        return loaded;
    }

    private List<CargoItem> simulate(List<CargoRequest> all) {
        Map<Integer, EnumMap<CargoGood, Integer>> goods = new HashMap<>();
        Map<Integer, Integer> transporters = new HashMap<>();
        origins.forEach(o -> {
            goods.put(o.planet(), new EnumMap<>(o.goods()));
            transporters.put(o.planet(), o.transporters());
        });
        Map<Integer, EnumMap<CargoGood, Integer>> destinations = new HashMap<>();
        List<CargoItem> items = new ArrayList<>();
        for (CargoRequest request : all) {
            CargoKind kind = kind(request.code()).orElseThrow();
            CargoGood good = kind.good();
            String originLabel = label(request.origin());
            String destinationLabel = label(request.destination());
            List<String> warnings = new ArrayList<>();
            Optional<CargoOrigin> origin = origin(request.origin());
            int loaded = 0;
            int left = 0;
            int distance = 0;
            if (origin.isEmpty()) {
                warnings.add(NOT_AN_ORIGIN.formatted(originLabel)); // AF-2, BR-03
            } else {
                Map<CargoGood, Integer> stock = goods.get(request.origin());
                int tr = transporters.get(request.origin());
                int available = stock.get(good);
                loaded = CargoLoading.ships(request.ships(), tr, available, kind.perShip());
                left = available - loaded * kind.perShip();
                stock.put(good, left);
                transporters.put(request.origin(), tr - loaded);
                if (loaded < request.ships()) { // AF-1
                    String reason = tr <= available / kind.perShip()
                            ? (tr == 0 ? "no TR are left" : "only " + tr + " TR are left")
                            : (available == 0 ? "no " : "only ") + (available == 0 ? "" : available + " ") + kind.unit() + " are left";
                    warnings.add(loaded == 0 ? NOTHING.formatted(reason) : PARTLY.formatted(loaded, request.ships(), reason));
                }
                if (good == CargoGood.PDU && loaded > 0 && left < origin.get().homeDefense()) {
                    warnings.add(BELOW_HD.formatted(originLabel, left, origin.get().homeDefense()));
                }
                distance = origin.get().destinations().stream().filter(d -> d.planet() == request.destination())
                        .mapToInt(FlightDestination::distance).findFirst().orElse(0);
            }
            CargoPlanet target = planets.get(request.destination());
            if (target != null && !target.own()) {
                warnings.add(NOT_YOURS.formatted(destinationLabel)); // BR-07
            } else if (target != null) {
                if (!target.fighters()) {
                    warnings.add(NO_FIGHTERS.formatted(destinationLabel)); // BR-03
                }
                if (CargoLoading.stored(good) && loaded > 0) { // BR-08
                    Map<CargoGood, Integer> stock = destinations.computeIfAbsent(request.destination(),
                            p -> new EnumMap<>(target.goods()));
                    int free = CargoLoading.freeStorage(stock, good);
                    int amount = loaded * kind.perShip();
                    if (amount > free) {
                        warnings.add(STORAGE.formatted(destinationLabel, free, kind.unit()));
                    }
                    stock.merge(good, amount, Integer::sum);
                }
            }
            items.add(new CargoItem(request.id(), kind, request.origin(), name(request.origin()), request.destination(),
                    name(request.destination()), request.ships(), loaded, left, distance, turnNumber + distance,
                    List.copyOf(warnings)));
        }
        return items;
    }

    private String name(int planet) {
        return Optional.ofNullable(planets.get(planet)).map(CargoPlanet::name).orElse("");
    }

    private String label(int planet) {
        return Optional.ofNullable(planets.get(planet)).map(CargoPlanet::label).orElse(String.valueOf(planet));
    }
}
