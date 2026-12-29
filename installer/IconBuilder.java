import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.scene.transform.Scale;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class IconBuilder {

    private static final Path ICONS = Path.of("src/main/resources/assets/icons");
    private static final int[] SIZES = {16, 20, 24, 32, 40, 48, 64, 96, 128, 256, 512, 1024};
    private static final Map<String, String> BADGES = Map.of(
        "synced", "#079963 M75 96L89 110L114 81",
        "upload", "#0764E8 M94 114V76M77 93L94 76L111 93",
        "download", "#0764E8 M94 76V114M77 97L94 114L111 97",
        "sync", "#1662DE M113 88A20 20 0 0 0 77 84M113 76V89H100M75 101A20 20 0 0 0 111 105M75 113V100H88",
        "delete", "#4A339D M76 82H112M88 74H100M81 86L84 112H104L107 86M94 93V103",
        "paused", "#FFCA27 M85 78V111M103 78V111",
        "limited", "#F17A0B M94 74A20 20 0 1 1 93.9 74M94 82V95L104 100",
        "error", "#D72442 M94 74V98M94 111V112",
        "offline", "#64748B M78 87L84 81Q94 72 102 81M110 101L104 107Q94 116 86 107M75 75L113 113"
    );

    private final Map<String, Paint> colors = new HashMap<>();
    private final Group logo = new Group();
    private final Group small = new Group();

    private IconBuilder() throws Exception {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        final Element svg = factory.newDocumentBuilder().parse(ICONS.resolve("icon.svg").toFile()).getDocumentElement();
        final NodeList gradients = svg.getElementsByTagName("linearGradient");
        for (int index = 0; index < gradients.getLength(); index++) {
            final Element gradient = (Element) gradients.item(index);
            final NodeList stops = gradient.getElementsByTagName("stop");
            final List<Stop> ramp = new ArrayList<>();
            for (int position = 0; position < stops.getLength(); position++) {
                final Element stop = (Element) stops.item(position);
                ramp.add(new Stop(number(stop, "offset"), Color.web(stop.getAttribute("stop-color"))));
            }

            this.colors.put("url(#" + gradient.getAttribute("id") + ")", new LinearGradient(number(gradient, "x1"),
                number(gradient, "y1"), number(gradient, "x2"), number(gradient, "y2"), true, CycleMethod.NO_CYCLE, ramp));
        }

        final NodeList shapes = svg.getElementsByTagName("path");
        for (int index = 0; index < shapes.getLength(); index++) {
            final Element shape = (Element) shapes.item(index);
            final String fill = shape.getAttribute("fill");
            final Paint paint = fill.startsWith("#") ? Color.web(fill) : this.colors.get(fill);
            final SVGPath path = path(shape.getAttribute("d"), paint);
            if (shape.hasAttribute("opacity")) path.setOpacity(number(shape, "opacity"));
            this.logo.getChildren().add(path);
            if (index == 0 || index == 2) this.small.getChildren().add(path(shape.getAttribute("d"), paint));
        }
        this.small.getChildren().addAll(
            path("M16 87L25 69Q28 64 36 64H92Q100 64 103 69L112 87V104Q112 116 100 116H28Q16 116 16 104Z", Color.WHITE),
            path("M24 92Q24 84 32 84H96Q104 84 104 92V100Q104 108 96 108H32Q24 108 24 100Z", Color.web("#30257D")),
            new Circle(39, 96, 7, Color.web("#22D3EE")));
    }

    private static double number(final Element element, final String name) {
        return Double.parseDouble(element.getAttribute(name));
    }

    private static SVGPath path(final String data, final Paint paint) {
        final SVGPath shape = new SVGPath();
        shape.setContent(data);
        shape.setFill(paint);

        return shape;
    }

    private BufferedImage render(final int size, final String badge) {
        final Group group = size <= 32 ? this.small : this.logo;
        final int original = group.getChildren().size();
        if (badge != null) {
            final SVGPath mark = path(badge.substring(8), null);
            mark.setStroke(badge.startsWith("#FFCA27") ? Color.web("#413216") : Color.WHITE);
            mark.setStrokeLineCap(StrokeLineCap.ROUND);
            mark.setStrokeLineJoin(StrokeLineJoin.ROUND);
            mark.setStrokeWidth(size < 32 ? 10 : 8);
            group.getChildren().addAll(new Circle(94, 94, 34, Color.WHITE), new Circle(94, 94, 30, Color.web(badge.substring(0, 7))), mark);
        }

        final int pixels = size <= 256 ? size * 4 : size * 2;
        final SnapshotParameters parameters = new SnapshotParameters();
        parameters.setViewport(new Rectangle2D(0, 0, pixels, pixels));
        parameters.setTransform(new Scale(pixels / 128.0, pixels / 128.0));
        parameters.setFill(Color.TRANSPARENT);
        final WritableImage snapshot = group.snapshot(parameters, null);
        group.getChildren().remove(original, group.getChildren().size());
        final BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
        final int[] data = new int[pixels * pixels];
        snapshot.getPixelReader().getPixels(0, 0, pixels, pixels, PixelFormat.getIntArgbInstance(), data, 0, pixels);
        image.setRGB(0, 0, pixels, pixels, data, 0, pixels);
        final BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = result.createGraphics();
        graphics.drawImage(image.getScaledInstance(size, size, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null);
        graphics.dispose();

        return result;
    }

    private static void writeIcon(final Map<Integer, byte[]> frames) throws IOException {
        final int header = 6 + frames.size() * 16;
        final ByteBuffer buffer = ByteBuffer.allocate(header + frames.values().stream().mapToInt(frame -> frame.length).sum())
            .order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0).putShort((short) 1).putShort((short) frames.size());
        int offset = header;
        for (final Map.Entry<Integer, byte[]> frame : frames.entrySet()) {
            final byte size = frame.getKey().byteValue();
            final int length = frame.getValue().length;
            buffer.put(size).put(size).putShort((short) 0).putShort((short) 1).putShort((short) 32).putInt(length).putInt(offset);
            offset += length;
        }
        frames.values().forEach(buffer::put);
        Files.write(ICONS.resolve("icon.ico"), buffer.array());
    }

    private void build() throws IOException {
        final Map<Integer, byte[]> frames = new LinkedHashMap<>();
        final BufferedImage preview = new BufferedImage(2240, 2320, BufferedImage.TYPE_INT_RGB);
        final Graphics2D graphics = preview.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (int side = 0; side <= 1; side++) {
            final int left = side * 1120;
            graphics.setColor(new java.awt.Color(side == 0 ? 0xF5F7FF : 0x10142B));
            graphics.fillRect(left, 0, 1120, 2320);
            graphics.setColor(new java.awt.Color(side == 0 ? 0x242759 : 0xF3F4FF));
            graphics.setFont(new Font("Segoe UI", Font.BOLD, 44));
            graphics.drawString("DiscordCloudDrive", left + 48, 76);
            graphics.setFont(new Font("Segoe UI", Font.PLAIN, 22));
            for (int index = 0; index < SIZES.length; index++) {
                final int size = SIZES[index];
                final BufferedImage image = this.render(size, null);
                final Path file = ICONS.resolve("icon-" + size + ".png");
                if (side == 0) {
                    ImageIO.write(image, "png", file.toFile());
                    if (size <= 256) frames.put(size, Files.readAllBytes(file));
                }
                final int center = left + (index < 8 ? 110 + index * 128 : index == 8 ? 122 : index == 9 ? 358 : index == 10 ? 810 : 560);
                final int top = index < 8 ? 200 : index == 11 ? 1550 : 606;
                graphics.drawImage(image, center - size / 2, top - size / 2, null);
                graphics.drawString(size + " px", center - 30, index < 8 ? 300 : index == 11 ? 2110 : 905);
            }

            int column = 0;
            for (final String name : new TreeSet<>(BADGES.keySet())) {
                for (final int size : new int[]{16, 20, 24, 32, 40, 48, 64}) {
                    final BufferedImage image = this.render(size, BADGES.get(name));
                    if (side == 0) ImageIO.write(image, "png", ICONS.resolve(name + "-" + size + ".png").toFile());
                    if (size == 64) graphics.drawImage(image, left + 68 + 115 * column, 2180, null);
                }
                column++;
            }
        }
        graphics.dispose();
        ImageIO.write(preview, "png", Path.of("installer/icon-preview.png").toFile());
        writeIcon(frames);
    }

    public static void main(final String[] arguments) {
        Platform.startup(() -> Platform.runLater(() -> {
            try {
                new IconBuilder().build();
            } catch (final Exception failure) {
                failure.printStackTrace();
                System.exit(1);
            } finally {
                Platform.exit();
            }
        }));
    }
}
