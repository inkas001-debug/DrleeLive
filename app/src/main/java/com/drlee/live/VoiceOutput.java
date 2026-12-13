package com.drlee.live;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Handler;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class VoiceOutput {
    private static final String GOOGLE_ENGINE = "com.google.android.tts";
    private static final String KOD_LOCAL = "ko-kr-x-kod-local";
    interface Completion {
        void finished(boolean played);
    }

    private final Context context;
    private final Handler main;
    private final Runnable voicesChanged;
    private List<String> koreanVoices = Collections.emptyList();
    private final Set<String> engines = new LinkedHashSet<>();
    private final Set<String> tried = new LinkedHashSet<>();
    private TextToSpeech tts;
    private boolean initializing;
    private boolean ready;
    private boolean closed;
    private int engineGeneration;
    private int utteranceNumber;
    private String engine;
    private String utteranceId;
    private String text;
    private Locale language;
    private String preferredVoice;
    private boolean communicationAudio;
    private Completion completion;

    VoiceOutput(Context context, Handler main, Runnable voicesChanged) {
        this.context = context;
        this.main = main;
        this.voicesChanged = voicesChanged;
        initialize(null);
    }

    private void initialize(String packageName) {
        initializing = true;
        ready = false;
        engine = packageName;
        int generation = ++engineGeneration;
        if (tts != null) tts.shutdown();
        TextToSpeech.OnInitListener init = result -> main.post(() -> onInitialized(generation, result));
        tts = packageName == null ? new TextToSpeech(context, init)
            : new TextToSpeech(context, init, packageName);
        main.postDelayed(() -> {
            if (initializing && generation == engineGeneration) {
                onInitialized(generation, TextToSpeech.ERROR);
            }
        }, 4500);
    }

    private void onInitialized(int generation, int result) {
        if (closed || generation != engineGeneration || !initializing) return;
        initializing = false;
        ready = result == TextToSpeech.SUCCESS;
        if (engine == null) engine = tts.getDefaultEngine();
        for (TextToSpeech.EngineInfo info : tts.getEngines()) engines.add(info.name);
        if (ready) {
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { main.post(() -> playbackEnded(id, true)); }
                @Override public void onError(String id) { main.post(() -> playbackEnded(id, false)); }
                @Override public void onStop(String id, boolean interrupted) {
                    main.post(() -> playbackEnded(id, false));
                }
            });
        }
        if (ready) {
            List<String> names = new ArrayList<>();
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice voice : voices) {
                    if (isInstalledVoice(voice, Locale.KOREAN)
                        || (KOD_LOCAL.equals(voice.getName()) && !voice.isNetworkConnectionRequired())) {
                        names.add(voice.getName());
                    }
                }
            }
            if (engines.contains(GOOGLE_ENGINE) && !names.contains(KOD_LOCAL)) names.add(KOD_LOCAL);
            Collections.sort(names);
            koreanVoices = names;
            voicesChanged.run();
        }
        playPending();
    }

    List<String> koreanVoices() { return koreanVoices; }

    void speak(String value, Locale locale, boolean communicationAudio, String preferredVoice, Completion callback) {
        cancel();
        text = value;
        language = locale;
        this.preferredVoice = preferredVoice;
        this.communicationAudio = communicationAudio;
        completion = callback;
        tried.clear();
        playPending();
    }

    static final String PREFS = "speech_output";
    static final String RATE = "rate";
    static final float[] RATES = {0.65f, 0.8f, 1.0f, 1.15f};

    private void playPending() {
        if (completion == null || initializing || closed) return;
        if (KOD_LOCAL.equals(preferredVoice) && engines.contains(GOOGLE_ENGINE)
            && !GOOGLE_ENGINE.equals(engine) && tried.add(GOOGLE_ENGINE)) {
            initialize(GOOGLE_ENGINE);
            return;
        }
        if (engine != null) tried.add(engine);
        if (ready && selectVoice()) {
            tts.setSpeechRate(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(RATE, 1.0f));
            tts.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(communicationAudio ? AudioAttributes.USAGE_VOICE_COMMUNICATION : AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build());
            String id = "drlee-live-" + (++utteranceNumber);
            utteranceId = id;
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS) {
                main.postDelayed(() -> playbackEnded(id, false), 30000);
                return;
            }
        }
        tryAnotherEngine();
    }

    private boolean selectVoice() {
        Voice selected = null;
        Set<Voice> voices = tts.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                if (KOD_LOCAL.equals(preferredVoice) && KOD_LOCAL.equals(voice.getName())
                    && !voice.isNetworkConnectionRequired()) {
                    return tts.setVoice(voice) == TextToSpeech.SUCCESS;
                }
                if (!isInstalledVoice(voice, language)) continue;
                if (voice.getName().equals(preferredVoice) && tts.setVoice(voice) == TextToSpeech.SUCCESS) {
                    return true;
                }
                if (selected == null || voice.getLocale().equals(language) && !selected.getLocale().equals(language)) {
                    selected = voice;
                }
            }
        }
        if (KOD_LOCAL.equals(preferredVoice)) return false;
        return selected != null && tts.setVoice(selected) == TextToSpeech.SUCCESS
            || tts.setLanguage(language) >= 0;
    }

    private static boolean isInstalledVoice(Voice voice, Locale locale) {
        return voice.getLocale().getLanguage().equals(locale.getLanguage())
            && !voice.isNetworkConnectionRequired()
            && (voice.getFeatures() == null
                || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
    }

    private void playbackEnded(String id, boolean played) {
        if (!id.equals(utteranceId)) return;
        if (played) finish(true);
        else tryAnotherEngine();
    }

    private void tryAnotherEngine() {
        utteranceId = null;
        for (String candidate : engines) {
            if (tried.add(candidate)) {
                initialize(candidate);
                return;
            }
        }
        finish(false);
    }

    private void finish(boolean played) {
        Completion callback = completion;
        completion = null;
        utteranceId = null;
        if (tts != null && !played) tts.stop();
        if (callback != null) callback.finished(played);
    }

    void cancel() {
        completion = null;
        utteranceId = null;
        if (tts != null && ready) tts.stop();
    }

    void close() {
        closed = true;
        cancel();
        if (tts != null) tts.shutdown();
    }
}
