package com.nassoman.aoe.bots;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The bot type registry (UC-034 BR-07): every {@link BotType} bean, in their {@code @Order}. */
@Component
public class BotTypes {

    private final List<BotType> types;

    public BotTypes(List<BotType> types) {
        this.types = List.copyOf(types);
    }

    /** AF-8: empty when no bot type is registered. */
    public List<BotType> all() {
        return types;
    }

    public Optional<BotType> find(String key) {
        return types.stream().filter(t -> t.key().equals(key)).findFirst();
    }

    public boolean exists(String key) {
        return key != null && find(key).isPresent();
    }

    public String label(String key) {
        return find(key).map(BotType::label).orElse(key);
    }

    public String description(String key) {
        return find(key).map(BotType::description).orElse("");
    }
}
