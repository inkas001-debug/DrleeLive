package com.drlee.live;

enum LiveMode {
    CAMERA("카메라 Live"), INTERPRET("대화번역");

    final String label;
    LiveMode(String label) { this.label = label; }

    static LiveMode from(String name) {
        if ("TRANSLATE".equals(name)) return INTERPRET;
        for (LiveMode mode : values()) if (mode.name().equals(name)) return mode;
        return CAMERA;
    }

    @Override public String toString() { return label; }
}
