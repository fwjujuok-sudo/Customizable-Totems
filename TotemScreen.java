package com.customizabletotems;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.awt.Color;
import java.util.concurrent.CompletableFuture;

public class TotemScreen extends Screen {
    private static final int W = 300, H = 220, CELL = 10, R = 40;

    private final int[] canvas = TotemPack.loadCanvas();
    private boolean skinTab, make3d = true;
    private float hue = 0, sat = 1, val = 1;
    private String query = "", status = "";
    private Skins.Result skin;
    private PlayerSkin preview;
    private EditBox nameBox;
    private int left, top;

    public TotemScreen() {
        super(Component.literal("Customizable Totems"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        button("Paint", 6, 6, 52, () -> tab(false));
        button("Skin", 60, 6, 52, () -> tab(true));
        button("Save", 170, 6, 52, this::save);
        button("Reset", 224, 6, 70, this::reset);
        if (!skinTab) return;

        nameBox = new EditBox(font, left + 8, top + 32, 200, 18, Component.literal("Skin"));
        nameBox.setMaxLength(512);
        nameBox.setHint(Component.literal("Name, skin URL or .png path"));
        nameBox.setValue(query);
        nameBox.setResponder(s -> query = s);
        addRenderableWidget(nameBox);
        button("Find", 214, 31, 80, this::find);
        button(make3d ? "Totem: 3D" : "Totem: 2D", 190, 80, 100, () -> {
            make3d = !make3d;
            rebuildWidgets();
        });
        if (skin != null) {
            button("Paint on 2D", 190, 104, 100, () -> {
                System.arraycopy(Skins.flatten(skin), 0, canvas, 0, 256);
                tab(false);
            });
            PlayerSkinWidget hologram = new PlayerSkinWidget(110, 140, minecraft.getEntityModels(), () -> preview);
            hologram.setPosition(left + 45, top + 58);
            addRenderableWidget(hologram);
        }
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, w, 20).build());
    }

    private void tab(boolean toSkin) {
        skinTab = toSkin;
        status = "";
        rebuildWidgets();
    }

    private void find() {
        if (query.isBlank()) return;
        status = "Searching...";
        String wanted = query;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Skins.load(wanted);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage());
            }
        }).whenComplete((result, error) -> minecraft.execute(() -> {
            if (minecraft.screen != this) {
                if (result != null) result.image().close();
                return;
            }
            if (error != null) {
                status = "Couldn't load that skin";
                return;
            }
            if (skin != null) skin.image().close();
            skin = result;
            // The texture manager owns (and closes) its own copy of the image.
            NativeImage copy = new NativeImage(64, 64, true);
            copy.copyFrom(skin.image());
            var id = CustomizableTotems.id("preview");
            minecraft.getTextureManager().register(id, new DynamicTexture(() -> "totem preview", copy));
            preview = PlayerSkin.insecure(new ClientAsset.DownloadedTexture(id, wanted), null, null,
                    skin.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE);
            status = "Drag the model to spin it";
            if (skinTab) rebuildWidgets();
        }));
    }

    private void save() {
        try {
            if (skinTab && skin == null) {
                status = "Find a skin first";
                return;
            }
            if (skinTab && make3d) {
                TotemPack.save3d(skin.image(), skin.slim());
            } else {
                if (skinTab) System.arraycopy(Skins.flatten(skin), 0, canvas, 0, 256);
                TotemPack.save2d(canvas);
            }
            status = "Saved!";
        } catch (Exception e) {
            status = "Save failed: " + e.getMessage();
        }
    }

    private void reset() {
        try {
            TotemPack.reset();
            System.arraycopy(TotemPack.vanillaCanvas(), 0, canvas, 0, 256);
            status = "Back to the normal totem";
        } catch (Exception e) {
            status = "Reset failed: " + e.getMessage();
        }
    }

    private int color() {
        return Color.HSBtoRGB(hue, sat, val) | 0xFF000000;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(left - 2, top - 2, left + W + 2, top + H + 2, 0xFF000000);
        g.fill(left, top, left + W, top + H, 0xFFC6C6C6);
        if (skinTab) {
            g.fill(left + 20, top + 56, left + 180, top + 200, 0xFF06141F);
            for (int y = 58; y < 200; y += 4) g.fill(left + 20, top + y, left + 180, top + y + 1, 0x3040D0FF);
            g.fill(left + 60, top + 192, left + 140, top + 196, 0x8040D0FF);
        } else {
            drawPainter(g);
        }
        g.drawString(font, status, left + 8, top + H - 14, 0xFF202020, false);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawPainter(GuiGraphics g) {
        for (int i = 0; i < 256; i++) {
            int x = left + 14 + i % 16 * CELL, y = top + 34 + i / 16 * CELL;
            g.fill(x, y, x + CELL, y + CELL, (i % 16 + i / 16) % 2 == 0 ? 0xFF8B8B8B : 0xFF777777);
            g.fill(x, y, x + CELL, y + CELL, canvas[i]);
        }
        int cx = left + 235, cy = top + 80;
        for (int y = -R; y < R; y += 2)
            for (int x = -R; x < R; x += 2) {
                double dist = Math.hypot(x + 1, y + 1);
                if (dist > R) continue;
                float h = (float) (Math.atan2(y + 1, x + 1) / (Math.PI * 2));
                g.fill(cx + x, cy + y, cx + x + 2, cy + y + 2,
                        Color.HSBtoRGB(h, (float) dist / R, val) | 0xFF000000);
            }
        int mx = cx + (int) (Math.cos(hue * Math.PI * 2) * sat * R);
        int my = cy + (int) (Math.sin(hue * Math.PI * 2) * sat * R);
        g.fill(mx - 2, my - 2, mx + 2, my + 2, 0xFF000000);
        g.fill(mx - 1, my - 1, mx + 1, my + 1, 0xFFFFFFFF);
        for (int x = 0; x < 80; x++)
            g.fill(left + 195 + x, top + 128, left + 196 + x, top + 140,
                    Color.HSBtoRGB(hue, sat, x / 79f) | 0xFF000000);
        int vx = left + 195 + (int) (val * 79);
        g.fill(vx - 1, top + 126, vx + 1, top + 142, 0xFFFFFFFF);
        g.fill(left + 215, top + 148, left + 255, top + 168, color());
        g.drawString(font, "L: paint  R: erase", left + 185, top + 176, 0xFF202020, false);
        g.drawString(font, "Middle: pick", left + 185, top + 188, 0xFF202020, false);
    }

    private boolean paint(MouseButtonEvent e) {
        if (skinTab) return false;
        double x = e.x() - left, y = e.y() - top;
        if (x >= 14 && x < 174 && y >= 34 && y < 194) {
            int i = (int) (y - 34) / CELL * 16 + (int) (x - 14) / CELL;
            if (e.button() == 0) canvas[i] = color();
            else if (e.button() == 1) canvas[i] = 0;
            else if (e.button() == 2 && canvas[i] != 0) {
                float[] hsb = Color.RGBtoHSB(canvas[i] >> 16 & 255, canvas[i] >> 8 & 255, canvas[i] & 255, null);
                hue = hsb[0];
                sat = hsb[1];
                val = hsb[2];
            }
            return true;
        }
        double dx = x - 235, dy = y - 80, dist = Math.hypot(dx, dy);
        if (dist <= R) {
            hue = (float) ((Math.atan2(dy, dx) / (Math.PI * 2) + 1) % 1);
            sat = (float) (dist / R);
            return true;
        }
        if (x >= 195 && x < 275 && y >= 126 && y < 142) {
            val = (float) ((x - 195) / 79);
            val = Math.min(1, val);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        return paint(e);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (paint(e)) return true;
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public void removed() {
        if (skin != null) skin.image().close();
        skin = null;
        preview = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
