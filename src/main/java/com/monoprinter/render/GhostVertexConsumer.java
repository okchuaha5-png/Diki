package com.monoprinter.render;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Delegating {@link VertexConsumer} that applies translucent alpha scaling for hologram ghost blocks.
 */
public final class GhostVertexConsumer implements VertexConsumer {
    private final VertexConsumer delegate;
    private final float alphaScale;

    public GhostVertexConsumer(VertexConsumer delegate, float alphaScale) {
        this.delegate = delegate;
        this.alphaScale = Math.max(0.05f, Math.min(1.0f, alphaScale));
    }

    @Override
    public VertexConsumer vertex(float x, float y, float z) {
        delegate.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        int scaledAlpha = Math.max(10, Math.min(255, Math.round(alpha * alphaScale)));
        delegate.color(red, green, blue, scaledAlpha);
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        delegate.texture(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        delegate.overlay(u, v);
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        delegate.light(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        delegate.normal(x, y, z);
        return this;
    }

    @Override
    public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ) {
        int a = (color >>> 24) & 0xFF;
        int scaledA = Math.max(10, Math.min(255, Math.round(a * alphaScale)));
        int newColor = (scaledA << 24) | (color & 0x00FFFFFF);
        delegate.vertex(x, y, z, newColor, u, v, overlay, light, normalX, normalY, normalZ);
    }

    @Override
    public void quad(MatrixStack.Entry matrixEntry, BakedQuad quad, float red, float green, float blue, float alpha, int light, int overlay) {
        delegate.quad(matrixEntry, quad, red, green, blue, alpha * alphaScale, light, overlay);
    }

    @Override
    public void quad(MatrixStack.Entry matrixEntry, BakedQuad quad, float[] brightnesses, float red, float green, float blue, float alpha, int[] lights, int overlay, boolean useQuadColorData) {
        delegate.quad(matrixEntry, quad, brightnesses, red, green, blue, alpha * alphaScale, lights, overlay, useQuadColorData);
    }
}
