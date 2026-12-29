package de.discordclouddrive.ui;

import com.sun.net.httpserver.HttpServer;
import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.configuration.SettingsStore;
import de.discordclouddrive.discord.client.DiscordDirectory.Choice;
import javafx.application.Platform;
import javafx.scene.control.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Timeout(20)
class DiscordPickerTest {

    @TempDir
    Path folder;

    private static <T> T onScreen(final Callable<T> operation) throws InterruptedException, ExecutionException, TimeoutException {
        final FutureTask<T> task = new FutureTask<>(operation);
        Platform.runLater(task);

        return task.get(5, TimeUnit.SECONDS);
    }

    @BeforeAll
    static void start() {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @AfterAll
    static void stop() {
        if (!java.awt.GraphicsEnvironment.isHeadless()) Platform.exit();
    }

    @Test
    void filtersTrashByPathAndDisablesEmptyingDuringSearch() throws Exception {
        onScreen(() -> {
            final DeletionPanel panel = new DeletionPanel();
            panel.connection(true);
            final TrashItem item = new TrashItem(2, 1, "/Photos/Beach.png", 1, false);
            panel.update(DeletionStats.EMPTY, List.of(item, new TrashItem(3, 1, "/Audio", 2, true)));
            final ListView<?> list = (ListView<?>) panel.lookup("#trash-items");
            final TextField search = (TextField) panel.lookup("#trash-search");
            final Button empty = (Button) panel.lookup(".destructive");
            assertEquals(2, list.getItems().size());
            search.setText("photos");
            assertEquals(List.of(item), list.getItems());
            assertTrue(empty.isDisabled());
            search.clear();
            assertFalse(empty.isDisabled());
            panel.connection(false);
            assertTrue(list.getItems().isEmpty());
            assertTrue(search.isDisabled());
            return null;
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void changingServersDiscardsLateResponsesAndClearsConsent() throws IOException, InterruptedException, ExecutionException, TimeoutException {
        final DrivePreferences preferences = new SettingsStore(this.folder).preferences();
        final CountDownLatch slow = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");

        try (final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                try (exchange) {
                    final String path = exchange.getRequestURI().getPath();
                    if (path.equals("/guilds/1/channels")) {
                        slow.countDown();

                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (final InterruptedException _) {
                            Thread.currentThread().interrupt();
                        }
                    }

                    final String json = switch (path) {
                        case "/users/@me/guilds" -> "[{\"id\":\"1\",\"name\":\"A\"},{\"id\":\"2\",\"name\":\"B\"}]";
                        case "/guilds/2/channels" -> "[{\"id\":\"22\",\"type\":0,\"name\":\"aktuell\"}]";
                        default -> "[{\"id\":\"11\",\"type\":0,\"name\":\"alt\"}]";
                    };
                    final byte[] response = json.getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, response.length);
                    exchange.getResponseBody().write(response);
                }
            });
            server.start();
            final DiscordPicker picker = onScreen(() -> new DiscordPicker(preferences, base));
            final ComboBox<Choice> guild = onScreen(() -> (ComboBox<Choice>) picker.lookup("#guild"));
            final ComboBox<Choice> channel = onScreen(() -> (ComboBox<Choice>) picker.lookup("#channel"));
            final CountDownLatch loaded = new CountDownLatch(1);
            final CountDownLatch channels = new CountDownLatch(1);

            onScreen(() -> {
                guild.disabledProperty().addListener((_, _, disabled) -> {
                    if (!disabled) loaded.countDown();
                });
                channel.disabledProperty().addListener((_, _, disabled) -> {
                    if (!disabled) channels.countDown();
                });
                ((PasswordField) picker.lookup("#token")).setText("test-token-without-secrets");

                return null;
            });

            assertTrue(loaded.await(5, TimeUnit.SECONDS));
            onScreen(() -> {
                guild.getSelectionModel().selectFirst();
                return null;
            });
            assertTrue(slow.await(4, TimeUnit.SECONDS));
            onScreen(() -> {
                guild.getSelectionModel().selectLast();
                return null;
            });
            assertTrue(channels.await(4, TimeUnit.SECONDS));
            release.countDown();

            onScreen(() -> {
                channel.getSelectionModel().selectFirst();
                assertEquals("22", picker.destination().id());
                final CheckBox consent = (CheckBox) picker.lookup("#consent");
                consent.setSelected(true);
                picker.validateSelection();
                ((PasswordField) picker.lookup("#token")).clear();
                assertFalse(consent.isSelected());
                assertNull(picker.destination());
                assertThrows(IOException.class, picker::validateSelection);
                return null;
            });
        } finally {
            release.countDown();
            server.stop(0);
        }
    }
}
