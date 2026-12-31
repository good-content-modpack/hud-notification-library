package com.goodcontent.hudnotifications;

import com.goodcontent.hudnotifications.diagnostics.PlaytestLog;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BetterGameplayNotices.MOD_ID, value = Dist.CLIENT)
public final class NoticeClient {
    static final float TITLE_SCALE = 0.72f;
    static final float HINT_SCALE = 0.58f;
    private static final NoticeQueue QUEUE = new NoticeQueue();
    private static long lastLiveFrame;

    private NoticeClient() {}

    /**
     * Client-thread-only, local ephemeral presentation; never serialized. Replaces the one transient slot,
     * including a matching key, with a fresh presentation. Pending work expires after five monotonic seconds.
     * The validity predicate is polled while pending/visible (including hidden HUD); onShown runs once on
     * first presentation, not admission. Discovery notices have priority and discard transients without replay.
     * Callers should submit on state changes, not every tick. Neither callback should block or throw.
     */
    public static void submitTransient(String key, GameplayNotice notice, BooleanSupplier valid, Runnable onShown) {
        QUEUE.submitTransient(key, notice, valid, onShown);
    }

    /** Client-thread-only cancellation. A different key cannot cancel the current transient. */
    public static void cancelTransient(String key) {
        QUEUE.cancelTransient(key);
    }

    static void receive(GameplayNotice notice) {
        if (BetterGameplayNotices.PLAYTEST.enabled("delivery")) {
            BetterGameplayNotices.PLAYTEST.event("delivery", "notice.received", "client", "received", "main_thread_dispatch",
                    () -> PlaytestLog.fields("theme", notice.theme()));
        }
        QUEUE.add(notice);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            QUEUE.maintainTransient();
            if (BetterGameplayNotices.PLAYTEST.enabled("summary")) BetterGameplayNotices.PLAYTEST.summary("client");
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        QUEUE.clear();
        BetterGameplayNotices.PLAYTEST.reset("client");
        lastLiveFrame = 0;
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null || minecraft.options.hideGui) {
            lastLiveFrame = 0;
            return;
        }
        long now = System.currentTimeMillis();
        long delta = lastLiveFrame == 0 ? 0 : Math.min(100, Math.max(0, now - lastLiveFrame));
        lastLiveFrame = now;
        var frame = QUEUE.advance(delta);
        PersistentHud.render(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(),
                event.getWindow().getGuiScaledHeight(), frame == null ? null : frame.notice());
        if (frame == null) return;
        if (frame.started()) {
            var treatment = NoticeStyle.forTheme(frame.notice().theme());
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN,
                    treatment.pitch(), treatment.volume()));
            if (BetterGameplayNotices.PLAYTEST.enabled("presentation")) {
                BetterGameplayNotices.PLAYTEST.event("presentation", "notice.started", "client", "submitted", "first_frame_sound_submitted",
                        () -> PlaytestLog.fields("theme", frame.notice().theme(), "queued", QUEUE.size()));
            }
        }
        renderNotice(event.getGuiGraphics(), frame.notice(), frame.elapsedMs(),
                event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    private static void renderNotice(GuiGraphics graphics, GameplayNotice notice, long elapsed,
            int screenWidth, int screenHeight) {
        float alpha = alpha(elapsed, NoticeQueue.duration(notice));
        int centerX = screenWidth / 2;
        int centerY = screenHeight / 3;
        var treatment = NoticeStyle.forTheme(notice.theme());
        particles(graphics, notice.identity().hashCode(), elapsed, NoticeQueue.duration(notice), alpha,
                centerX, centerY - 5, notice.accentRgb(),
                treatment.secondary());
        if (usesPillagerIcon(notice)) {
            graphics.setColor(1f, 1f, 1f, alpha);
            try {
                graphics.blit(PILLAGER, centerX - 4, centerY - 9, 8, 10, 8f, 8f, 8, 10, 64, 64);
            } finally {
                graphics.setColor(1f, 1f, 1f, 1f);
            }
        } else glyph(graphics, centerX - 4, centerY - 8, treatment, alpha);
        int available = screenWidth - 24;
        drawText(graphics, notice.titleForRender(), centerX, centerY + 2, available,
                TITLE_SCALE, alpha, treatment.title(), treatment.outline());
        drawText(graphics, notice.hintForRender(), centerX, centerY + 10, available,
                HINT_SCALE, alpha * 0.82f, treatment.hint(), treatment.outline());
    }

    // Local evidence prompt only. Preserve the combat theme's queue timing and wire ID.
    private static final net.minecraft.resources.ResourceLocation PILLAGER =
            new net.minecraft.resources.ResourceLocation("minecraft", "textures/entity/illager/pillager.png");

    static boolean usesPillagerIcon(GameplayNotice notice) {
        return notice.theme() == NoticeTheme.COMBAT && "traces:pillagers_nearby".equals(notice.identity());
    }

    static float alpha(long elapsed, long duration) {
        if (elapsed < 400) return elapsed / 400.0f;
        if (elapsed < duration - 600) return 1.0f;
        return Math.max(0, (duration - elapsed) / 600.0f);
    }

    private static void glyph(GuiGraphics graphics, int x, int y, NoticeStyle.Definition style, float alpha) {
        int[][] rows = style.glyph();
        int rgb = style.accent();
        int color = (Math.round(alpha * 255) << 24) | rgb;
        for (int py = 0; py < rows.length; py++) {
            for (int px : rows[py]) graphics.fill(x + px, y + py, x + px + 1, y + py + 1, color);
        }
    }

    static float fittingTextScale(int available, int measured, float preferred) {
        return available <= 0 ? 0 : Math.min(preferred, (float)(available / (Math.max(0, measured) + 2.0)));
    }

    static int textAlphaByte(float alpha) { return Math.round(Math.max(0, Math.min(1, alpha)) * 255); }
    static boolean drawsText(int alphaByte) { return alphaByte >= 4; } // Font.adjustColor otherwise treats 0–3 as opaque.

    private static void drawText(GuiGraphics graphics, Component text, int x, int y, int available,
            float preferred, float alpha, int foreground, int outline) {
        int opacity = textAlphaByte(alpha);
        if (available <= 0 || !drawsText(opacity)) return;
        var font = Minecraft.getInstance().font;
        var visual = text.getVisualOrderText();
        int width = font.width(visual);
        if (width == 0) return;
        float scale = fittingTextScale(available, width, preferred);
        int a = opacity << 24;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        for (int ox = -1; ox <= 1; ox++) for (int oy = -1; oy <= 1; oy++) {
            if (ox != 0 || oy != 0) graphics.drawString(font, visual, -width / 2 + ox, oy, a | outline, false);
        }
        graphics.drawString(font, visual, -width / 2, 0,
                a | foreground, false);
        pose.popPose();
    }

    private static void particles(GuiGraphics graphics, int seed, long elapsed, long duration, float alpha,
            int centerX, int centerY, int primary, int secondary) {
        double progress = elapsed / (double) duration;
        for (int i = 0; i < 20; i++) {
            int mixed = mix(seed + i * 0x9E3779B9);
            double angle = ((mixed & 0xFFFF) / 65535.0) * Math.PI * 2;
            double radius = 6.0 + ((mixed >>> 16) & 3) + progress * (4.0 + ((mixed >>> 20) & 3));
            int x = centerX + (int) Math.round(Math.cos(angle) * radius);
            int y = centerY + (int) Math.round(Math.sin(angle) * (6.0 + ((mixed >>> 16) & 3))
                    - progress * (6.0 + ((mixed >>> 24) & 3)));
            float pulse = (float) (0.58 + 0.42 * Math.sin(Math.PI * Math.min(1.0,
                    progress * 1.25 + (i % 4) * 0.06)));
            int particleAlpha = (int) (alpha * pulse * (i < 12 ? 150 : 190));
            graphics.fill(x, y, x + 1, y + 1,
                    (particleAlpha << 24) | (i < 12 ? primary : secondary));
        }
    }

    private static int mix(int value) {
        value ^= value >>> 16;
        value *= 0x7FEB352D;
        value ^= value >>> 15;
        value *= 0x846CA68B;
        return value ^ (value >>> 16);
    }
}
