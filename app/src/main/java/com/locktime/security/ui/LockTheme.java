package com.locktime.security.ui;

import android.graphics.Color;

public final class LockTheme {
    public final String name;
    public final int bgTop;
    public final int bgMid;
    public final int bgBottom;
    public final int orb1;
    public final int orb2;
    public final int orb3;
    public final int accent;
    public final int keyBg;
    public final int keyBorder;

    private LockTheme(String name, int bgTop, int bgMid, int bgBottom,
                      int orb1, int orb2, int orb3, int accent,
                      int keyBg, int keyBorder) {
        this.name = name;
        this.bgTop = bgTop;
        this.bgMid = bgMid;
        this.bgBottom = bgBottom;
        this.orb1 = orb1;
        this.orb2 = orb2;
        this.orb3 = orb3;
        this.accent = accent;
        this.keyBg = keyBg;
        this.keyBorder = keyBorder;
    }

    public static final LockTheme[] THEMES = new LockTheme[]{
            new LockTheme(
                    "Aurora Midnight",
                    Color.parseColor("#060913"),
                    Color.parseColor("#0D152B"),
                    Color.parseColor("#081B26"),
                    Color.parseColor("#4438BDF8"),
                    Color.parseColor("#442DD4BF"),
                    Color.parseColor("#38818CF8"),
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#22FFFFFF"),
                    Color.parseColor("#44FFFFFF")
            ),
            new LockTheme(
                    "Cyber Emerald",
                    Color.parseColor("#040D0C"),
                    Color.parseColor("#09211D"),
                    Color.parseColor("#051412"),
                    Color.parseColor("#4410B981"),
                    Color.parseColor("#4434D399"),
                    Color.parseColor("#3506B6D4"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#2010B981"),
                    Color.parseColor("#4434D399")
            ),
            new LockTheme(
                    "Sunset Glass",
                    Color.parseColor("#130714"),
                    Color.parseColor("#240E29"),
                    Color.parseColor("#180A14"),
                    Color.parseColor("#44F43F5E"),
                    Color.parseColor("#40FB923C"),
                    Color.parseColor("#38A855F7"),
                    Color.parseColor("#FB7185"),
                    Color.parseColor("#22FFFFFF"),
                    Color.parseColor("#44FB7185")
            ),
            new LockTheme(
                    "Royal Sapphire",
                    Color.parseColor("#050A18"),
                    Color.parseColor("#0E1D42"),
                    Color.parseColor("#091128"),
                    Color.parseColor("#443B82F6"),
                    Color.parseColor("#446366F1"),
                    Color.parseColor("#3838BDF8"),
                    Color.parseColor("#60A5FA"),
                    Color.parseColor("#22FFFFFF"),
                    Color.parseColor("#4460A5FA")
            ),
            new LockTheme(
                    "AMOLED Obsidian",
                    Color.parseColor("#000000"),
                    Color.parseColor("#050608"),
                    Color.parseColor("#000000"),
                    Color.parseColor("#1F94A3B8"),
                    Color.parseColor("#1C38BDF8"),
                    Color.parseColor("#1864748B"),
                    Color.parseColor("#E2E8F0"),
                    Color.parseColor("#18FFFFFF"),
                    Color.parseColor("#33FFFFFF")
            )
    };

    public static LockTheme get(int index) {
        if (index < 0 || index >= THEMES.length) return THEMES[0];
        return THEMES[index];
    }
}
