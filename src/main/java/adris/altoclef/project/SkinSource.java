package adris.altoclef.project;

import adris.altoclef.design.gen.Skin;
import adris.altoclef.design.gen.SkinProfile;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Where statue skins come from, in this order: a picture in {@code .minecraft/altoclef/statues/<name>.png}; the skin
 * of a player in the game right now (you, with "me"); Mojang's skin service for any player name. Downloaded skins
 * are saved in the statues folder, so they work offline next time and can be edited.
 */
public final class SkinSource {
   private static final int MAX_BYTES = 1 << 20;

   /** What the game knows about a skin, collected on the game thread before loading. */
   public record Hint(String name, String label, String url, Identifier resource, Boolean slim) {
   }

   public record Loaded(Skin skin, String name, String from) {
   }

   private SkinSource() {
   }

   public static File dir() {
      return Paths.get("altoclef", "statues").toFile();
   }

   /** Names of the skin pictures in the statues folder. */
   public static List<String> files() {
      List<String> out = new ArrayList<>();
      File[] files = dir().listFiles();
      if (files != null) {
         for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.toLowerCase(Locale.ROOT).endsWith(".png")) {
               out.add(n.substring(0, n.length() - 4));
            }
         }
      }

      out.sort(String::compareToIgnoreCase);
      return out;
   }

   public static boolean isMe(String word) {
      return switch (word.toLowerCase(Locale.ROOT)) {
         case "me", "myself", "self", "mine", "i" -> true;
         default -> false;
      };
   }

   /** Run on the game thread: the player's name and what the game shows as their skin, if they are online. */
   public static Hint hint(String word) {
      Minecraft mc = Minecraft.getInstance();
      boolean me = isMe(word);
      String name = me ? mc.getUser().getName() : word;
      String url = null;
      Identifier resource = null;
      Boolean slim = null;
      ClientPacketListener conn = mc.getConnection();
      if (conn != null && findFile(name) == null) {
         PlayerInfo info = me && mc.player != null ? conn.getPlayerInfo(mc.player.getUUID()) : conn.getPlayerInfoIgnoreCase(name);
         if (info != null) {
            name = info.getProfile().name();
            PlayerSkin skin = info.getSkin();
            slim = skin.model() == PlayerModelType.SLIM;
            ClientAsset.Texture body = skin.body();
            if (body instanceof ClientAsset.DownloadedTexture downloaded) {
               url = SkinProfile.secure(downloaded.url());
            } else if (body instanceof ClientAsset.ResourceTexture builtIn) {
               resource = builtIn.texturePath();
            }
         }
      }

      return new Hint(name, me ? "you (" + name + ")" : name, url, resource, slim);
   }

   private static File findFile(String name) {
      File[] files = dir().listFiles();
      if (files == null) {
         return null;
      }

      for (File f : files) {
         if (f.isFile() && f.getName().equalsIgnoreCase(name + ".png")) {
            return f;
         }
      }

      return null;
   }

   /**
    * Load a skin (on a background thread: it may download). {@code slim}: force the arm width, or null for the skin's
    * own.
    *
    * @throws IOException with a message that says what to do
    */
   public static Loaded load(Hint hint, Boolean slim) throws IOException {
      File f = findFile(hint.name());
      if (f != null) {
         return new Loaded(decode(Files.readAllBytes(f.toPath()), slim, f.getName()), hint.name(), "the file " + f.getName());
      }

      if (hint.url() != null) {
         byte[] png = get(hint.url());
         if (png != null) {
            save(hint.name(), png);
            return new Loaded(decode(png, slim != null ? slim : hint.slim(), hint.name()), hint.name(), "the game (saved as statues/" + hint.name() + ".png)");
         }
      }

      if (hint.resource() != null) {
         return new Loaded(decode(resource(hint.resource()), slim != null ? slim : hint.slim(), hint.name()), hint.name(), "the default skin " + hint.name()
            + " is wearing");
      }

      if (!SkinProfile.validName(hint.name())) {
         throw new IOException("there's no " + hint.name() + ".png in " + dir().getPath() + ", and \"" + hint.name()
            + "\" can't be a player name (letters, digits and _, up to 16)");
      }

      byte[] lookup = get("https://api.mojang.com/users/profiles/minecraft/" + hint.name());
      String id = lookup == null ? null : SkinProfile.idFromLookup(new String(lookup, StandardCharsets.UTF_8));
      if (id == null) {
         throw new IOException("no Minecraft player is called " + hint.name() + " (and there's no " + hint.name() + ".png in " + dir().getPath() + ")");
      }

      byte[] profile = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
      SkinProfile.Found found = profile == null ? null : SkinProfile.skinFromProfile(new String(profile, StandardCharsets.UTF_8));
      if (found == null) {
         // No skin set: the player wears one of the default skins, picked from their id.
         UUID uuid = UUID.fromString(id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
         PlayerSkin def = DefaultPlayerSkin.get(uuid);
         Identifier path = def.body() instanceof ClientAsset.ResourceTexture rt ? rt.texturePath() : null;
         if (path == null) {
            throw new IOException(hint.name() + " has no skin of their own");
         }

         return new Loaded(decode(resource(path), slim != null ? slim : def.model() == PlayerModelType.SLIM, hint.name()), hint.name(), "the default skin "
            + hint.name() + " wears");
      }

      byte[] png = get(found.url());
      if (png == null) {
         throw new IOException("Mojang's skin server didn't send " + hint.name() + "'s skin; try again later");
      }

      save(hint.name(), png);
      return new Loaded(decode(png, slim != null ? slim : found.slim(), hint.name()), hint.name(), "Mojang (saved as statues/" + hint.name() + ".png)");
   }

   private static Skin decode(byte[] png, Boolean slim, String what) throws IOException {
      try (NativeImage image = NativeImage.read(png)) {
         int w = image.getWidth();
         int h = image.getHeight();
         int[] px = new int[w * h];
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               px[y * w + x] = image.getPixel(x, y);
            }
         }

         return Skin.of(px, w, h, slim);
      } catch (IllegalArgumentException e) {
         throw new IOException(what + " isn't a skin: " + e.getMessage());
      } catch (IOException e) {
         throw new IOException(what + " isn't a PNG picture");
      }
   }

   private static byte[] resource(Identifier path) throws IOException {
      Optional<Resource> r = Minecraft.getInstance().getResourceManager().getResource(path);
      if (r.isEmpty()) {
         throw new IOException("the game has no picture " + path);
      }

      try (InputStream in = r.get().open()) {
         return in.readAllBytes();
      }
   }

   private static void save(String name, byte[] png) {
      try {
         File dir = dir();
         if (!dir.isDirectory() && !dir.mkdirs()) {
            return;
         }

         Files.write(new File(dir, name + ".png").toPath(), png);
      } catch (IOException e) {
         // Only a cache.
      }
   }

   /** GET a small file; null for "not found". */
   private static byte[] get(String url) throws IOException {
      URI uri = URI.create(url);
      String host = uri.getHost();
      try {
         HttpURLConnection c = (HttpURLConnection)uri.toURL().openConnection(Minecraft.getInstance().getProxy());
         c.setConnectTimeout(8000);
         c.setReadTimeout(12000);
         c.setRequestProperty("User-Agent", "AltoClef statues");
         int code = c.getResponseCode();
         if (code == 204 || code == 404) {
            return null;
         }

         if (code != 200) {
            throw new IOException(host + " answered " + code + "; try again in a minute");
         }

         try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
               out.write(buf, 0, n);
               if (out.size() > MAX_BYTES) {
                  throw new IOException(host + " sent too much");
               }
            }

            return out.toByteArray();
         }
      } catch (UnknownHostException | ConnectException | SocketTimeoutException e) {
         throw new IOException("couldn't reach " + host + " (no internet?)");
      }
   }
}
