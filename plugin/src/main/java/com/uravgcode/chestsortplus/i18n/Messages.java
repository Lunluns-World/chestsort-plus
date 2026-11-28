package com.uravgcode.chestsortplus.i18n;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NullMarked;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Translations for player-facing text, picked per player from the client language.
 * <p>
 * The bundled files are copied to {@code plugins/chestsort-plus/lang/} on first start; editing those files and running
 * {@code /chestsort reload} changes the text. Keys missing from an edited file fall back to the bundled text,
 * and languages without a file fall back to English. File names must be lower case, e.g. {@code zh_tw.yml}.
 */
@NullMarked
public final class Messages {
    public static final String FALLBACK = "en_us";
    private static final List<String> BUNDLED = List.of("en_us", "zh_tw", "zh_cn");

    private static final Pattern DOCUMENT_MARKER = Pattern.compile("(---|\\.\\.\\.)\\s*(#.*)?");

    private static volatile Map<String, Map<String, String>> languages = Map.of();

    private Messages() {
    }

    /**
     * Loads the bundled and edited language files.
     *
     * @return the names of edited files that could not be read; for those the previously loaded text is kept
     */
    public static List<String> load(JavaPlugin plugin) {
        final var previous = languages;
        final var loaded = new HashMap<String, Map<String, String>>();
        final var failed = new ArrayList<String>();
        final var directory = new File(plugin.getDataFolder(), "lang");

        for (final var language : BUNDLED) {
            final var resource = "lang/" + language + ".yml";
            final var file = new File(directory, language + ".yml");
            if (!file.exists()) plugin.saveResource(resource, false);

            final var bundled = new HashMap<String, String>();
            try (InputStream stream = plugin.getResource(resource);
                 Reader reader = stream == null ? null : new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                if (reader != null) {
                    final var yaml = new YamlConfiguration();
                    yaml.load(reader);
                    readInto(yaml, bundled);
                }
            } catch (IOException | InvalidConfigurationException | RuntimeException exception) {
                plugin.getComponentLogger().warn("could not read bundled {}: {}", resource, exception.getMessage());
            }
            loaded.put(language, bundled);
        }

        final var files = directory.listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            // the folder exists (resources were just saved into it) but cannot be listed: keep what is active now
            plugin.getComponentLogger().warn("could not list {}, keeping the previous text", directory);
            failed.add("lang/");
            previous.forEach((language, old) -> loaded.computeIfAbsent(language, _ -> new HashMap<>()).putAll(old));
        } else {
            final var knownTexts = Set.copyOf(loaded.getOrDefault(FALLBACK, Map.of()).keySet());
            for (final var file : files) {
                final var name = file.getName();
                if (!name.equals(name.toLowerCase(Locale.ROOT))) {
                    // one file per language: only lower-case names such as zh_tw.yml are read
                    plugin.getComponentLogger().warn("ignoring lang/{}: language files must be named in lower case, e.g. zh_tw.yml", name);
                    continue;
                }

                final var language = name.substring(0, name.length() - 4);
                final var messages = loaded.computeIfAbsent(language, _ -> new HashMap<>());
                try {
                    messages.putAll(readEdited(file, knownTexts));
                } catch (IOException | InvalidConfigurationException | RuntimeException | StackOverflowError exception) {
                    // a broken edited file must never stop the plugin from loading
                    plugin.getComponentLogger().warn("could not read lang/{}, keeping the previous text: {}", name, exception.getMessage());
                    failed.add(name);
                    final var old = previous.get(language);
                    if (old != null) messages.putAll(old);
                }
            }
        }

        languages = Map.copyOf(loaded);
        return List.copyOf(failed);
    }

    /**
     * Reads an edited language file as raw YAML, so that nothing is silently dropped or reinterpreted.
     * Every value must be non-blank text or a group of texts; leaving a line out is fine (the bundled text is used).
     */
    private static Map<String, String> readEdited(File file, Set<String> knownTexts) throws IOException, InvalidConfigurationException {
        var content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        // some Windows editors start UTF-8 files with a byte order mark
        if (content.startsWith("\uFEFF")) content = content.substring(1);
        final var options = new LoaderOptions();
        // a second block with the same name would otherwise silently replace the first one
        options.setAllowDuplicateKeys(false);
        // translation files have no use for anchors, aliases or merge keys; refusing them also rules out cycles
        options.setMaxAliasesForCollections(0);

        final Object root;
        try {
            root = new Yaml(new SafeConstructor(options)).load(content);
        } catch (YAMLException exception) {
            throw new InvalidConfigurationException(exception.getMessage(), exception);
        }

        final var texts = new HashMap<String, String>();
        if (root == null) {
            // an empty or comment-only file is fine; anything else that reads as nothing (e.g. "null") is a mistake
            final var empty = content.lines().map(String::strip)
                .allMatch(line -> line.isEmpty() || line.startsWith("#") || DOCUMENT_MARKER.matcher(line).matches());
            if (!empty) throw new InvalidConfigurationException("the file must contain keys and texts");
            return texts;
        }
        if (!(root instanceof Map<?, ?> map)) throw new InvalidConfigurationException("the file must contain keys and texts");
        readSection(map, "", knownTexts, texts);
        return texts;
    }

    private static void readSection(Map<?, ?> section, String prefix, Set<String> knownTexts, Map<String, String> texts)
        throws InvalidConfigurationException {
        for (final var entry : section.entrySet()) {
            if (!(entry.getKey() instanceof String name) || name.isBlank() || name.contains(".")) {
                throw new InvalidConfigurationException("'" + prefix + entry.getKey() + "' is not a valid key");
            }
            final var key = prefix + name;
            switch (entry.getValue()) {
                case String text when !text.isBlank() -> texts.put(key, text);
                case String _ -> throw new InvalidConfigurationException("'" + key + "' is blank (remove the line to use the default text)");
                case Map<?, ?> child when !knownTexts.contains(key) -> readSection(child, key + ".", knownTexts, texts);
                case null -> throw new InvalidConfigurationException("'" + key + "' is empty (remove the line to use the default text)");
                default -> throw new InvalidConfigurationException("'" + key + "' is not text (put it in quotes)");
            }
        }
    }

    private static void readInto(YamlConfiguration yaml, Map<String, String> target) {
        for (final var key : yaml.getKeys(true)) {
            if (yaml.isString(key)) target.put(key, yaml.getString(key, ""));
        }
    }

    /**
     * The language used for the receiver: players get their client language, everyone else gets English.
     */
    public static Locale localeOf(Object receiver) {
        return receiver instanceof Player player ? player.locale() : Locale.US;
    }

    /**
     * Text for the receiver's language: players get their client language, everyone else gets English.
     */
    public static String get(Object receiver, String key) {
        return get(localeOf(receiver), key);
    }

    public static String get(Locale locale, String key) {
        final var current = languages;
        for (final var language : candidates(locale)) {
            final var messages = current.get(language);
            if (messages == null) continue;

            final var message = messages.get(key);
            if (message != null) return message;
        }
        return key;
    }

    private static List<String> candidates(Locale locale) {
        final var language = locale.getLanguage().toLowerCase(Locale.ROOT);
        final var country = locale.getCountry().toLowerCase(Locale.ROOT);
        final var exact = country.isEmpty() ? language : language + "_" + country;

        if (language.equals("zh")) {
            final var traditional = country.equals("tw") || country.equals("hk") || country.equals("mo")
                || locale.getScript().equalsIgnoreCase("Hant");
            return List.of(exact, traditional ? "zh_tw" : "zh_cn", FALLBACK);
        }
        return List.of(exact, language, FALLBACK);
    }
}
