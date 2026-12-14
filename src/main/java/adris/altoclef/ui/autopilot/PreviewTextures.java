package adris.altoclef.ui.autopilot;

import adris.altoclef.Debug;
import adris.altoclef.catalog.Catalog;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;

/**
 * Catalog preview pictures as textures: downloaded (or read from the jar) through the catalog's cache, checked to be a
 * PNG of sane size, and handed to Minecraft's texture manager. At most {@link #MAX} are kept; older ones are released.
 * Game thread only.
 */
final class PreviewTextures {
   enum State {
      LOADING,
      READY,
      FAILED
   }

   static final class Picture {
      State state = State.LOADING;
      Identifier id;
      int width;
      int height;
      String error = "";
   }

   private static final PreviewTextures INSTANCE = new PreviewTextures();
   private static final int MAX = 24;
   private static final int MAX_SIDE = 4096;
   private final Map<String, Picture> byLocation = new LinkedHashMap<>(16, 0.75F, true);

   private PreviewTextures() {
   }

   static PreviewTextures get() {
      return INSTANCE;
   }

   Picture picture(String location) {
      Picture p = this.byLocation.get(location);
      if (p == null) {
         p = new Picture();
         this.byLocation.put(location, p);
         this.load(location, p);
         this.trim();
      }

      return p;
   }

   private void load(String location, Picture p) {
      try {
         Catalog.get().bytes(location).whenComplete((bytes, err) -> Minecraft.getInstance().execute(() -> this.loaded(location, p, bytes, err)));
      } catch (RuntimeException e) {
         p.state = State.FAILED;
         p.error = "Picture could not be loaded.";
      }
   }

   private void loaded(String location, Picture p, byte[] bytes, Throwable err) {
      if (this.byLocation.get(location) != p) {
         return;
      }

      if (err != null || bytes == null) {
         p.state = State.FAILED;
         p.error = err == null ? "Picture could not be loaded." : Catalog.reason(err);
         return;
      }

      int[] size = pngSize(bytes);
      if (size == null) {
         p.state = State.FAILED;
         p.error = "The picture is not a PNG file.";
         return;
      }

      if (size[0] <= 0 || size[1] <= 0 || size[0] > MAX_SIDE || size[1] > MAX_SIDE) {
         p.state = State.FAILED;
         p.error = "The picture is too big.";
         return;
      }

      try {
         Identifier id = Identifier.fromNamespaceAndPath("altoclef", "autopilot/preview/" + hash(location));
         Minecraft.getInstance().getTextureManager().registerProvider(id, new Base64TextureProvider2d(Base64.getEncoder().encodeToString(bytes)));
         p.id = id;
         p.width = size[0];
         p.height = size[1];
         p.state = State.READY;
      } catch (RuntimeException e) {
         Debug.logInternal("Autopilot: preview texture failed: " + e);
         p.state = State.FAILED;
         p.error = "Picture could not be shown.";
      }
   }

   private void trim() {
      Iterator<Map.Entry<String, Picture>> it = this.byLocation.entrySet().iterator();
      while (this.byLocation.size() > MAX && it.hasNext()) {
         Picture old = it.next().getValue();
         it.remove();
         release(old);
      }
   }

   /** Release every texture (when the game leaves the world, for example). */
   void clear() {
      for (Picture p : this.byLocation.values()) {
         release(p);
      }

      this.byLocation.clear();
   }

   private static void release(Picture p) {
      if (p.id != null) {
         try {
            Minecraft.getInstance().getTextureManager().release(p.id);
         } catch (RuntimeException ignored) {
         }

         p.id = null;
      }
   }

   /** Width and height from a PNG header, or null when it is no PNG. */
   static int[] pngSize(byte[] b) {
      byte[] sig = {(byte)0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
      if (b == null || b.length < 24) {
         return null;
      }

      for (int i = 0; i < sig.length; i++) {
         if (b[i] != sig[i]) {
            return null;
         }
      }

      if (b[12] != 'I' || b[13] != 'H' || b[14] != 'D' || b[15] != 'R') {
         return null;
      }

      int w = (b[16] & 0xFF) << 24 | (b[17] & 0xFF) << 16 | (b[18] & 0xFF) << 8 | b[19] & 0xFF;
      int h = (b[20] & 0xFF) << 24 | (b[21] & 0xFF) << 16 | (b[22] & 0xFF) << 8 | b[23] & 0xFF;
      return new int[]{w, h};
   }

   private static String hash(String s) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8))).substring(0, 20);
      } catch (NoSuchAlgorithmException e) {
         return Integer.toHexString(s.hashCode());
      }
   }
}
