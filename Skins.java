package com.customizabletotems;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

/** Accepts a Java username, a direct https link to a skin PNG, or a PNG file path. */
final class Skins {
    record Result(NativeImage image, boolean slim) {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    static Result load(String input) throws Exception {
        String s = input.trim().replace("\"", "");
        if (s.startsWith("https://") || s.startsWith("http://")) return decode(get(s), false);
        if (s.toLowerCase().endsWith(".png")) return decode(Files.readAllBytes(Path.of(s)), false);
        if (!s.matches("[A-Za-z0-9_]{1,16}")) throw new IOException("Not a valid name");

        String uuid = json("https://api.mojang.com/users/profiles/minecraft/" + s).get("id").getAsString();
        JsonObject profile = json("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid);
        String encoded = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
        JsonObject textures = JsonParser.parseString(new String(Base64.getDecoder().decode(encoded),
                StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures");
        if (!textures.has("SKIN")) throw new IOException("Default skin only");
        JsonObject skin = textures.getAsJsonObject("SKIN");
        boolean slim = skin.has("metadata")
                && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
        return decode(get(skin.get("url").getAsString().replace("http://", "https://")), slim);
    }

    private static JsonObject json(String url) throws Exception {
        return JsonParser.parseString(new String(get(url), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).build();
        HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200) throw new IOException("Not found (" + res.statusCode() + ")");
            byte[] data = in.readNBytes(1_000_000);
            if (in.read() != -1) throw new IOException("File too big");
            return data;
        }
    }

    private static Result decode(byte[] data, boolean slim) throws IOException {
        NativeImage in = NativeImage.read(new ByteArrayInputStream(data));
        if (in.getWidth() != 64 || (in.getHeight() != 64 && in.getHeight() != 32)) {
            in.close();
            throw new IOException("Skin must be 64x64");
        }
        if (in.getHeight() == 64) return new Result(in, slim);
        NativeImage out = new NativeImage(64, 64, true);
        copy(in, out, 0, 0, 0, 0, 64, 32);
        copy(in, out, 0, 16, 16, 48, 16, 16); // old skins reuse the right leg
        copy(in, out, 40, 16, 32, 48, 16, 16); // and the right arm
        in.close();
        return new Result(out, false);
    }

    private static void copy(NativeImage from, NativeImage to, int sx, int sy, int dx, int dy, int w, int h) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) to.setPixel(dx + x, dy + y, from.getPixel(sx + x, sy + y));
    }

    /** Squash the front of the skin into a 16x16 flat totem. */
    static int[] flatten(Result r) {
        int[] px = new int[256];
        int a = r.slim ? 3 : 4;
        for (int layer = 0; layer < 2; layer++) {
            boolean o = layer == 1;
            part(r.image, px, o ? 40 : 8, 8, 8, 8, 4, 0, 8, 8);
            part(r.image, px, 20, o ? 36 : 20, 8, 12, 4, 8, 8, 5);
            part(r.image, px, 44, o ? 36 : 20, a, 12, 2, 8, 2, 5);
            part(r.image, px, o ? 52 : 36, 52, a, 12, 12, 8, 2, 5);
            part(r.image, px, 4, o ? 36 : 20, 4, 12, 4, 13, 4, 3);
            part(r.image, px, o ? 4 : 20, 52, 4, 12, 8, 13, 4, 3);
        }
        return px;
    }

    private static void part(NativeImage img, int[] px, int sx, int sy, int sw, int sh,
                             int dx, int dy, int dw, int dh) {
        for (int y = 0; y < dh; y++)
            for (int x = 0; x < dw; x++) {
                int c = img.getPixel(sx + x * sw / dw, sy + y * sh / dh);
                if ((c >>> 24) > 127) px[(dy + y) * 16 + dx + x] = c | 0xFF000000;
            }
    }
}
