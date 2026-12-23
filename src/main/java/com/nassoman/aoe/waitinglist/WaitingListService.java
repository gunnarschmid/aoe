package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.HomePlanetPreference;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Joining, changing and leaving the waiting lists (UC-010).
 * <p>
 * {@code list_position} is the order of joining within a list: the next join gets the
 * highest number plus one and numbers are never reused. The position a user sees is
 * derived from it (BR-05), so nobody has to be renumbered when someone leaves.
 */
@Service
public class WaitingListService {

    /** BR-01 */
    public static final int HOME_PLANETS = 8;

    private static final Comparator<WaitingListEntry> JOIN_ORDER =
            Comparator.comparingInt(WaitingListEntry::getListPosition).thenComparing(WaitingListEntry::getId);

    private final WaitingListEntryRepository entries;
    private final SeatService seats;
    private final AppUserRepository users;
    private final PlanetTemplateRepository planets;
    private final Clock clock;

    public WaitingListService(WaitingListEntryRepository entries, AppUserRepository users,
                              PlanetTemplateRepository planets, SeatService seats, Optional<Clock> clock) {
        this.seats = seats;
        this.entries = entries;
        this.users = users;
        this.planets = planets;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /** Main Flow step 3: planets 1–8 with their names. */
    @Transactional(readOnly = true)
    public List<HomePlanet> homePlanets() {
        return planets.findAllByOrderByPlanetNumber().stream()
                .filter(planet -> planet.getPlanetNumber() <= HOME_PLANETS)
                .map(planet -> new HomePlanet(planet.getPlanetNumber(), planet.getDefaultName()))
                .toList();
    }

    /** Main Flow step 1, BR-07. */
    @Transactional(readOnly = true)
    public WaitingListOverview overview(String username) {
        Map<WaitingListType, Integer> waiting = new EnumMap<>(WaitingListType.class);
        Map<WaitingListType, OwnEntry> own = new EnumMap<>(WaitingListType.class);
        Optional<AppUser> user = user(username);
        for (WaitingListType type : WaitingListType.values()) {
            List<WaitingListEntry> list = waitingOn(type);
            waiting.put(type, list.size());
            for (int i = 0; i < list.size(); i++) {
                WaitingListEntry entry = list.get(i);
                if (user.isPresent() && entry.getUser().getId().equals(user.get().getId())) {
                    own.put(type, new OwnEntry(type, i + 1, preferences(entry), wishes(entry)));
                }
            }
        }
        return new WaitingListOverview(waiting, own);
    }

    /**
     * Main Flow step 6, AF-2 step 3. Returns false when the user may not join (the admin,
     * BR-06) or already waits on this list (BR-03).
     */
    @Transactional
    public boolean join(String username, WaitingListType type, List<Integer> preferences) {
        return join(username, type, preferences, GameWishes.NONE);
    }

    /** Main Flow steps 4a and 6: with game wishes, which only the new-game list keeps (BR-08). */
    @Transactional
    public boolean join(String username, WaitingListType type, List<Integer> preferences, GameWishes wishes) {
        List<Integer> wanted = type == WaitingListType.STANDBY ? List.of() : validPreferences(preferences);
        Optional<AppUser> user = user(username).filter(u -> u.getRole() == Role.USER);
        if (user.isEmpty() || entries.findByUserAndListTypeAndStatus(user.get(), type, WaitingListStatus.WAITING).isPresent()) {
            return false;
        }
        WaitingListEntry entry = new WaitingListEntry();
        entry.setUser(user.get());
        entry.setListType(type);
        entry.setListPosition(entries.findTopByListTypeOrderByListPositionDesc(type)
                .map(WaitingListEntry::getListPosition).orElse(0) + 1);
        entry.setCreatedAt(Instant.now(clock));
        entry.setStatus(WaitingListStatus.WAITING);
        addPreferences(entry, wanted);
        if (type == WaitingListType.NEW_GAME) {
            setWishes(entry, wishes);
        }
        entries.save(entry);
        return true;
    }

    /** AF-4, BR-04: the entry keeps its place. Returns false without a WAITING new-game entry. */
    @Transactional
    public boolean changePreferences(String username, List<Integer> preferences) {
        return changePreferences(username, preferences, null);
    }

    /**
     * AF-4 with game wishes; {@code wishes} null keeps the current ones. The entry keeps its
     * place (BR-04).
     */
    @Transactional
    public boolean changePreferences(String username, List<Integer> preferences, GameWishes wishes) {
        List<Integer> wanted = validPreferences(preferences);
        Optional<WaitingListEntry> entry = user(username).flatMap(user ->
                entries.findByUserAndListTypeAndStatus(user, WaitingListType.NEW_GAME, WaitingListStatus.WAITING));
        if (entry.isEmpty()) {
            return false;
        }
        // Delete the old rows first: Hibernate would insert the new ones before deleting
        // the old, which breaks the unique rank and planet per entry.
        List.copyOf(entry.get().getPreferences()).forEach(entry.get()::removeHomePlanetPreference);
        entries.saveAndFlush(entry.get());
        addPreferences(entry.get(), wanted);
        if (wishes != null) {
            setWishes(entry.get(), wishes);
        }
        return true;
    }

    /**
     * AF-5. Returns false when the user has no WAITING entry on that list. A seat offered to
     * the entry goes to the next stand-by player (UC-024 AF-2).
     */
    @Transactional
    public boolean withdraw(String username, WaitingListType type) {
        Optional<WaitingListEntry> entry = user(username).flatMap(user ->
                entries.findByUserAndListTypeAndStatus(user, type, WaitingListStatus.WAITING));
        entry.ifPresent(e -> {
            e.setStatus(WaitingListStatus.WITHDRAWN);
            seats.withdrawn(e);
        });
        return entry.isPresent();
    }

    /** BR-01: home planets 1–8, each at most once, in the given order. */
    static List<Integer> validPreferences(List<Integer> preferences) {
        List<Integer> wanted = preferences == null ? List.of() : List.copyOf(preferences);
        boolean valid = wanted.size() <= HOME_PLANETS
                && wanted.stream().allMatch(n -> n >= 1 && n <= HOME_PLANETS)
                && new HashSet<>(wanted).size() == wanted.size();
        if (!valid) {
            throw new IllegalArgumentException("Preferences must be distinct home planets 1–8: " + wanted);
        }
        return wanted;
    }

    private List<WaitingListEntry> waitingOn(WaitingListType type) {
        return entries.findByListTypeAndStatusOrderByListPosition(type, WaitingListStatus.WAITING).stream()
                .sorted(JOIN_ORDER).toList();
    }

    private static List<Integer> preferences(WaitingListEntry entry) {
        return entry.getPreferences().stream()
                .sorted(Comparator.comparingInt(HomePlanetPreference::getPreferenceRank))
                .map(HomePlanetPreference::getPlanetNumber).toList();
    }

    private static GameWishes wishes(WaitingListEntry entry) {
        return new GameWishes(entry.getTurnIntervalWish(), entry.getEarlyEvaluationWish());
    }

    private static void setWishes(WaitingListEntry entry, GameWishes wishes) {
        GameWishes given = wishes == null ? GameWishes.NONE : wishes;
        entry.setTurnIntervalWish(given.turnIntervalDays());
        entry.setEarlyEvaluationWish(given.earlyEvaluation());
    }

    private static void addPreferences(WaitingListEntry entry, List<Integer> planetNumbers) {
        for (int i = 0; i < planetNumbers.size(); i++) {
            HomePlanetPreference preference = new HomePlanetPreference();
            preference.setPreferenceRank(i + 1);
            preference.setPlanetNumber(planetNumbers.get(i));
            entry.addHomePlanetPreference(preference);
        }
    }

    private Optional<AppUser> user(String username) {
        return username == null ? Optional.empty() : users.findByUsernameKey(AppUser.usernameKey(username));
    }
}
