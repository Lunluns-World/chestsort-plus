package com.uravgcode.chestsortplus.update;

import com.google.gson.JsonParser;
import com.uravgcode.chestsortplus.PluginInfo;
import com.uravgcode.chestsortplus.i18n.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.jspecify.annotations.NullMarked;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

@NullMarked
public final class UpdateChecker {
    private static final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();

    private static final HttpRequest httpRequest = HttpRequest.newBuilder()
        .uri(URI.create("https://api.github.com/repos/Lunluns-World/chestsort-plus/releases/latest"))
        .timeout(Duration.ofSeconds(5))
        .header("Accept", "application/vnd.github+json")
        .GET()
        .build();

    private UpdateChecker() {
    }

    /** The repository has not published any release yet. */
    private static final class NoReleaseException extends RuntimeException {
        private NoReleaseException() {
            super(null, null, false, false);
        }
    }

    private static CompletableFuture<ComparableVersion> fetchLatestVersion() {
        return httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofString())
            .thenApply(response -> {
                if (response.statusCode() == 404) throw new NoReleaseException();
                final var json = JsonParser.parseString(response.body()).getAsJsonObject();
                final var tagName = json.get("tag_name").getAsString();
                return new ComparableVersion(tagName);
            });
    }

    public static void checkForUpdate(ComponentLogger logger) {
        try {
            final var version = new ComparableVersion(PluginInfo.VERSION);
            final var latestVersion = fetchLatestVersion().get();
            if (latestVersion.compareTo(version) > 0) {
                logger.info(Component.text("A new version is available: " + latestVersion, NamedTextColor.GREEN));
            }
        } catch (Exception _) {
        }
    }

    public static void sendVersionInfo(Audience audience) {
        // read the language once here; the reply is sent from the HTTP thread
        final var locale = Messages.localeOf(audience);
        audience.sendMessage(Component.text(Messages.get(locale, "update.checking")).decorate(TextDecoration.ITALIC));

        fetchLatestVersion().thenAccept(latestVersion -> {
                audience.sendMessage(Component.text(Messages.get(locale, "update.version"))
                    .append(Component.text(PluginInfo.VERSION, NamedTextColor.GREEN)));

                final var version = new ComparableVersion(PluginInfo.VERSION);
                final var comparison = latestVersion.compareTo(version);
                if (comparison == 0) {
                    audience.sendMessage(Component.text(Messages.get(locale, "update.up-to-date"), NamedTextColor.GREEN));
                } else if (comparison > 0) {
                    audience.sendMessage(Component.text(Messages.get(locale, "update.latest-version"))
                        .append(Component.text(latestVersion.toString(), NamedTextColor.GREEN)));
                    audience.sendMessage(Component.text(Messages.get(locale, "update.download"))
                        .append(Component.text("Github", TextColor.color(0x59636e))
                            .clickEvent(ClickEvent.openUrl("https://github.com/Lunluns-World/chestsort-plus/releases"))));
                } else {
                    audience.sendMessage(Component.text(Messages.get(locale, "update.latest-version"))
                        .append(Component.text(latestVersion.toString(), NamedTextColor.GREEN)));
                    audience.sendMessage(Component.text(Messages.get(locale, "update.newer"), NamedTextColor.RED));
                }
            })
            .exceptionally(exception -> {
                audience.sendMessage(Component.text(Messages.get(locale, "update.version"))
                    .append(Component.text(PluginInfo.VERSION, NamedTextColor.GREEN)));
                final var noRelease = exception instanceof NoReleaseException || exception.getCause() instanceof NoReleaseException;
                audience.sendMessage(noRelease
                    ? Component.text(Messages.get(locale, "update.no-release"), NamedTextColor.YELLOW)
                    : Component.text(Messages.get(locale, "update.failed"), NamedTextColor.RED));
                return null;
            });
    }
}
