package com.drlee.live;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.view.Surface;
import android.view.MotionEvent;
import android.view.TextureView;
import android.widget.*;
import java.io.IOException;

public final class MainActivity extends Activity {
    private static final int CAMERA_PERMISSION = 1;
    private static final int MIC_PERMISSION = 2;
    private static final int NOTIFICATION_PERMISSION = 3;
    private TextureView preview;
    private FrameLayout previewContainer;
    private LinearLayout liveControls;
    private LinearLayout translationControls;
    private int previewFrameWidth;
    private int previewFrameHeight;
    private Camera camera;
    private TextView statusView;
    private TextView answer;
    private Button capture;
    private boolean resumed;
    private boolean bound;
    private boolean starting;
    private boolean continueAfterPermissions;
    private LiveService live;
    private LiveMode mode = LiveMode.CAMERA;
    private Button liveTab;
    private Button translationTab;
    private Spinner cameraVoice;
    private Button previewVoice;
    private java.util.List<String> shownLocalVoices = java.util.Collections.emptyList();
    private final java.util.List<String> cameraVoiceIds = new java.util.ArrayList<>();
    private LinearLayout talkButtons;
    private Button partnerButton;
    private Button myButton;
    private Button heldButton;
    private int heldPointer = -1;
    private LinearLayout languageFields;
    private Spinner microphone;
    private LinearLayout microphoneField;
    private Spinner sourceLanguage;
    private Spinner targetLanguage;
    private TextView usage;
    private TextView dataNotice;
    private TextView answerHeading;
    private Button replay;
    private TextView voiceWarning;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            live = ((LiveService.LocalBinder) binder).service();
            live.setListener(MainActivity.this::updateSession);
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            live = null;
            starting = false;
            updateSession();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        if (state != null) mode = LiveMode.from(state.getString("mode"));
        else mode = LiveMode.from(getPreferences(MODE_PRIVATE).getString("mode", ""));
        buildScreen();
        renderMode();
        migrateModel();
        bound = bindService(new Intent(this, LiveService.class), connection, BIND_AUTO_CREATE);
    }

    private void updateSession() {
        boolean active = live != null && live.isActive();
        if (active || (live != null && live.hasStartResult())) starting = false;
        if (active && mode != live.mode()) {
            mode = live.mode();
            sourceLanguage.setSelection(live.source().ordinal());
            targetLanguage.setSelection(live.target().ordinal());
        }
        if (live != null && !shownLocalVoices.equals(live.localKoreanVoices())) {
            String choice = selectedCameraVoice();
            if (shownLocalVoices.isEmpty() && choice.isEmpty()) {
                choice = getPreferences(MODE_PRIVATE).getString("camera_voice", "");
            }
            refreshCameraVoices(live.localKoreanVoices(), choice);
        }
        renderMode();
        if (active && mode == LiveMode.CAMERA) attachLivePreview();
        if (!starting && !active && camera == null) startCamera();
        if (live != null && mode == live.mode()) {
            if (live.status() != null) statusView.setText(live.status());
            answer.setText(live.answer() == null ? emptyAnswer() : live.answer());
        }
    }

    private String emptyAnswer() {
        return mode == LiveMode.CAMERA ? "질문하면 답변이 여기에 표시돼요." : "말하면 번역문이 여기에 표시돼요.";
    }

    private void renderMode() {
        boolean active = live != null && live.isActive();
        boolean cameraMode = mode == LiveMode.CAMERA;
        String warning = live != null && mode == live.mode() ? live.voiceWarning() : null;
        voiceWarning.setText(warning);
        voiceWarning.setVisibility(warning != null ? TextView.VISIBLE : TextView.GONE);
        liveTab.setSelected(cameraMode);
        translationTab.setSelected(!cameraMode);
        liveTab.setBackground(background(cameraMode ? 0xff493e68 : 0xff22212d));
        translationTab.setBackground(background(cameraMode ? 0xff22212d : 0xff493e68));
        cameraVoice.setEnabled(!active && !starting);
        previewVoice.setEnabled(live != null && !active && !starting);
        previewContainer.setVisibility(cameraMode ? FrameLayout.VISIBLE : FrameLayout.GONE);
        LinearLayout controls = cameraMode ? liveControls : translationControls;
        if (statusView.getParent() != controls) {
            LinearLayout previous = (LinearLayout) statusView.getParent();
            previous.removeView(statusView);
            previous.removeView(capture);
            controls.addView(statusView);
            controls.addView(capture);
        }
        liveControls.setVisibility(cameraMode ? LinearLayout.VISIBLE : LinearLayout.GONE);
        translationControls.setVisibility(cameraMode ? LinearLayout.GONE : LinearLayout.VISIBLE);
        microphoneField.setVisibility(cameraMode ? LinearLayout.VISIBLE : LinearLayout.GONE);
        microphone.setEnabled(!active && !starting);
        languageFields.setVisibility(cameraMode ? LinearLayout.GONE : LinearLayout.VISIBLE);
        sourceLanguage.setEnabled(!active && !starting);
        targetLanguage.setEnabled(!active && !starting);
        talkButtons.setVisibility(!cameraMode && active ? LinearLayout.VISIBLE : LinearLayout.GONE);
        boolean canTalk = active && live.canTalk();
        partnerButton.setEnabled(canTalk || heldButton == partnerButton);
        myButton.setEnabled(canTalk || heldButton == myButton);
        usage.setText(cameraMode ? "“지금 앞에 있는 거 뭐야?”라고 물어보세요."
            : "말하는 사람의 버튼을 누른 채 말하고, 손을 떼면 번역을 읽어줘요.");
        dataNotice.setText(cameraMode
            ? "홈으로 나가도 카메라와 마이크를 사용해요. 질문마다 화면 한 장과 질문 텍스트를 Gemini로 보내요."
            : "버튼을 누르는 동안 녹음하고, 손을 떼면 녹음한 음성을 Gemini로 보내요.");
        answerHeading.setText(cameraMode ? "Gemini 답변" : "번역문");
        capture.setEnabled(!starting);
        capture.setText(cameraMode ? (active ? "음성 대기 종료" : "음성 대기 시작")
            : (active ? "대화번역 종료" : "대화번역 시작"));
    }

    private void selectMode(LiveMode selected) {
        if (mode == selected || starting) return;
        if (live != null && live.isActive()) live.finishSession("음성 대기 꺼짐");
        mode = selected;
        getPreferences(MODE_PRIVATE).edit().putString("mode", mode.name()).apply();
        releaseCamera();
        renderMode();
        statusView.setText(mode == LiveMode.CAMERA ? "후면 카메라 준비 중" : "대화번역 대기 중");
        answer.setText(emptyAnswer());
        startCamera();
    }

    private Spinner languagePicker(LinearLayout page, String label, String setting, SpokenLanguage fallback) {
        TextView caption = text(page, label, 14, 0xffb9b4ca);
        Spinner picker = new Spinner(this);
        picker.setId(android.view.View.generateViewId());
        caption.setLabelFor(picker.getId());
        ArrayAdapter<SpokenLanguage> options = new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_item, SpokenLanguage.values());
        options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(options);
        picker.setSelection(SpokenLanguage.from(
            getPreferences(MODE_PRIVATE).getString(setting, fallback.tag), fallback).ordinal());
        page.addView(picker, new LinearLayout.LayoutParams(-1, dp(48)));
        return picker;
    }

    private void attachLivePreview() {
        if (!resumed || mode != LiveMode.CAMERA || live == null || !live.isActive() || !preview.isAvailable()) return;
        releaseCamera();
        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        live.setPreview(preview.getSurfaceTexture(), rotation);
        resizePreview(live.previewWidth(), live.previewHeight());
    }

    private void resizePreview(int width, int height) {
        if (width <= 0 || height <= 0) return;
        previewFrameWidth = width;
        previewFrameHeight = height;
        int viewWidth = preview.getWidth();
        int viewHeight = preview.getHeight();
        if (viewWidth <= 0 || viewHeight <= 0) return;
        float pictureAspect = (float) width / height;
        float viewAspect = (float) viewWidth / viewHeight;
        android.graphics.Matrix transform = new android.graphics.Matrix();
        transform.setScale(Math.max(1f, pictureAspect / viewAspect),
            Math.max(1f, viewAspect / pictureAspect), viewWidth / 2f, viewHeight / 2f);
        preview.setTransform(transform);
    }

    private void buildScreen() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(0xff101016);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xff101016);
        page.setPadding(dp(24), dp(8), dp(24), dp(20));
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        scroll.setFillViewport(true);
        scroll.addView(page);
        TextView title = text(screen, "닥또리 Live", 28, 0xfff4f1ff);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setPadding(dp(24), dp(8), dp(24), dp(4));
        liveControls = new LinearLayout(this);
        liveControls.setOrientation(LinearLayout.VERTICAL);
        liveControls.setPadding(dp(24), dp(8), dp(24), dp(2));
        liveControls.setBackgroundColor(0xff101016);
        screen.addView(liveControls, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(12), dp(4), dp(12), dp(4));
        screen.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        liveTab = button(tabs, "LIVE", false, () -> selectMode(LiveMode.CAMERA));
        translationTab = button(tabs, "번역", false, () -> selectMode(LiveMode.INTERPRET));
        for (Button tab : new Button[]{liveTab, translationTab}) {
            LinearLayout.LayoutParams tabLayout = new LinearLayout.LayoutParams(0, dp(48), 1);
            tabLayout.setMargins(dp(4), 0, dp(4), 0);
            tab.setLayoutParams(tabLayout);
        }
        setContentView(screen);
        microphoneField = new LinearLayout(this);
        microphoneField.setOrientation(LinearLayout.VERTICAL);
        page.addView(microphoneField, new LinearLayout.LayoutParams(-1, -2));
        TextView micLabel = text(microphoneField, "질문 마이크", 14, 0xffb9b4ca);
        microphone = new Spinner(this);
        microphone.setId(android.view.View.generateViewId());
        micLabel.setLabelFor(microphone.getId());
        ArrayAdapter<String> inputs = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
            new String[]{"휴대폰 기본 마이크", "블루투스 헤드셋 마이크"});
        inputs.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        microphone.setAdapter(inputs);
        microphone.setSelection(getPreferences(MODE_PRIVATE).getBoolean("bluetooth_mic", false) ? 1 : 0);
        microphoneField.addView(microphone, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView voiceLabel = text(microphoneField, "답변 목소리", 14, 0xffb9b4ca);
        cameraVoice = new Spinner(this);
        cameraVoice.setId(android.view.View.generateViewId());
        voiceLabel.setLabelFor(cameraVoice.getId());
        refreshCameraVoices(java.util.Collections.emptyList(),
            getPreferences(MODE_PRIVATE).getString("camera_voice", ""));
        microphoneField.addView(cameraVoice, new LinearLayout.LayoutParams(-1, dp(48)));
        previewVoice = button(microphoneField, "로컬 목소리 들어보기", false, () -> {
            if (live == null) return;
            String choice = selectedCameraVoice();
            if (choice.startsWith("local:")) live.previewLocalVoice(choice.substring(6));
            else live.previewLocalVoice("");
        });
        languageFields = new LinearLayout(this);
        languageFields.setOrientation(LinearLayout.VERTICAL);
        page.addView(languageFields, new LinearLayout.LayoutParams(-1, -2));
        sourceLanguage = languagePicker(languageFields, "내 언어", "source", SpokenLanguage.KOREAN);
        targetLanguage = languagePicker(languageFields, "상대방 언어", "target", SpokenLanguage.ENGLISH);
        preview = new TextureView(this);
        preview.setContentDescription("후면 카메라 미리보기");
        previewContainer = new FrameLayout(this);
        previewContainer.setBackgroundColor(0xff08080b);
        previewContainer.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        int side = squarePreviewSize();
        LinearLayout.LayoutParams previewLayout = new LinearLayout.LayoutParams(side, side);
        previewLayout.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        previewLayout.bottomMargin = dp(8);
        liveControls.addView(previewContainer, previewLayout);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height) {
                if (live != null && live.isActive()) attachLivePreview();
                else startCamera();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int width,int height) {
                resizePreview(previewFrameWidth, previewFrameHeight);
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                if (live != null) live.detachPreview(surface);
                releaseCamera();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        translationControls = new LinearLayout(this);
        translationControls.setOrientation(LinearLayout.VERTICAL);
        page.addView(translationControls, new LinearLayout.LayoutParams(-1, -2));
        statusView = text(translationControls, "준비 중", 14, 0xffb9b4ca);
        statusView.setMaxLines(2);
        statusView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        capture = button(translationControls, "음성 대기 시작", true, this::toggleListening);
        LinearLayout.LayoutParams captureLayout = (LinearLayout.LayoutParams) capture.getLayoutParams();
        captureLayout.topMargin = dp(6);
        captureLayout.bottomMargin = dp(4);
        talkButtons = new LinearLayout(this);
        page.addView(talkButtons, new LinearLayout.LayoutParams(-1, -2));
        partnerButton = talkButton("상대방", false);
        myButton = talkButton("나", true);
        answerHeading = text(page, "Gemini 답변", 18, 0xffe4d8ff);
        answerHeading.setPadding(0, dp(6), 0, dp(6));
        answer = text(page, emptyAnswer(), 17, 0xfff4f1ff);
        answer.setPadding(dp(16), dp(16), dp(16), dp(16));
        answer.setBackground(background(0xff22212d));
        voiceWarning = text(page, "", 14, 0xffffcc99);
        voiceWarning.setVisibility(TextView.GONE);
        replay = button(page, "답변 다시 듣기", false, () -> { if (live != null) live.replayAnswer(); });
        usage = text(page, "", 15, 0xffb9b4ca);
        dataNotice = text(page, "", 13, 0xffb9b4ca);
        page.removeView(microphoneField);
        page.addView(microphoneField);
        button(page, "음성 읽기 속도", false, this::showSpeechRate);
        button(page, "Gemini 설정", false, this::settings);
    }

    private int squarePreviewSize() {
        android.content.res.Configuration configuration = getResources().getConfiguration();
        return dp(Math.max(1, Math.min(200, Math.min(configuration.screenWidthDp - 48,
            configuration.screenHeightDp / 3))));
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        android.view.ViewGroup.LayoutParams size = previewContainer.getLayoutParams();
        size.width = squarePreviewSize();
        size.height = size.width;
        previewContainer.setLayoutParams(size);
        if (live != null && live.isActive()) attachLivePreview();
    }

    private void showSpeechRate() {
        android.content.SharedPreferences settings = getSharedPreferences(VoiceOutput.PREFS, MODE_PRIVATE);
        float current = settings.getFloat(VoiceOutput.RATE, 1.0f);
        int selected = 2;
        for (int i = 0; i < VoiceOutput.RATES.length; i++) {
            if (VoiceOutput.RATES[i] == current) selected = i;
        }
        new AlertDialog.Builder(this).setTitle("음성 읽기 속도")
            .setSingleChoiceItems(new String[]{"아주 느리게 (0.65배)", "느리게 (0.8배)",
                "보통 (1.0배)", "빠르게 (1.15배)"}, selected, (dialog, choice) -> {
                    settings.edit().putFloat(VoiceOutput.RATE, VoiceOutput.RATES[choice]).apply();
                    dialog.dismiss();
                    toast("다음 음성 재생부터 적용돼요.");
                })
            .setNegativeButton("닫기", null).show();
    }

    private Button talkButton(String label, boolean mine) {
        Button button = button(talkButtons, label, true,
            () -> toast("버튼을 누른 채 말하고 손을 떼세요."));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, dp(64), 1);
        layout.setMargins(mine ? dp(6) : 0, dp(6), mine ? 0 : dp(6), dp(6));
        button.setLayoutParams(layout);
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (heldButton != null || live == null || !live.canTalk()) return true;
                    heldButton = button;
                    heldPointer = event.getPointerId(0);
                    button.getParent().requestDisallowInterceptTouchEvent(true);
                    button.setPressed(true);
                    if (!live.beginTalk(mine)) releaseTalk(false);
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                    if (heldButton == button && event.getPointerId(event.getActionIndex()) == heldPointer) {
                        releaseTalk(true);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (heldButton == button) releaseTalk(false);
                    return true;
                default:
                    return true;
            }
        });
        return button;
    }

    private void releaseTalk(boolean translate) {
        if (heldButton == null) return;
        heldButton.setPressed(false);
        heldButton.getParent().requestDisallowInterceptTouchEvent(false);
        heldButton = null;
        heldPointer = -1;
        if (live != null) {
            if (translate) live.endTalk();
            else live.cancelTalk("녹음을 취소했어요. 다시 눌러주세요.");
        }
        renderMode();
    }

    private String selectedCameraVoice() {
        int position = cameraVoice.getSelectedItemPosition();
        return position >= 0 && position < cameraVoiceIds.size() ? cameraVoiceIds.get(position) : "";
    }

    private void refreshCameraVoices(java.util.List<String> local, String selected) {
        shownLocalVoices = local;
        cameraVoiceIds.clear();
        java.util.List<String> labels = new java.util.ArrayList<>();
        cameraVoiceIds.add("");
        labels.add("기기 기본 음성");
        for (String name : local) {
            cameraVoiceIds.add("local:" + name);
            labels.add("한국어 로컬 " + (cameraVoiceIds.size() - 1) + " · " + name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cameraVoice.setAdapter(adapter);
        cameraVoice.setSelection(Math.max(0, cameraVoiceIds.indexOf(selected)));
    }

    private TextView text(LinearLayout page, String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        page.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private Button button(LinearLayout page, String title, boolean primary, Runnable action) {
        Button view = new Button(this);
        view.setText(title);
        view.setAllCaps(false);
        view.setTextSize(16);
        view.setTextColor(primary ? 0xff201334 : 0xffeee7ff);
        view.setBackgroundTintList(null);
        view.setBackground(background(primary ? 0xffc4adff : 0xff292637));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, dp(50));
        layout.topMargin = dp(12);
        layout.bottomMargin = dp(5);
        page.addView(view, layout);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private GradientDrawable background(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String model() {
        return LiveService.model(this);
    }

    private void migrateModel() {
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        if (prefs.getBoolean("model_migrated_v3", false)) return;
        android.content.SharedPreferences.Editor edit = prefs.edit().putBoolean("model_migrated_v3", true);
        if ("gemini-3.1-flash-lite".equals(prefs.getString("model", ""))) edit.remove("model");
        edit.apply();
    }

    private void settings() {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(22), 0, dp(22), 0);
        EditText key = new EditText(this);
        key.setHint("Gemini API 키");
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(KeyVault.read(this));
        fields.addView(key);
        EditText modelId = new EditText(this);
        modelId.setHint("Gemini 모델 ID");
        modelId.setSingleLine(true);
        modelId.setText(model());
        fields.addView(modelId);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Gemini 설정").setView(fields)
            .setNegativeButton("취소", null).setPositiveButton("저장", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String id = modelId.getText().toString().trim();
            if (!id.matches("[A-Za-z0-9._-]+")) {
                modelId.setError("모델 ID를 확인해 주세요.");
                return;
            }
            try {
                KeyVault.write(this, key.getText().toString().trim());
                getPreferences(MODE_PRIVATE).edit().putString("model", id).apply();
                dialog.dismiss();
            } catch (Exception e) {
                toast("API 키를 저장하지 못했어요.");
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        if (live != null && live.isActive()) {
            updateSession();
        } else if (mode == LiveMode.CAMERA) {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                statusView.setText("카메라 권한이 필요해요.");
            } else startCamera();
        } else if (live == null || live.mode() != mode || live.status() == null) {
            statusView.setText(mode.label + " 대기 중");
        }
        if (continueAfterPermissions) {
            continueAfterPermissions = false;
            toggleListening();
        }
    }

    @Override protected void onPause() {
        resumed=false;
        releaseTalk(false);
        if (live != null && preview.isAvailable()) live.detachPreview(preview.getSurfaceTexture());
        releaseCamera();
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (request == NOTIFICATION_PERMISSION) {
            if (resumed) toggleListening();
            else continueAfterPermissions = true;
            return;
        }
        if(results.length==0 || results[0]!=PackageManager.PERMISSION_GRANTED){
            statusView.setText("권한을 허용하면 사용할 수 있어요.");
            return;
        }
        if (request == CAMERA_PERMISSION || request == MIC_PERMISSION) {
            if (resumed) toggleListening();
            else continueAfterPermissions = true;
        }
    }

    private void startCamera() {
        if(mode != LiveMode.CAMERA || !resumed || starting || (live != null && live.isActive()) || camera!=null || !preview.isAvailable()
            || checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) return;
        Camera.CameraInfo info=new Camera.CameraInfo();
        try{
            for(int id=0;id<Camera.getNumberOfCameras();id++){
                Camera.getCameraInfo(id,info);
                if(info.facing!=Camera.CameraInfo.CAMERA_FACING_BACK)continue;
                camera=Camera.open(id);
                int display=getWindowManager().getDefaultDisplay().getRotation();
                int degrees=display==Surface.ROTATION_90?90:display==Surface.ROTATION_180?180:
                    display==Surface.ROTATION_270?270:0;
                int orientation=(info.orientation-degrees+360)%360;
                camera.setDisplayOrientation(orientation);
                Camera.Parameters params=camera.getParameters();
                if(params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)){
                    params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
                    camera.setParameters(params);
                }
                Camera.Size size=camera.getParameters().getPreviewSize();
                int frameWidth=orientation%180==0?size.width:size.height;
                int frameHeight=orientation%180==0?size.height:size.width;
                resizePreview(frameWidth, frameHeight);
                camera.setPreviewTexture(preview.getSurfaceTexture());
                camera.startPreview();
                statusView.setText("후면 카메라 켜짐");
                return;
            }
            statusView.setText("사용할 후면 카메라가 없어요.");
        }catch(IOException | RuntimeException e){
            releaseCamera();
            statusView.setText("카메라를 열지 못했어요.");
        }
    }

    private void releaseCamera() {
        if(camera==null)return;
        camera.release();
        camera=null;
    }

    private void toggleListening() {
        if (starting) return;
        if (live != null && live.isActive()) {
            live.finishSession("음성 대기 꺼짐");
            return;
        }
        if (mode == LiveMode.CAMERA && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
            return;
        }
        if (mode != LiveMode.CAMERA && sourceLanguage.getSelectedItemPosition() == targetLanguage.getSelectedItemPosition()) {
            statusView.setText("서로 다른 언어를 선택해 주세요.");
            return;
        }
        if (KeyVault.read(this).isEmpty()) { settings(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            && !getPreferences(MODE_PRIVATE).getBoolean("notification_prompted", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notification_prompted", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
            return;
        }
        startLive();
    }

    private void startLive() {
        if (!resumed || starting) return;
        starting = true;
        renderMode();
        answer.setText(emptyAnswer());
        releaseCamera();
        SpokenLanguage source = (SpokenLanguage) sourceLanguage.getSelectedItem();
        SpokenLanguage target = (SpokenLanguage) targetLanguage.getSelectedItem();
        getPreferences(MODE_PRIVATE).edit().putString("source", source.tag).putString("target", target.tag).apply();
        Intent intent = new Intent(this, LiveService.class);
        intent.putExtra(LiveService.EXTRA_MODE, mode.name());
        if (mode == LiveMode.CAMERA) {
            boolean bluetooth = microphone.getSelectedItemPosition() == 1;
            getPreferences(MODE_PRIVATE).edit().putBoolean("bluetooth_mic", bluetooth).apply();
            intent.putExtra(LiveService.EXTRA_BLUETOOTH_MIC, bluetooth);
            String voice = selectedCameraVoice();
            getPreferences(MODE_PRIVATE).edit().putString("camera_voice", voice).apply();
            intent.putExtra(LiveService.EXTRA_CAMERA_VOICE, voice);
        }
        intent.putExtra(LiveService.EXTRA_SOURCE, source.tag);
        intent.putExtra(LiveService.EXTRA_TARGET, target.tag);
        intent.putExtra(LiveService.EXTRA_ROTATION, getWindowManager().getDefaultDisplay().getRotation());
        try {
            startForegroundService(intent);
        } catch (RuntimeException error) {
            starting = false;
            renderMode();
            startCamera();
            statusView.setText("음성 대기를 시작하지 못했어요.");
        }
    }

    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_SHORT).show(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("mode", mode.name());
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        if (live != null) live.setListener(null);
        if (bound) unbindService(connection);
        releaseCamera();
        super.onDestroy();
    }
}
