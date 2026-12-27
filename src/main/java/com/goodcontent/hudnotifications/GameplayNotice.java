package com.goodcontent.hudnotifications;

import java.util.Objects;
import net.minecraft.network.chat.Component;

public record GameplayNotice(String identity, NoticeTheme theme, Component title, Component hint, int accentRgb) {
    static final int MAX_WIRE_TEXT = 4096;
    private static final int MAX_JSON_DEPTH = 32;

    public GameplayNotice(String identity, NoticeTheme theme, Component title, Component hint) {
        this(identity, theme, title, hint, NoticeStyle.forTheme(theme).accent());
    }

    public GameplayNotice {
        Objects.requireNonNull(identity);
        Objects.requireNonNull(theme);
        Objects.requireNonNull(title);
        Objects.requireNonNull(hint);
        if (identity.isBlank() || identity.length() > 160) {
            throw new IllegalArgumentException("Invalid notice identity");
        }
        title = snapshot(title);
        hint = snapshot(hint);
        accentRgb &= 0xFFFFFF;
    }

    private static Component snapshot(Component text) {
        // MutableComponent.copy() shares its nested siblings and translatable arguments.
        // A bounded JSON snapshot also owns style/hover components and depends on no Language.
        return decodeText(Component.Serializer.toJson(text));
    }

    static Component decodeText(String json) {
        if (json.length() > MAX_WIRE_TEXT) throw new IllegalArgumentException("Notice component exceeds wire limit");
        int depth = 0;
        boolean quoted = false, escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == '[' || c == '{') {
                if (++depth > MAX_JSON_DEPTH) throw new IllegalArgumentException("Notice component is nested too deeply");
            } else if (c == ']' || c == '}') depth--;
        }
        return Objects.requireNonNull(Component.Serializer.fromJson(json), "Missing notice component");
    }

    @Override public Component title() { return snapshot(title); }
    @Override public Component hint() { return snapshot(hint); }

    // Internal render-only views avoid rebuilding component trees on every frame. No caller receives these.
    Component titleForRender() { return title; }
    Component hintForRender() { return hint; }
    String wireTitle() { return Component.Serializer.toJson(title); }
    String wireHint() { return Component.Serializer.toJson(hint); }
}
