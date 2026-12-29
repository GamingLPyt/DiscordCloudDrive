package de.discordclouddrive.ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.Node;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.shape.SVGPath;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class Design {

    private Design() {
    }

    static <T extends Node> T style(final T node, final String name) {
        node.getStyleClass().add(name);

        return node;
    }

    static Label label(final String text, final String name) {
        return style(new Label(text), name);
    }

    static Label hint(final String text) {
        final Label label = label(text, "hint");
        label.setWrapText(true);

        return label;
    }

    static Region space() {
        final Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        VBox.setVgrow(space, Priority.ALWAYS);

        return space;
    }

    static HBox row(final double gap, final Node... children) {
        final HBox row = new HBox(gap, children);
        row.setAlignment(Pos.CENTER_LEFT);

        return row;
    }

    static HBox columns(final Node first, final Node second) {
        final HBox columns = row(18, first, second);

        for (final Node child : columns.getChildren()) {
            HBox.setHgrow(child, Priority.ALWAYS);
            if (child instanceof final Region region) {
                region.setMinWidth(0);
                region.setPrefWidth(1);
            }
        }

        return columns;
    }

    static VBox field(final String text, final Control control) {
        final Label label = label(text, "field-label");
        label.setLabelFor(control);
        control.setMaxWidth(Double.MAX_VALUE);
        control.setMinWidth(0);

        return new VBox(7, label, control);
    }

    static VBox card(final String icon, final String title, final Node... content) {
        final VBox box = style(new VBox(15), "card");
        box.getChildren().add(row(10, icon(icon), label(title, "section-title")));
        box.getChildren().addAll(content);

        return box;
    }

    static HBox option(final String title, final String explanation, final Control control) {
        final VBox description = new VBox(4, label(title, "field-label"), hint(explanation));
        description.setMinWidth(0);
        HBox.setHgrow(description, Priority.ALWAYS);
        control.setMinWidth(Region.USE_PREF_SIZE);

        return row(20, description, space(), control);
    }

    static Button button(final String text, final String icon) {
        final Button button = new Button(text);
        if (!icon.isEmpty()) button.setGraphic(icon(icon));

        return button;
    }

    static StackPane icon(final String name) {
        final SVGPath path = style(new SVGPath(), "glyph");
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        path.setContent(switch (name) {
            case "file" -> "M5 3H14L20 9V21H5Z M14 3V9H20 M9 13H16 M9 17H14";
            case "restore" -> "M4 4V10H10 M4 10A9 9 0 1 1 5 17 M13 8V13L16 15";
            case "trash" -> "M3 6H21 M9 6V3H15V6 M5 6L6 21H18L19 6 M10 10V17 M14 10V17";
            case "drive" -> "M2 14 L5 5 Q5 4 7 4 H17 Q19 4 19 5 L22 14 M4 13 H20 Q22 13 22 15 V18 Q22 20 20 20 H4 Q2 20 2 18 V15 Q2 13 4 13 M6 16.5 h1 M10 16.5 h1";
            case "transfer" -> "M7 20 V4 M2 9 L7 4 L12 9 M17 4 V20 M12 15 L17 20 L22 15";
            case "power" -> "M12 2 V11 M6 5 C-3 13 5 23 12 22 C21 22 26 11 18 5";
            case "activity" -> "M2 12 H6 L10 3 L14 21 L18 12 H22";
            case "shield" -> "M12 2 L21 6 V11 Q21 18 12 22 Q3 18 3 11 V6 Z M8 12 L11 15 L16 9";
            case "folder" -> "M2 7 Q2 4 4 4 H9 L12 7 H20 Q22 7 22 9 V18 Q22 20 20 20 H4 Q2 20 2 18 Z M2 10 H22";
            case "refresh" -> "M20 5 V11 H14 M20 11 A8 8 0 0 0 5 8 M4 19 V13 H10 M4 13 A8 8 0 0 0 19 16";
            case "bot" -> "M12 3 V7 M10 3 H14 M6 7 H18 Q21 7 21 10 V17 Q21 20 18 20 H6 Q3 20 3 17 V10 Q3 7 6 7 M8 12 V15 M16 12 V15 M1 12 V15 M23 12 V15";
            case "database" -> "M3 6 C3 1 21 1 21 6 C21 11 3 11 3 6 V18 C3 23 21 23 21 18 V6 M3 12 C3 17 21 17 21 12";
            case "check" -> "M3 12 L9 18 L21 6";
            case "arrow" -> "M3 12 H21 M14 5 L21 12 L14 19";
            case "pause" -> "M8 5 V19 M16 5 V19";
            case "exit" -> "M9 3 H4 Q3 3 3 5 V19 Q3 21 4 21 H9 M10 12 H22 M17 7 L22 12 L17 17";
            case "cloud" -> "M6 19 C0 19 -1 10 5 9 C6 0 18 0 19 10 C25 11 24 19 18 19 Z M9 14 H15";
            case "lock" -> "M4 10 H20 V21 H4 Z M7 10 V7 A5 5 0 0 1 17 7 V10 M12 14 V17";
            default -> throw new IllegalArgumentException(name);
        });
        path.setScaleX(0.82);
        path.setScaleY(0.82);

        final StackPane frame = new StackPane(path);
        frame.setMinSize(22, 22);
        frame.setPrefSize(22, 22);
        frame.setMaxSize(22, 22);
        frame.setMouseTransparent(true);

        return frame;
    }
}
