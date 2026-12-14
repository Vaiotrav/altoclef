package altoclef.schemgen.render;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Average colours of the 26.4 client jar's block textures. */
public final class TextureBank {
    /** Average colour of the opaque pixels (alpha-weighted), plus how much of the area is covered and how see-through. */
    public record Avg(float r, float g, float b, float coverage, float meanAlpha) {
        public static final Avg MISSING = new Avg(1f, 0f, 1f, 1f, 1f);
    }

    private final ZipFile jar;
    private final Map<String, BufferedImage> images = new HashMap<>();
    private final Map<String, Avg> averages = new HashMap<>();

    public TextureBank(ZipFile jar) {
        this.jar = jar;
    }

    /** "minecraft:block/stone" -> assets/minecraft/textures/block/stone.png */
    public static String file(String ref) {
        String ns = "minecraft";
        String path = ref;
        int c = ref.indexOf(':');
        if (c >= 0) {
            ns = ref.substring(0, c);
            path = ref.substring(c + 1);
        }
        return "assets/" + ns + "/textures/" + path + ".png";
    }

    public BufferedImage image(String ref) {
        return images.computeIfAbsent(ref, r -> {
            ZipEntry e = jar.getEntry(file(r));
            if (e == null) return null;
            try (InputStream in = jar.getInputStream(e)) {
                BufferedImage img = ImageIO.read(in);
                // animated textures are vertical strips: keep the first square frame
                if (img != null && img.getHeight() > img.getWidth() && img.getHeight() % img.getWidth() == 0) {
                    img = img.getSubimage(0, 0, img.getWidth(), img.getWidth());
                }
                return img;
            } catch (IOException ex) {
                return null;
            }
        });
    }

    public boolean exists(String ref) {
        return jar.getEntry(file(ref)) != null;
    }

    /** Average over the uv rectangle (uv in 0..16 texture units). */
    public Avg average(String ref, float u1, float v1, float u2, float v2) {
        String key = ref + "|" + u1 + "," + v1 + "," + u2 + "," + v2;
        Avg cached = averages.get(key);
        if (cached != null) return cached;
        BufferedImage img = image(ref);
        Avg out;
        if (img == null) {
            out = Avg.MISSING;
        } else {
            int tw = img.getWidth(), th = img.getHeight();
            int x1 = (int) Math.floor(Math.min(u1, u2) / 16f * tw);
            int x2 = (int) Math.ceil(Math.max(u1, u2) / 16f * tw);
            int y1 = (int) Math.floor(Math.min(v1, v2) / 16f * th);
            int y2 = (int) Math.ceil(Math.max(v1, v2) / 16f * th);
            x1 = clamp(x1, 0, tw - 1);
            y1 = clamp(y1, 0, th - 1);
            x2 = clamp(Math.max(x2, x1 + 1), 1, tw);
            y2 = clamp(Math.max(y2, y1 + 1), 1, th);
            out = averageRect(img, x1, y1, x2, y2);
            if (out.coverage == 0f) out = averageRect(img, 0, 0, tw, th);
        }
        averages.put(key, out);
        return out;
    }

    private static Avg averageRect(BufferedImage img, int x1, int y1, int x2, int y2) {
        double r = 0, g = 0, b = 0, wsum = 0;
        int opaque = 0, total = 0;
        double alphaSum = 0;
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                int argb = img.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                total++;
                if (a == 0) continue;
                opaque++;
                alphaSum += a / 255.0;
                double w = a / 255.0;
                // average in linear light so dark/bright speckles mix like the eye sees them from afar
                r += w * srgbToLinear(((argb >> 16) & 0xFF) / 255.0);
                g += w * srgbToLinear(((argb >> 8) & 0xFF) / 255.0);
                b += w * srgbToLinear((argb & 0xFF) / 255.0);
                wsum += w;
            }
        }
        if (wsum == 0) return new Avg(0, 0, 0, 0, 0);
        return new Avg((float) linearToSrgb(r / wsum), (float) linearToSrgb(g / wsum), (float) linearToSrgb(b / wsum),
                (float) opaque / total, (float) (alphaSum / opaque));
    }

    static double srgbToLinear(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static double linearToSrgb(double c) {
        return c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
