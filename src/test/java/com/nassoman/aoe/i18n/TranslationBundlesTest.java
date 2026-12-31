package com.nassoman.aoe.i18n;

import org.junit.jupiter.api.Test;

import java.text.MessageFormat;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * UC-036 BR-12: both languages define the same texts, and every text with parameters is a
 * valid message pattern.
 */
class TranslationBundlesTest {

    /** A parameter reference such as {0} or {1,choice,...}. */
    private static final Pattern PARAMETER = Pattern.compile("\\{\\d");

    @Test
    void br12_bothLanguagesDefineTheSameKeys() {
        Set<String> english = production(Texts.keys(Languages.ENGLISH));
        Set<String> german = production(Texts.keys(Languages.GERMAN));
        assertThat(english).isNotEmpty();
        Set<String> missingInGerman = new TreeSet<>(english);
        missingInGerman.removeAll(german);
        Set<String> onlyInGerman = new TreeSet<>(german);
        onlyInGerman.removeAll(english);
        assertThat(missingInGerman).as("keys without a German text").isEmpty();
        assertThat(onlyInGerman).as("German keys without an English text").isEmpty();
    }

    @Test
    void br12_patternsWithParametersParseAndQuoteTheirApostrophes() {
        for (var language : Languages.OFFERED) {
            for (String key : Texts.keys(language)) {
                String pattern = Texts.pattern(language, key);
                if (PARAMETER.matcher(pattern).find()) {
                    assertThatCode(() -> new MessageFormat(pattern, language)).as(key).doesNotThrowAnyException();
                    // a single ' would swallow the text after it: it must be written ''
                    assertThat(pattern.replace("''", "")).as(language + " " + key).doesNotContain("'");
                }
            }
        }
    }

    @Test
    void br12_germanTextsAreNotLeftInEnglish() {
        // a German text identical to its English one is fine for terms (BR-02); catch whole sentences
        Set<String> untranslated = new TreeSet<>();
        for (String key : production(Texts.keys(Languages.GERMAN))) {
            String english = Texts.pattern(Languages.ENGLISH, key);
            if (key.endsWith(".pageTitle")) {
                continue; // e.g. "Hall of Fame | Ashes of Empire": names only (BR-02)
            }
            if (english != null && english.equals(Texts.pattern(Languages.GERMAN, key)) && english.split(" ").length > 4) {
                untranslated.add(key);
            }
        }
        assertThat(untranslated).as("German texts still in English").isEmpty();
    }

    private static Set<String> production(Set<String> keys) {
        Set<String> result = new TreeSet<>(keys);
        result.removeIf(key -> key.startsWith("test."));
        return result;
    }
}
