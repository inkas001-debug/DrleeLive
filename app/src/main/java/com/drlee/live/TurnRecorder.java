package com.drlee.live;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class TurnRecorder {
    static final long MAX_MILLIS = 120_000;
    private static final int SAMPLE_RATE = 16_000;
    private static final int BYTE_RATE = SAMPLE_RATE * 2;
    private final AudioRecord microphone;
    private volatile boolean stopped;

    TurnRecorder() throws IOException {
        int channel = AudioFormat.CHANNEL_IN_MONO;
        int format = AudioFormat.ENCODING_PCM_16BIT;
        int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, channel, format);
        if (minBuffer <= 0) throw new IOException("마이크 형식 미지원");
        microphone = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, channel,
            format, Math.max(minBuffer, BYTE_RATE / 5));
        try {
            if (microphone.getState() != AudioRecord.STATE_INITIALIZED) throw new IOException("마이크 초기화 실패");
            microphone.startRecording();
            if (microphone.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("마이크 시작 실패");
            }
        } catch (IOException | RuntimeException error) {
            microphone.release();
            throw error;
        }
    }

    synchronized void stop() {
        if (stopped) return;
        stopped = true;
        try {
            microphone.stop();
        } catch (IllegalStateException ignored) {
            // The reader still exits and releases the microphone.
        }
    }

    byte[] readWav() throws IOException {
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        short[] samples = new short[SAMPLE_RATE / 50];
        ByteBuffer chunk = ByteBuffer.allocate(samples.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        try {
            while (!stopped) {
                int count = microphone.read(samples, 0, samples.length, AudioRecord.READ_BLOCKING);
                if (count < 0 && !stopped) throw new IOException("마이크 읽기 실패 (" + count + ")");
                if (count <= 0) continue;
                chunk.clear();
                for (int i = 0; i < count; i++) chunk.putShort(samples[i]);
                audio.write(chunk.array(), 0, chunk.position());
            }
        } finally {
            synchronized (this) {
                stopped = true;
                microphone.release();
            }
        }
        byte[] pcm = audio.toByteArray();
        if (pcm.length < BYTE_RATE / 5) return null;
        ByteBuffer wav = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        wav.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + pcm.length)
            .put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '}).putInt(16)
            .putShort((short) 1).putShort((short) 1).putInt(SAMPLE_RATE).putInt(BYTE_RATE)
            .putShort((short) 2).putShort((short) 16)
            .put(new byte[]{'d', 'a', 't', 'a'}).putInt(pcm.length).put(pcm);
        return wav.array();
    }
}
