package com.nassoman.aoe.neutral;

import com.nassoman.aoe.i18n.Texts;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The strategy registry (UC-026 BR-01): every {@link NeutralStrategy} bean, in their
 * {@code @Order}, plus the option {@link #RANDOM}.
 */
@Component
public class NeutralStrategies {

    /** Default for new games (UC-026 Main Flow step 1). */
    public static final String DEFAULT = "CLASSIC";

    /** Option, not a strategy: one random draw per neutral planet (UC-026 BR-03). */
    public static final String RANDOM = "RANDOM";

    static final String RANDOM_LABEL = "neutral.RANDOM.label";
    static final String RANDOM_DESCRIPTION = "neutral.RANDOM.description";

    private final List<NeutralStrategy> strategies;

    public NeutralStrategies(List<NeutralStrategy> strategies) {
        this.strategies = List.copyOf(strategies);
    }

    public List<NeutralStrategy> all() {
        return strategies;
    }

    public Optional<NeutralStrategy> find(String key) {
        return strategies.stream().filter(s -> s.key().equals(key)).findFirst();
    }

    /** Main Flow step 1: the registered strategies in their order, then {@link #RANDOM}. */
    public List<String> options() {
        List<String> options = new ArrayList<>(strategies.stream().map(NeutralStrategy::key).toList());
        options.add(RANDOM);
        return options;
    }

    public String label(String option) {
        return RANDOM.equals(option) ? Texts.t(RANDOM_LABEL)
                : find(option).map(st -> translated("neutral." + st.key() + ".label", st.label())).orElse(option);
    }

    public String description(String option) {
        return RANDOM.equals(option) ? Texts.t(RANDOM_DESCRIPTION)
                : find(option).map(st -> translated("neutral." + st.key() + ".description", st.description())).orElse("");
    }

    /** True for a registered key or {@link #RANDOM}. */
    public boolean isOption(String key) {
        return RANDOM.equals(key) || find(key).isPresent();
    }

    /** The strategy a neutral planet gets for the game's setting (UC-026 BR-02, BR-03). */
    public String forPlanet(String option, RandomGenerator random) {
        if (RANDOM.equals(option)) {
            return strategies.get(random.nextInt(strategies.size())).key();
        }
        return find(option).orElseThrow(() -> new IllegalArgumentException("Unknown neutral strategy " + option)).key();
    }

    /** UC-036: in the language in effect; a strategy without texts in the bundles keeps its own. */
    private static String translated(String key, String own) {
        return Texts.has(key) ? Texts.t(key) : own;
    }
}
