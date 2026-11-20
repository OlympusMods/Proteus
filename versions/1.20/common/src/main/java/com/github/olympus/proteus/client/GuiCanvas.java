package com.github.olympus.proteus.client;

import com.github.olympus.proteus.client.ui.Canvas;
import com.github.olympus.proteus.client.ui.Draw;
import com.github.olympus.proteus.client.ui.Glass;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GuiCanvas implements Canvas {
    private static final String SPRITES = "textures/gui/sprites/";
    private static final Map<String, Sprite> SPRITE_CACHE = new HashMap<>();
    private static final Map<String, ItemStack> STACKS = new HashMap<>();
    private static final ResourceLocation VIGNETTE = new ResourceLocation("minecraft", "textures/misc/vignette.png");
    private static final Map<String, ResourceLocation> EFFECT_ICONS = new HashMap<>();

    private GuiGraphics graphics;
    private Font font;
    private int width;
    private int height;

    private record Sprite(ResourceLocation texture, int width, int height, int left, int top, int right, int bottom) {
    }

    public void bind(GuiGraphics graphics, Font font, int width, int height) {
        this.graphics = graphics;
        this.font = font;
        this.width = width;
        this.height = height;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public void fill(int x, int y, int w, int h, int argb) {
        graphics.fill(x, y, x + w, y + h, argb);
    }

    @Override
    public void gradient(int x, int y, int w, int h, int topArgb, int bottomArgb) {
        graphics.fillGradient(x, y, x + w, y + h, topArgb, bottomArgb);
    }

    @Override
    public void text(String text, int x, int y, int argb, boolean shadow) {
        graphics.drawString(font, text, x, y, argb, shadow);
    }

    @Override
    public int textWidth(String text) {
        return font.width(text);
    }

    @Override
    public int lineHeight() {
        return font.lineHeight;
    }

    @Override
    public void push() {
        graphics.pose().pushPose();
    }

    @Override
    public void pop() {
        graphics.pose().popPose();
    }

    @Override
    public void translate(float x, float y) {
        graphics.pose().translate(x, y, 0f);
    }

    @Override
    public void scale(float x, float y) {
        graphics.pose().scale(x, y, 1f);
    }

    @Override
    public void rotate(float degrees) {
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
    }

    @Override
    public void clip(int x, int y, int w, int h) {
        graphics.enableScissor(x, y, x + w, y + h);
    }

    @Override
    public void unclip() {
        graphics.disableScissor();
    }

    private static ItemStack stack(String name) {
        ItemStack stack = STACKS.get(name);
        if (stack == null) {
            try {
                Item item = BuiltInRegistries.ITEM.get(name.indexOf(':') < 0
                        ? new ResourceLocation("minecraft", name)
                        : new ResourceLocation(name));
                stack = new ItemStack(item == Items.AIR ? Items.MUSIC_DISC_CAT : item);
            } catch (RuntimeException exception) {
                return null;
            }
            STACKS.put(name, stack);
        }
        return stack;
    }

    @Override
    public boolean hasItem(String name) {
        return stack(name) != null;
    }

    @Override
    public void item(String name, int x, int y) {
        ItemStack stack = stack(name);
        if (stack != null) {
            graphics.renderFakeItem(stack, x, y);
        }
    }

    @Override
    public void sprite(String path, int x, int y, int w, int h) {
        Sprite sprite = SPRITE_CACHE.computeIfAbsent(path, GuiCanvas::load);
        if (sprite == null) {
            return;
        }
        RenderSystem.enableBlend();
        ResourceLocation texture = sprite.texture();
        int tw = sprite.width();
        int th = sprite.height();
        int l = Math.min(sprite.left(), w / 2);
        int t = Math.min(sprite.top(), h / 2);
        int r = Math.min(sprite.right(), w / 2);
        int b = Math.min(sprite.bottom(), h / 2);
        if (l + t + r + b == 0) {
            graphics.blit(texture, x, y, w, h, 0f, 0f, tw, th, tw, th);
        } else {
            int mw = w - l - r;
            int mh = h - t - b;
            int sw = tw - sprite.left() - sprite.right();
            int sh = th - sprite.top() - sprite.bottom();
            graphics.blit(texture, x, y, l, t, 0f, 0f, l, t, tw, th);
            graphics.blit(texture, x + w - r, y, r, t, tw - r, 0f, r, t, tw, th);
            graphics.blit(texture, x, y + h - b, l, b, 0f, th - b, l, b, tw, th);
            graphics.blit(texture, x + w - r, y + h - b, r, b, tw - r, th - b, r, b, tw, th);
            graphics.blit(texture, x + l, y, mw, t, sprite.left(), 0f, sw, t, tw, th);
            graphics.blit(texture, x + l, y + h - b, mw, b, sprite.left(), th - b, sw, b, tw, th);
            graphics.blit(texture, x, y + t, l, mh, 0f, sprite.top(), l, sh, tw, th);
            graphics.blit(texture, x + w - r, y + t, r, mh, tw - r, sprite.top(), r, sh, tw, th);
            graphics.blit(texture, x + l, y + t, mw, mh, sprite.left(), sprite.top(), sw, sh, tw, th);
        }
        RenderSystem.disableBlend();
    }

    private static Sprite load(String key) {
        int colon = key.indexOf(':');
        String namespace = colon < 0 ? "proteus" : key.substring(0, colon);
        String path = colon < 0 ? key : key.substring(colon + 1);
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        ResourceLocation texture = new ResourceLocation(namespace, SPRITES + path + ".png");
        try {
            Resource image = resources.getResource(texture).orElse(null);
            if (image == null) {
                return null;
            }
            int w;
            int h;
            try (InputStream stream = image.open(); NativeImage decoded = NativeImage.read(stream)) {
                w = decoded.getWidth();
                h = decoded.getHeight();
            }
            int[] border = new int[4];
            Resource meta = resources.getResource(new ResourceLocation(namespace, SPRITES + path + ".png.mcmeta"))
                    .orElse(null);
            if (meta != null) {
                try (Reader reader = meta.openAsReader()) {
                    JsonObject scaling = JsonParser.parseReader(reader).getAsJsonObject()
                            .getAsJsonObject("gui").getAsJsonObject("scaling");
                    if ("nine_slice".equals(scaling.get("type").getAsString())) {
                        JsonElement value = scaling.get("border");
                        if (value.isJsonObject()) {
                            JsonObject sides = value.getAsJsonObject();
                            border = new int[] {sides.get("left").getAsInt(), sides.get("top").getAsInt(),
                                sides.get("right").getAsInt(), sides.get("bottom").getAsInt()};
                        } else {
                            int all = value.getAsInt();
                            border = new int[] {all, all, all, all};
                        }
                    }
                } catch (RuntimeException exception) {
                    border = new int[4];
                }
            }
            return new Sprite(texture, w, h, border[0], border[1], border[2], border[3]);
        } catch (IOException exception) {
            return null;
        }
    }

    @Override
    public void effectIcon(String effect, int x, int y, int size, float alpha) {
        ResourceLocation texture = EFFECT_ICONS.computeIfAbsent(effect, key -> {
            ResourceLocation id = new ResourceLocation(key);
            return new ResourceLocation(id.getNamespace(), "textures/mob_effect/" + id.getPath() + ".png");
        });
        RenderSystem.enableBlend();
        graphics.setColor(1f, 1f, 1f, alpha);
        graphics.blit(texture, x, y, size, size, 0f, 0f, 18, 18, 18, 18);
        graphics.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }

    @Override
    public void head(UUID player, int x, int y, int size) {
        PlayerHeads.draw(graphics, player, x, y, size);
    }

    @Override
    public boolean exists(String namespace, String path) {
        return Minecraft.getInstance().getResourceManager()
                .getResource(new ResourceLocation(namespace, path)).isPresent();
    }

    @Override
    public void tiled(String namespace, String path, int x, int y, int w, int h) {
        graphics.blit(new ResourceLocation(namespace, path), x, y, 0f, 0f, w, h, 32, 32);
    }

    @Override
    public void vignette(float strength) {
        float level = Math.max(0f, Math.min(1f, strength));
        if (level <= 0f) {
            return;
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        graphics.setColor(level, level, level, 1f);
        graphics.blit(VIGNETTE, 0, 0, -90, 0f, 0f, width, height, width, height);
        graphics.setColor(1f, 1f, 1f, 1f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    @Override
    public void glass(int x, int y, int w, int h, Glass glass) {
        if (w <= 0 || h <= 0 || glass.opacity() <= 0f) {
            return;
        }
        if (!GlassRenderer.draw(graphics, x, y, w, h, glass)) {
            Draw.round(this, x, y, w, h, glass.radius(), glass.fallbackColor());
        }
    }
}
