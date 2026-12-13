package com.drlee.live;

enum SpokenLanguage {
    KOREAN("한국어", "ko-KR"),
    ENGLISH("영어", "en-US"),
    JAPANESE("일본어", "ja-JP"),
    CHINESE("중국어(표준어)", "zh-CN"),
    SPANISH("스페인어", "es-ES"),
    FRENCH("프랑스어", "fr-FR"),
    VIETNAMESE("베트남어", "vi-VN");

    final String label;
    final String tag;

    SpokenLanguage(String label, String tag) {
        this.label = label;
        this.tag = tag;
    }

    static SpokenLanguage from(String tag, SpokenLanguage fallback) {
        for (SpokenLanguage language : values()) if (language.tag.equals(tag)) return language;
        return fallback;
    }

    @Override public String toString() { return label; }
}
