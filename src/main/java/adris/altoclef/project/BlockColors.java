package adris.altoclef.project;

import adris.altoclef.design.gen.ColorSource;
import adris.altoclef.design.gen.Textures;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Average colours of block textures as the game has them loaded (so a resource pack changes them too), for statue
 * colour matching and the H screen's pictures. Read on the loader thread and remembered.
 */
public final class BlockColors implements ColorSource {
   public static final BlockColors INSTANCE = new BlockColors();
   private static final int UNKNOWN = -1;
   private final Map<String, Integer> cache = new ConcurrentHashMap<>();
   private volatile ResourceManager seenManager;

   private BlockColors() {
   }

   @Override
   public int rgb(String blockId) {
      ResourceManager rm = Minecraft.getInstance().getResourceManager();
      if (rm != this.seenManager) {
         // Resource packs were reloaded: colours may have changed.
         this.cache.clear();
         this.seenManager = rm;
      }

      String id = blockId.contains(":") ? blockId.substring(blockId.indexOf(':') + 1) : blockId;
      return this.cache.computeIfAbsent(id, k -> compute(rm, k));
   }

   private static int compute(ResourceManager rm, String id) {
      for (String texture : Textures.candidates(id)) {
         Optional<Resource> resource = rm.getResource(Identifier.withDefaultNamespace("textures/block/" + texture + ".png"));
         if (resource.isEmpty()) {
            continue;
         }

         try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth();
            int h = image.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  px[y * w + x] = image.getPixel(x, y);
               }
            }

            int avg = Textures.average(px);
            if (avg >= 0) {
               return Textures.tinted(id) ? Textures.tint(avg, Textures.FOLIAGE) : avg;
            }
         } catch (Exception e) {
            // Try the next texture name.
         }
      }

      return UNKNOWN;
   }
}
