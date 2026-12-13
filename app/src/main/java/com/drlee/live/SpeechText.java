package com.drlee.live;

/** Speech-only formatting. Original response remains available in the conversation. */
final class SpeechText {
    static String instructions(int length) {
        String limit = length == 0 ? "핵심을 한두 문장으로 답하세요." : length == 2 ? "필요한 내용을 충분히 설명하세요." : "보통 세다섯 문장 이내로 답하세요.";
        return "답변은 음성으로 전달됩니다. 답변 본문은 자연스러운 구어체로 작성하고 마크다운, 이모지, URL, 코드 블록, 표를 사용하지 마세요. 목록과 수식은 듣기 좋은 문장으로 풀어 설명하세요. 요청된 JSON 형식과 필드 이름, 자료형은 반드시 유지하고 이 지침은 answer 값에 적용하세요. " + limit;
    }
    static String clean(String value) {
        if (value == null) return "";
        String s = value.replace("\r\n", "\n").replace('\r', '\n');
        s = s.replaceAll("(?s)```[^\\n]*\\n.*?```", " 코드 예시는 화면에서 확인하세요. ");
        s = s.replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        s = s.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1");
        s = s.replaceAll("(?i)https?://[^\\s<>]+|www\\.[^\\s<>]+", "");
        s = s.replaceAll("(?m)^\\s*\\|?[ :|-]*-{3,}[ :|-]*\\|?\\s*$", "");
        s = s.replaceAll("(?m)^\\s*#{1,6}\\s*", "");
        s = s.replaceAll("(?m)^\\s*(?:[-+*•]|>)\\s+", "");
        s = s.replaceAll("(?m)^\\s*\\d+[.)]\\s+", "");
        s = s.replaceAll("(?m)^\\s*[-*_]{3,}\\s*$", "");
        // Preserve mathematical multiplication instead of speaking asterisks.
        s = s.replaceAll("(?<=\\d)\\s*\\*\\s*(?=\\d)", " 곱하기 ");
        s = s.replaceAll("[*_`~]", "").replace('|', ',');
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(cp -> {
            if ((cp >= 0x1F000 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF) || (cp >= 0xFE00 && cp <= 0xFE0F) || cp == 0x200D || cp == 0x20E3) return;
            b.appendCodePoint(cp);
        });
        return b.toString().replaceAll("(?m)^\\s*,|,\\s*$", "").replaceAll("\\n+", ". ").replaceAll("([.!?。])\\. ", "$1 ").replaceAll("\\s+", " ").trim();
    }
}
