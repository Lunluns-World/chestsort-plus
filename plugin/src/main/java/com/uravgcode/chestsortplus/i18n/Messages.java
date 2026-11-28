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
import java.util.TreeMap;

/**
 * Translations for player-facing text, picked per player from the client language.
 * <p>
 * The bundled files are copied to {@code plugins/chestsort-plus/lang/} on first start; editing those files and running
 * {@code /chestsort reload} changes the text. Keys missing from an edited file fall back to the bundled text,
 * and languages without a file fall back to English.
 */
@NullMarked
public final class Messages {
    public static final String FALLBACK = "en_us";
    private static final List<String> BUNDLED = List.of("en_us", "zh_tw", "zh_cn");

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
            } catch (IOException | InvalidConfigurationException exception) {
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
            final var filesByLanguage = new TreeMap<String, List<File>>();
            for (final var file : files) {
                final var name = file.getName();
                final var language = name.substring(0, name.length() - 4).toLowerCase(Locale.ROOT);
                filesByLanguage.computeIfAbsent(language, _ -> new ArrayList<>()).add(file);
            }

            filesByLanguage.forEach((language, languageFiles) -> {
                final var messages = loaded.computeIfAbsent(language, _ -> new HashMap<>());
                try {
                    if (languageFiles.size() > 1) {
                        throw new InvalidConfigurationException("more than one file for the same language");
                    }
                    final var file = languageFiles.getFirst();
                    validate(file, knownTexts);
                    final var yaml = new YamlConfiguration();
                    yaml.load(file);
                    readInto(yaml, messages);
                } catch (IOException | InvalidConfigurationException exception) {
                    final var names = languageFiles.stream().map(File::getName).sorted().toList();
                    plugin.getComponentLogger().warn("could not read lang/{}, keeping the previous text: {}",
                        String.join(", lang/", names), exception.getMessage());
                    failed.addAll(names);
                    final var old = previous.get(language);
                    if (old != null) messages.putAll(old);
                }
            });
        }

        languages = Map.copyOf(loaded);
        return List.copyOf(failed);
    }

    /**
     * Checks the raw file, before Bukkit drops empty values: every value must be text, or a group of texts.
     * Leaving a line out is fine (the bundled text is used), but an empty value is most likely an editing mistake.
     */
    private static void validate(File file, Set<String> knownTexts) throws IOException, InvalidConfigurationException {
        final Object root;
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(reader);
        } catch (YAMLException exception) {
            throw new InvalidConfigurationException(exception.getMessage(), exception);
        }
        if (root == null) return;
        if (!(root instanceof Map<?, ?> map)) throw new InvalidConfigurationException("the file must contain keys and texts");
        validateSection(map, "", knownTexts);
    }

    private static void validateSection(Map<?, ?> section, String prefix, Set<String> knownTexts) throws InvalidConfigurationException {
        for (final var entry : section.entrySet()) {
            final var key = prefix + entry.getKey();
            switch (entry.getValue()) {
                case String _ -> {
                }
                case Map<?, ?> child when !knownTexts.contains(key) -> validateSection(child, key + ".", knownTexts);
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
