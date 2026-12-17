package com.customizabletotems;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The custom totem is a small generated resource pack, so no rendering mixins are needed. */
final class TotemPack {
    private static final String PACK_ID = "file/CustomizableTotems";

    private static Path root() {
        return Minecraft.getInstance().getResourcePackDirectory().resolve("CustomizableTotems");
    }

    private static Path assets() {
        return root().resolve("assets/minecraft");
    }

    /** Last saved 16x16 painting, or the vanilla totem. */
    static int[] loadCanvas() {
        Path saved = assets().resolve("textures/item/totem_of_undying.png");
        if (Files.exists(saved)) {
            try (InputStream in = Files.newInputStream(saved)) {
                return read(in);
            } catch (IOException ignored) {
            }
        }
        return vanillaCanvas();
    }

    static int[] vanillaCanvas() {
        int[] px = new int[256];
        var res = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES,
                Identifier.withDefaultNamespace("textures/item/totem_of_undying.png"));
        if (res != null) {
            try (InputStream in = res.get()) {
                return read(in);
            } catch (IOException ignored) {
            }
        }
        return px;
    }

    private static int[] read(InputStream in) throws IOException {
        int[] px = new int[256];
        try (NativeImage img = NativeImage.read(in)) {
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    px[y * 16 + x] = img.getPixel(x * img.getWidth() / 16, y * img.getHeight() / 16);
        }
        return px;
    }

    static void save2d(int[] px) throws IOException {
        prepare();
        try (NativeImage img = new NativeImage(16, 16, true)) {
            for (int i = 0; i < 256; i++) img.setPixel(i % 16, i / 16, px[i]);
            img.writeToFile(assets().resolve("textures/item/totem_of_undying.png"));
        }
        Files.writeString(assets().resolve("models/item/totem_of_undying.json"),
                "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/totem_of_undying\"}}");
        apply(true);
    }

    static void save3d(NativeImage skin, boolean slim) throws IOException {
        prepare();
        skin.writeToFile(assets().resolve("textures/item/customizabletotems_skin.png"));
        Files.writeString(assets().resolve("models/item/totem_of_undying.json"), model(slim));
        apply(true);
    }

    static void reset() throws IOException {
        // Deselect first, then delete so the next open starts from vanilla.
        apply(false);
        Files.deleteIfExists(assets().resolve("textures/item/totem_of_undying.png"));
    }

    private static void prepare() throws IOException {
        Files.createDirectories(assets().resolve("textures/item"));
        Files.createDirectories(assets().resolve("models/item"));
        Files.writeString(root().resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Customizable Totems\",\"min_format\":75,\"max_format\":75}}");
    }

    private static void apply(boolean enable) {
        Minecraft mc = Minecraft.getInstance();
        var repo = mc.getResourcePackRepository();
        repo.reload();
        boolean was = repo.getSelectedIds().contains(PACK_ID);
        if (enable) repo.addPack(PACK_ID);
        else repo.removePack(PACK_ID);
        mc.options.updateResourcePacks(repo); // reloads by itself only if the pack list changed
        if (enable && was) mc.reloadResourcePacks();
    }

    private static String model(boolean slim) {
        double arm = slim ? 1.5 : 2;
        int armPx = slim ? 3 : 4;
        List<String> parts = new ArrayList<>();
        // box: x, y, z, width, height, depth | skin u, v, w, h, d | inflate
        parts.add(box(6, 12, 6, 4, 4, 4, 0, 0, 8, 8, 8, 0));
        parts.add(box(6, 12, 6, 4, 4, 4, 32, 0, 8, 8, 8, 0.25));
        parts.add(box(6, 6, 7, 4, 6, 2, 16, 16, 8, 12, 4, 0));
        parts.add(box(6, 6, 7, 4, 6, 2, 16, 32, 8, 12, 4, 0.13));
        parts.add(box(6 - arm, 6, 7, arm, 6, 2, 40, 16, armPx, 12, 4, 0));
        parts.add(box(6 - arm, 6, 7, arm, 6, 2, 40, 32, armPx, 12, 4, 0.13));
        parts.add(box(10, 6, 7, arm, 6, 2, 32, 48, armPx, 12, 4, 0));
        parts.add(box(10, 6, 7, arm, 6, 2, 48, 48, armPx, 12, 4, 0.13));
        parts.add(box(6, 0, 7, 2, 6, 2, 0, 16, 4, 12, 4, 0));
        parts.add(box(6, 0, 7, 2, 6, 2, 0, 32, 4, 12, 4, 0.12));
        parts.add(box(8, 0, 7, 2, 6, 2, 16, 48, 4, 12, 4, 0));
        parts.add(box(8, 0, 7, 2, 6, 2, 0, 48, 4, 12, 4, 0.12));
        return "{\"textures\":{\"s\":\"minecraft:item/customizabletotems_skin\",\"particle\":\"minecraft:item/customizabletotems_skin\"},"
                + "\"gui_light\":\"front\",\"display\":{"
                + "\"gui\":{\"rotation\":[10,-25,0]},"
                + "\"ground\":{\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                + "\"fixed\":{\"rotation\":[0,180,0]},"
                + "\"thirdperson_righthand\":{\"translation\":[0,3,1],\"scale\":[0.55,0.55,0.55]},"
                + "\"firstperson_righthand\":{\"rotation\":[0,-20,0],\"translation\":[1,3,0],\"scale\":[0.6,0.6,0.6]}},"
                + "\"elements\":[" + String.join(",", parts) + "]}";
    }

    private static String box(double x, double y, double z, double sx, double sy, double sz,
                              int u, int v, int w, int h, int d, double g) {
        return "{\"from\":[" + (x - g) + "," + (y - g) + "," + (z - g) + "],\"to\":["
                + (x + sx + g) + "," + (y + sy + g) + "," + (z + sz + g) + "],\"faces\":{"
                + face("up", u + d, v, w, d) + "," + face("down", u + d + w, v, w, d) + ","
                + face("west", u, v + d, d, h) + "," + face("south", u + d, v + d, w, h) + ","
                + face("east", u + d + w, v + d, d, h) + "," + face("north", u + 2 * d + w, v + d, w, h) + "}}";
    }

    private static String face(String name, int u, int v, int w, int h) {
        return "\"" + name + "\":{\"uv\":[" + u / 4.0 + "," + v / 4.0 + "," + (u + w) / 4.0 + ","
                + (v + h) / 4.0 + "],\"texture\":\"#s\"}";
    }
}
