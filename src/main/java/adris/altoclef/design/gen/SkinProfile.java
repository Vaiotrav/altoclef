package adris.altoclef.design.gen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Reading Mojang's profile answers: a player's id from their name, and the skin address from the profile. */
public final class SkinProfile {
   public record Found(String url, boolean slim) {
   }

   private SkinProfile() {
   }

   /** Player names are 1 to 16 letters, digits and underscores. */
   public static boolean validName(String name) {
      return name != null && name.matches("[A-Za-z0-9_]{1,16}");
   }

   /** The id from {@code api.mojang.com/users/profiles/minecraft/<name>}; null if the answer has none. */
   public static String idFromLookup(String json) {
      try {
         JsonElement root = JsonParser.parseString(json);
         if (root.isJsonObject() && root.getAsJsonObject().has("id")) {
            String id = root.getAsJsonObject().get("id").getAsString();
            return id.matches("[0-9a-fA-F-]{32,36}") ? id.replace("-", "") : null;
         }
      } catch (RuntimeException e) {
         // Not JSON.
      }

      return null;
   }

   /** The skin from {@code sessionserver.mojang.com/session/minecraft/profile/<id>}; null if the player has none. */
   public static Found skinFromProfile(String json) {
      try {
         JsonObject root = JsonParser.parseString(json).getAsJsonObject();
         JsonArray props = root.getAsJsonArray("properties");
         if (props == null) {
            return null;
         }

         for (JsonElement p : props) {
            JsonObject prop = p.getAsJsonObject();
            if (!"textures".equals(prop.get("name").getAsString())) {
               continue;
            }

            String decoded = new String(Base64.getDecoder().decode(prop.get("value").getAsString()), StandardCharsets.UTF_8);
            JsonObject textures = JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures");
            if (textures == null || !textures.has("SKIN")) {
               return null;
            }

            JsonObject skin = textures.getAsJsonObject("SKIN");
            String url = skin.get("url").getAsString();
            boolean slim = skin.has("metadata") && skin.getAsJsonObject("metadata").has("model")
               && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
            return new Found(secure(url), slim);
         }
      } catch (RuntimeException e) {
         // Not the expected shape.
      }

      return null;
   }

   /** Skin addresses come as http://textures.minecraft.net/...; the same file is served over https. */
   public static String secure(String url) {
      return url.startsWith("http://textures.minecraft.net/") ? "https://" + url.substring("http://".length()) : url;
   }
}
