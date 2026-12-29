package de.discordclouddrive.ui;

import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.Rectangle;

import java.util.Random;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DriveBanner extends Region {

    private final Canvas sky = new Canvas();

    static StackPane create(final Label driveName, final Label location) {
        final StackPane badge = style(new StackPane(icon("drive")), "drive-badge");
        final VBox description = new VBox(4, driveName, location);
        description.setAlignment(Pos.CENTER_LEFT);
        final HBox title = style(row(17, badge, description), "banner-content");
        final StackPane banner = new StackPane(new DriveBanner(), title);
        final Rectangle clip = new Rectangle();

        clip.setArcWidth(26);
        clip.setArcHeight(26);
        clip.widthProperty().bind(banner.widthProperty());
        clip.heightProperty().bind(banner.heightProperty());
        banner.setClip(clip);
        banner.setMinHeight(122);
        banner.setMaxHeight(122);

        return banner;
    }

    private DriveBanner() {
        this.getChildren().add(this.sky);
        this.setMouseTransparent(true);
    }

    @Override
    protected void layoutChildren() {
        final double width = this.getWidth();
        final double height = this.getHeight();
        if (width <= 0 || height <= 0) return;

        this.sky.setWidth(width);
        this.sky.setHeight(height);

        final GraphicsContext graphics = this.sky.getGraphicsContext2D();
        final Random random = new Random(87);
        graphics.setFill(new RadialGradient(0, 0, width * 0.77, height * 0.83, width * 0.56, false, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#fab8af")), new Stop(0.24, Color.web("#b477e2")), new Stop(0.58, Color.web("#5950b6")), new Stop(1, Color.web("#2e2c62"))));
        graphics.fillRect(0, 0, width, height);

        for (int index = 0; index < 85; index++) {
            final double size = random.nextDouble(0.5, 2.2);
            graphics.setFill(Color.rgb(255, 255, 255, random.nextDouble(0.3, 0.9)));
            graphics.fillOval(random.nextDouble(width), random.nextDouble(height * 0.7), size, size);
        }

        final double sun = width * 0.77;
        graphics.setFill(Color.web("#ffdfcf"));
        graphics.fillOval(sun - 23, height * 0.30, 46, 46);
        graphics.setStroke(Color.web("#ffebed", 0.33));
        graphics.setLineWidth(0.8);

        for (int radius = 36; radius <= 68; radius += 16)
            graphics.strokeOval(sun - radius, height * 0.30 + 23 - radius, radius * 2, radius * 2);

        this.ridge(graphics, random, "#7460b8", width, height, 0.51, 0.18);
        this.ridge(graphics, random, "#504591", width, height, 0.64, 0.15);
        this.ridge(graphics, random, "#36346f", width, height, 0.79, 0.14);
        this.ridge(graphics, random, "#232450", width, height, 0.94, 0.12);

        graphics.setFill(new LinearGradient(0, 0, 0.71, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.web("#26254e")), new Stop(0.46, Color.web("#282753", 0.9)), new Stop(1, Color.TRANSPARENT)));
        graphics.fillRect(0, 0, width, height);
    }

    private void ridge(final GraphicsContext graphics, final Random random, final String color, final double width,
                       final double height, final double base, final double amplitude) {
        final double phase = random.nextDouble(6);
        graphics.setFill(Color.web(color));
        graphics.beginPath();
        graphics.moveTo(0, height);

        for (double position = 0; position < width + 5; position += 4) {
            final double distance = position / width - 0.77;
            final double slope = Math.cos(distance * 16) + Math.sin(distance * 35 + phase) * 0.38;
            final double level = height * (base + slope * amplitude) + random.nextDouble(-2, 2);
            graphics.lineTo(position, level);
        }

        graphics.lineTo(width, height);
        graphics.closePath();
        graphics.fill();

        if (base < 0.75) return;

        for (double position = width * 0.46; position < width; position += random.nextDouble(3, 8)) {
            final double size = random.nextDouble(8, 24) + Math.max(0, position / width - 0.86) * 280;
            final double top = height - size;

            for (int tier = 0; tier < 3; tier++) {
                final double treeWidth = size * (0.10 + tier * 0.032);
                final double tip = top + tier * size * 0.23;
                graphics.fillPolygon(new double[]{position, position + treeWidth, position - treeWidth},
                    new double[]{tip, tip + size * 0.56, tip + size * 0.56}, 3);
            }
        }
    }
}
