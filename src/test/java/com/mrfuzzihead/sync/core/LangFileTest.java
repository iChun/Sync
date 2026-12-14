package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Pins the packaged language resources. A missing key only shows up in game as a raw translation token (or, for
 * {@code ChatComponentTranslation}, as dropped or surplus arguments), so the checks here are key parity, key presence
 * and format placeholder parity rather than prose. Every packaged locale is complete and must carry exactly the same
 * key set as {@code en_US}.
 */
public class LangFileTest {

    private static final String LANG_DIR = "/assets/sync/lang/";

    /**
     * Classpath directories cannot be listed reliably from a test, so the shipped locales are declared explicitly.
     */
    private static final String[] LOCALES = { "de_DE", "en_US", "es_ES", "ko_KR", "ru_RU" };

    /** The config options declared in {@code Sync.preLoad}; each needs a {@code .name} and a {@code .comment}. */
    private static final String[] CONFIG_OPTIONS = { "shellConstructionPowerRequirement",
        "shellStoragePowerRequirement", "allowCrossDimensional", "reduceHealthOnDeathSync",
        "damageGivenOnShellConstruction", "overrideDeathIfThereAreAvailableShells", "prioritizeHomeShellOnDeath",
        "crossDimensionalSyncingOnDeath", "allowChunkLoading", "hardcoreMode", "ratioRF", "showAllShellInfoInGui" };

    private static final String[] WAILA_KEYS = { "sync.waila.owner", "sync.waila.progress", "sync.waila.entity",
        "sync.waila.active", "sync.waila.powerout" };

    /** The command keys every locale must carry, so {@code /sync clear} never renders a raw token. */
    private static final String[] COMMAND_KEYS = { "chat.command.clear.success", "chat.command.clear.usage" };

    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[sd]");

    /** A placeholder or an escaped literal percent, i.e. the only valid uses of {@code '%'}. */
    private static final Pattern VALID_PERCENT = Pattern.compile("%(?:\\d+\\$)?[sd]|%%");

    private static final Map<String, LangFile> FILES = new LinkedHashMap<>();

    @BeforeClass
    public static void loadEveryLocale() {
        for (String locale : LOCALES) {
            FILES.put(locale, load(locale));
        }
    }

    @Test
    public void enUsHasTheCommandAndConfigKeys() {
        LangFile english = FILES.get("en_US");

        assertNotNull("en_US.lang was not loaded", english);

        Set<String> expected = new LinkedHashSet<>();
        for (String option : CONFIG_OPTIONS) {
            expected.add("sync.config.prop." + option + ".name");
            expected.add("sync.config.prop." + option + ".comment");
        }
        expected.add("chat.command.clear.success");
        expected.add("chat.command.clear.usage");
        expected.add("chat.command.sync.usage");
        for (String waila : WAILA_KEYS) {
            expected.add(waila);
        }

        List<String> missing = new ArrayList<>();
        for (String key : expected) {
            if (!english.entries.containsKey(key)) {
                missing.add(key);
            }
        }
        assertTrue("en_US.lang is missing " + missing, missing.isEmpty());
    }

    @Test
    public void noLanguageFileDefinesADuplicateKey() {
        for (LangFile file : FILES.values()) {
            Set<String> seen = new LinkedHashSet<>();
            List<String> duplicates = new ArrayList<>();
            for (String key : file.keys) {
                if (!seen.add(key)) {
                    duplicates.add(key);
                }
            }
            assertTrue(file.locale + ".lang defines duplicate keys " + duplicates, duplicates.isEmpty());
        }
    }

    @Test
    public void formatPlaceholderCountsMatchEnglish() {
        LangFile english = FILES.get("en_US");

        for (LangFile file : FILES.values()) {
            for (Map.Entry<String, String> entry : file.entries.entrySet()) {
                String key = entry.getKey();
                if (!english.entries.containsKey(key)) {
                    continue;
                }
                List<String> expected = placeholders(english.entries.get(key));
                List<String> actual = placeholders(entry.getValue());
                assertEquals(
                    file.locale + ".lang has the wrong placeholder count for '"
                        + key
                        + "' (en_US has "
                        + expected
                        + ", this file has "
                        + actual
                        + ")",
                    expected.size(),
                    actual.size());
            }
        }
    }

    @Test
    public void noFileContainsAStrayPercent() {
        for (LangFile file : FILES.values()) {
            for (Map.Entry<String, String> entry : file.entries.entrySet()) {
                String remainder = VALID_PERCENT.matcher(entry.getValue())
                    .replaceAll("");
                assertTrue(
                    file.locale + ".lang has a stray '%' in '" + entry.getKey() + "': " + entry.getValue(),
                    remainder.indexOf('%') < 0);
            }
        }
    }

    @Test
    public void everyPackagedLocaleHasTheSameKeysAsEnglish() {
        LangFile english = FILES.get("en_US");
        Set<String> expected = new LinkedHashSet<>(english.keys);

        for (LangFile file : FILES.values()) {
            Set<String> actual = new LinkedHashSet<>(file.keys);
            List<String> missing = new ArrayList<>();
            for (String key : expected) {
                if (!actual.contains(key)) {
                    missing.add(key);
                }
            }
            List<String> extra = new ArrayList<>();
            for (String key : actual) {
                if (!expected.contains(key)) {
                    extra.add(key);
                }
            }
            assertTrue(file.locale + ".lang is missing keys from en_US: " + missing, missing.isEmpty());
            assertTrue(file.locale + ".lang has extra keys not in en_US: " + extra, extra.isEmpty());
        }
    }

    @Test
    public void commandKeysAreDeclaredTogetherPerLocale() {
        // Every packaged locale is complete, so both command keys must be present in every file.
        // A half-translated command is the failure mode that produces a raw key or a dropped argument at runtime,
        // so require both or neither.
        for (LangFile file : FILES.values()) {
            boolean hasSuccess = file.entries.containsKey(COMMAND_KEYS[0]);
            boolean hasUsage = file.entries.containsKey(COMMAND_KEYS[1]);

            assertEquals(
                file.locale + ".lang must declare both command keys or neither (success="
                    + hasSuccess
                    + ", usage="
                    + hasUsage
                    + ")",
                hasSuccess,
                hasUsage);
        }
    }

    private static LangFile load(String locale) {
        String path = LANG_DIR + locale + ".lang";
        InputStream stream = LangFileTest.class.getResourceAsStream(path);

        assertNotNull(
            "Missing classpath resource " + path + " - the test run needs build/resources/main on the classpath",
            stream);
        try {
            return parse(locale, stream);
        } finally {
            closeQuietly(stream);
        }
    }

    private static LangFile parse(String locale, InputStream stream) {
        LangFile file = new LangFile(locale);
        BufferedReader reader = null;

        try {
            reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.charAt(0) == '#') {
                    continue;
                }
                int separator = trimmed.indexOf('=');
                if (separator < 0) {
                    continue;
                }
                String key = trimmed.substring(0, separator)
                    .trim();
                String value = trimmed.substring(separator + 1)
                    .trim();
                file.keys.add(key);
                if (!file.entries.containsKey(key)) {
                    file.entries.put(key, value);
                }
            }
        } catch (IOException e) {
            throw new AssertionError("Failed to read " + locale + ".lang from the classpath", e);
        } finally {
            closeQuietly(reader);
        }
        return file;
    }

    private static List<String> placeholders(String value) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
            // Nothing useful to do while closing a classpath resource.
        }
    }

    private static final class LangFile {

        private final String locale;
        private final Map<String, String> entries = new LinkedHashMap<>();
        private final List<String> keys = new ArrayList<>();

        private LangFile(String locale) {
            this.locale = locale;
        }
    }
}
