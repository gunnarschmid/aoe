package com.nassoman.aoe;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.theme.aura.Aura;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Map;

@SpringBootApplication
@EnableScheduling
@StyleSheet(value = Aura.STYLESHEET, layer = "aura")
@StyleSheet("styles.css") // Your custom styles
@Push
public class Application implements AppShellConfigurator {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    /**
     * The game's own icon instead of Vaadin's (spec/design-system.md, "Icon"). The ICO comes first
     * with an explicit size: Safari takes it, while browsers that can show SVG icons prefer the
     * SVG after it. The touch icon is for home screens.
     */
    @Override
    public void configurePage(AppShellSettings settings) {
        settings.addLink("favicon.ico", Map.of("rel", "icon", "sizes", "32x32"));
        settings.addLink("icons/favicon.svg", Map.of("rel", "icon", "type", "image/svg+xml"));
        settings.addFavIcon("apple-touch-icon", "icons/apple-touch-icon.png", "180x180");
        settings.addMetaTag("theme-color", "#070c15");
    }

}
