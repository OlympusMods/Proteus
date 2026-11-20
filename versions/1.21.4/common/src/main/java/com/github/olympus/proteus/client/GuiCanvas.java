package com.github.olympus.proteus.client;

import com.github.olympus.proteus.client.ui.Canvas;
import com.github.olympus.proteus.client.ui.Draw;
import com.github.olympus.proteus.client.ui.Glass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GuiCanvas implements Canvas {
    private static final Map<String, ItemStack> STACKS = new HashMap<>();
    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    private static final Map<String, ResourceLocation> EFFECT_ICONS = new HashMap<>();
    private static boolean flatGlass;

    private GuiGraphics graphics;
    private Font font;
    private int width;
    private int height;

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
                stack = new ItemStack(BuiltInRegistries.ITEM
                        .getOptional(name.indexOf(':') < 0 ? ResourceLocation.withDefaultNamespace(name) : ResourceLocation.parse(name))
                        .orElse(Items.MUSIC_DISC_CAT));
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
        int colon = path.indexOf(':');
        ResourceLocation location = colon < 0
                ? ResourceLocation.fromNamespaceAndPath("proteus", path)
                : ResourceLocation.fromNamespaceAndPath(path.substring(0, colon), path.substring(colon + 1));
        graphics.blitSprite(RenderType::guiTextured, location, x, y, w, h);
    }

    @Override
    public void head(UUID player, int x, int y, int size) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(player);
        PlayerSkin skin = info == null ? DefaultPlayerSkin.get(player) : info.getSkin();
        PlayerFaceRenderer.draw(graphics, skin, x, y, size);
    }

    @Override
    public void effectIcon(String effect, int x, int y, int size, float alpha) {
        ResourceLocation texture = EFFECT_ICONS.computeIfAbsent(effect, key -> {
            ResourceLocation id = ResourceLocation.parse(key);
            return ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                    "textures/mob_effect/" + id.getPath() + ".png");
        });
        graphics.blit(RenderType::guiTextured, texture, x, y, 0f, 0f, size, size, 18, 18, ARGB.white(alpha));
    }

    @Override
    public boolean exists(String namespace, String path) {
        return Minecraft.getInstance().getResourceManager()
                .getResource(ResourceLocation.fromNamespaceAndPath(namespace, path)).isPresent();
    }

    @Override
    public void tiled(String namespace, String path, int x, int y, int w, int h) {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(namespace, path);
        graphics.blit(RenderType::guiTextured, location, x, y, 0f, 0f, w, h, 32, 32);
    }

    @Override
    public void vignette(float strength) {
        float level = Math.max(0f, Math.min(1f, strength));
        if (level <= 0f) {
            return;
        }
        graphics.blit(RenderType::vignette, VIGNETTE, 0, 0, 0f, 0f, width, height, width, height, ARGB.colorFromFloat(1f, level, level, level));
    }

    @Override
    public void glass(int x, int y, int w, int h, Glass glass) {
        if (w <= 0 || h <= 0 || glass.opacity() <= 0f) {
            return;
        }
        if (!glassRenderer(x, y, w, h, glass)) {
            Draw.round(this, x, y, w, h, glass.radius(), glass.fallbackColor());
        }
    }

    private boolean glassRenderer(int x, int y, int w, int h, Glass glass) {
        if (flatGlass) {
            return false;
        }
        try {
            return GlassRenderer.draw(graphics, x, y, w, h, glass);
        } catch (LinkageError error) {
            flatGlass = true;
            ProteusClient.LOGGER.warn("Proteus: glass needs Minecraft 1.21.4 rendering, drawing it flat", error);
            return false;
        }
    }
}
