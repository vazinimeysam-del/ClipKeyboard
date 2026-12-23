package com.custom.clipkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class ClipKeyboardService extends InputMethodService {

    private static final String PREFS_NAME = "clip_kb_prefs";
    private static final String KEY_LAST_TEXT = "last_seen_text";
    private static final String KEY_LAST_TS = "last_seen_ts";
    private static final String KEY_NEWEST_FIRST = "newest_first";

    private static final String[] ROW1_LETTERS = {"ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"};
    private static final String[] ROW1_HINTS = {"۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹", "۰", ""};
    private static final String[] ROW2_LETTERS = {"ش", "س", "ی", "ب", "ل", "ا", "ت", "ن", "م", "ک", "گ"};
    private static final String[] ROW3_LETTERS = {"ظ", "ط", "ژ", "ز", "ر", "ذ", "د", "پ", "و", "چ"};

    private static final String[] SYM_ROW1 = {"۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹", "۰"};
    private static final String[] SYM_ROW2 = {"@", "#", "$", "%", "&", "*", "-", "+", "(", ")"};
    private static final String[] SYM_ROW3 = {"!", "\"", "'", ":", ";", "/", "؟", "_", "="};

    private ClipboardManager clipboardManager;
    private ClipboardDbHelper dbHelper;
    private SharedPreferences prefs;

    private View rootView;
    private View persianLayout;
    private View symbolsLayout;
    private View clipboardLayout;
    private TextView tvClipBadge;
    private TextView tvClipCount;
    private TextView btnClipSort;
    private TextView btnClipClear;
    private TextView tvClipEmpty;
    private RecyclerView rvClipboard;
    private ClipboardAdapter clipboardAdapter;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isDeleting = false;
    private boolean newestFirst = true;
    private boolean clearArmed = false;
    private String lastCapturedMemoryText = "";
    private long lastCapturedMemoryTime = 0L;
    private float spaceStartX = 0f;
    private boolean spaceDragged = false;

    private final Runnable repeatDeleteRunnable = new Runnable() {
        @Override
        public void run() {
            if (isDeleting) {
                performBackspace();
                handler.postDelayed(this, 55);
            }
        }
    };

    private final Runnable disarmClearRunnable = new Runnable() {
        @Override
        public void run() {
            clearArmed = false;
            if (btnClipClear != null) {
                btnClipClear.setText("پاک‌سازی");
            }
        }
    };

    private final ClipboardManager.OnPrimaryClipChangedListener clipListener =
            () -> captureSystemClipboard(true, false);

    @Override
    public void onCreate() {
        super.onCreate();
        dbHelper = ClipboardDbHelper.getInstance(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        newestFirst = prefs.getBoolean(KEY_NEWEST_FIRST, true);
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            try {
                clipboardManager.addPrimaryClipChangedListener(clipListener);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (clipboardManager != null) {
            try {
                clipboardManager.removePrimaryClipChangedListener(clipListener);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public View onCreateInputView() {
        rootView = getLayoutInflater().inflate(R.layout.keyboard_view, null);
        persianLayout = rootView.findViewById(R.id.persian_layout);
        symbolsLayout = rootView.findViewById(R.id.symbols_layout);
        clipboardLayout = rootView.findViewById(R.id.clipboard_layout);
        tvClipBadge = rootView.findViewById(R.id.tv_clip_badge);
        tvClipCount = rootView.findViewById(R.id.tv_clip_count);
        btnClipSort = rootView.findViewById(R.id.btn_clip_sort);
        btnClipClear = rootView.findViewById(R.id.btn_clip_clear);
        tvClipEmpty = rootView.findViewById(R.id.tv_clip_empty);
        rvClipboard = rootView.findViewById(R.id.rv_clipboard);

        buildPersianRows();
        buildSymbolRows();
        setupBottomRow();
        setupToolbar();
        setupClipboardPanel();
        updateBadgeCount();

        return rootView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        captureSystemClipboard(false, false);
        updateBadgeCount();
        if (clipboardLayout != null && clipboardLayout.getVisibility() == View.VISIBLE) {
            refreshClipboardList();
        }
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        captureSystemClipboard(false, false);
        updateBadgeCount();
    }

    private void buildPersianRows() {
        LinearLayout row1 = rootView.findViewById(R.id.row1_container);
        LinearLayout row2 = rootView.findViewById(R.id.row2_container);
        LinearLayout row3 = rootView.findViewById(R.id.row3_container);

        row1.removeAllViews();
        row2.removeAllViews();
        row3.removeAllViews();

        for (int i = 0; i < ROW1_LETTERS.length; i++) {
            row1.addView(createLetterKey(ROW1_LETTERS[i], ROW1_HINTS[i], 1f));
        }
        for (String letter : ROW2_LETTERS) {
            row2.addView(createLetterKey(letter, "", 1f));
        }
        for (String letter : ROW3_LETTERS) {
            row3.addView(createLetterKey(letter, "", 1f));
        }
        row3.addView(createBackspaceKey(1.45f));
    }

    private void buildSymbolRows() {
        LinearLayout sym1 = rootView.findViewById(R.id.sym_row1_container);
        LinearLayout sym2 = rootView.findViewById(R.id.sym_row2_container);
        LinearLayout sym3 = rootView.findViewById(R.id.sym_row3_container);

        sym1.removeAllViews();
        sym2.removeAllViews();
        sym3.removeAllViews();

        for (int i = 0; i < SYM_ROW1.length; i++) {
            String latin = String.valueOf((i + 1) % 10);
            sym1.addView(createLetterKey(SYM_ROW1[i], latin, 1f));
        }
        for (String sym : SYM_ROW2) {
            sym2.addView(createLetterKey(sym, "", 1f));
        }
        for (String sym : SYM_ROW3) {
            sym3.addView(createLetterKey(sym, "", 1f));
        }
        sym3.addView(createBackspaceKey(1.5f));
    }

    private View createLetterKey(final String primary, final String secondary, float weight) {
        FrameLayout keyBox = new FrameLayout(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        int marginH = dp(2);
        int marginV = dp(3);
        params.setMargins(marginH, marginV, marginH, marginV);
        keyBox.setLayoutParams(params);
        keyBox.setBackgroundResource(R.drawable.bg_key_white);
        keyBox.setClickable(true);
        keyBox.setFocusable(true);

        TextView mainTv = new TextView(this);
        mainTv.setText(primary);
        mainTv.setTextColor(Color.parseColor("#1A1A1A"));
        mainTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        mainTv.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams mainParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        keyBox.addView(mainTv, mainParams);

        if (secondary != null && !secondary.isEmpty()) {
            TextView hintTv = new TextView(this);
            hintTv.setText(secondary);
            hintTv.setTextColor(Color.parseColor("#4F4343"));
            hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            hintTv.setPadding(0, dp(1), dp(3), 0);
            FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.END);
            keyBox.addView(hintTv, hintParams);
        }

        keyBox.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText(primary);
        });

        if (secondary != null && !secondary.isEmpty()) {
            keyBox.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                commitText(secondary);
                return true;
            });
        }

        return keyBox;
    }

    private View createBackspaceKey(float weight) {
        ImageButton btn = new ImageButton(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        int marginH = dp(2);
        int marginV = dp(3);
        params.setMargins(marginH, marginV, marginH, marginV);
        btn.setLayoutParams(params);
        btn.setBackgroundResource(R.drawable.bg_key_pink);
        btn.setImageResource(R.drawable.ic_backspace);
        btn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);

        btn.setOnTouchListener((v, event) -> {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                performBackspace();
                isDeleting = true;
                handler.removeCallbacks(repeatDeleteRunnable);
                handler.postDelayed(repeatDeleteRunnable, 380);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                isDeleting = false;
                handler.removeCallbacks(repeatDeleteRunnable);
                return true;
            }
            return false;
        });

        return btn;
    }

    private void setupBottomRow() {
        View btnSymbols = rootView.findViewById(R.id.btn_symbols);
        View btnCommaEmoji = rootView.findViewById(R.id.btn_comma_emoji);
        View btnGlobe = rootView.findViewById(R.id.btn_globe);
        View btnSpace = rootView.findViewById(R.id.btn_space);
        View btnZwnj = rootView.findViewById(R.id.btn_zwnj);
        View btnDot = rootView.findViewById(R.id.btn_dot);
        View btnEnter = rootView.findViewById(R.id.btn_enter);

        View btnAbc = rootView.findViewById(R.id.btn_abc);
        View btnSymComma = rootView.findViewById(R.id.btn_sym_comma);
        View btnSymSpace = rootView.findViewById(R.id.btn_sym_space);
        View btnSymDot = rootView.findViewById(R.id.btn_sym_dot);
        View btnSymEnter = rootView.findViewById(R.id.btn_sym_enter);

        btnSymbols.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showMode(1);
        });
        btnAbc.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showMode(0);
        });

        btnCommaEmoji.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText("،");
        });
        btnSymComma.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText("،");
        });

        btnGlobe.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            switchKeyboard();
        });
        btnGlobe.setOnLongClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showInputMethodPicker();
            }
            return true;
        });

        btnSpace.setOnTouchListener((v, event) -> {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                spaceStartX = event.getX();
                spaceDragged = false;
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - spaceStartX;
                int threshold = dp(20);
                if (Math.abs(dx) >= threshold) {
                    spaceDragged = true;
                    spaceStartX = event.getX();
                    moveCursor(dx > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                if (action == MotionEvent.ACTION_UP && !spaceDragged) {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    commitText(" ");
                }
                return true;
            }
            return false;
        });

        btnSymSpace.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText(" ");
        });

        btnZwnj.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText("\u200c");
        });

        btnDot.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText(".");
        });
        btnDot.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            commitText("؟");
            return true;
        });
        btnSymDot.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            commitText(".");
        });

        View.OnClickListener enterListener = v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            performEnter();
        };
        btnEnter.setOnClickListener(enterListener);
        btnSymEnter.setOnClickListener(enterListener);
    }

    private void setupToolbar() {
        View btnMic = rootView.findViewById(R.id.btn_mic);
        View btnEmojiTop = rootView.findViewById(R.id.btn_emoji_top);
        View btnSettingsTop = rootView.findViewById(R.id.btn_settings_top);
        View btnClipboardTop = rootView.findViewById(R.id.btn_clipboard_top);
        View btnStickerTop = rootView.findViewById(R.id.btn_sticker_top);
        View btnMenuTop = rootView.findViewById(R.id.btn_menu_top);

        btnClipboardTop.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (clipboardLayout.getVisibility() == View.VISIBLE) {
                showMode(0);
            } else {
                captureSystemClipboard(false, false);
                showMode(2);
            }
        });

        btnSettingsTop.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        });

        btnMic.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            captureSystemClipboard(false, true);
        });

        btnEmojiTop.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (clipboardLayout.getVisibility() == View.VISIBLE) {
                showMode(0);
            }
        });

        btnStickerTop.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            captureSystemClipboard(false, false);
            showMode(2);
        });

        btnMenuTop.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            newestFirst = !newestFirst;
            prefs.edit().putBoolean(KEY_NEWEST_FIRST, newestFirst).apply();
            updateSortButtonLabel();
            if (clipboardLayout.getVisibility() == View.VISIBLE) {
                refreshClipboardList();
            } else {
                showMode(2);
            }
        });
    }

    private void setupClipboardPanel() {
        rvClipboard.setLayoutManager(new LinearLayoutManager(this));
        clipboardAdapter = new ClipboardAdapter(new ClipboardAdapter.OnClipActionListener() {
            @Override
            public void onPaste(ClipboardItem item) {
                rootView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                commitText(item.content);
            }

            @Override
            public void onLongPaste(ClipboardItem item) {
                rootView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                commitText(item.content + "\n");
            }

            @Override
            public void onPin(ClipboardItem item) {
                rootView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dbHelper.togglePin(item.id, item.pinned);
                refreshClipboardList();
            }

            @Override
            public void onDelete(ClipboardItem item) {
                rootView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dbHelper.deleteClip(item.id);
                refreshClipboardList();
                updateBadgeCount();
            }
        });
        rvClipboard.setAdapter(clipboardAdapter);

        rootView.findViewById(R.id.btn_clip_back).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showMode(0);
        });

        updateSortButtonLabel();
        btnClipSort.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            newestFirst = !newestFirst;
            prefs.edit().putBoolean(KEY_NEWEST_FIRST, newestFirst).apply();
            updateSortButtonLabel();
            refreshClipboardList();
        });

        rootView.findViewById(R.id.btn_clip_capture).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            captureSystemClipboard(false, true);
            refreshClipboardList();
        });

        btnClipClear.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (!clearArmed) {
                clearArmed = true;
                btnClipClear.setText("تایید حذف؟");
                handler.removeCallbacks(disarmClearRunnable);
                handler.postDelayed(disarmClearRunnable, 2500);
            } else {
                clearArmed = false;
                handler.removeCallbacks(disarmClearRunnable);
                btnClipClear.setText("پاک‌سازی");
                dbHelper.clearUnpinned();
                refreshClipboardList();
                updateBadgeCount();
            }
        });
    }

    private void showMode(int mode) {
        persianLayout.setVisibility(mode == 0 ? View.VISIBLE : View.GONE);
        symbolsLayout.setVisibility(mode == 1 ? View.VISIBLE : View.GONE);
        clipboardLayout.setVisibility(mode == 2 ? View.VISIBLE : View.GONE);
        if (mode == 2) {
            refreshClipboardList();
        }
    }

    private void updateSortButtonLabel() {
        if (btnClipSort != null) {
            btnClipSort.setText(newestFirst ? "جدیدترین" : "از کپی ۱");
        }
    }

    private void refreshClipboardList() {
        List<ClipboardItem> items = dbHelper.getAllClips(newestFirst, null);
        clipboardAdapter.setItems(items);
        int count = items.size();
        tvClipCount.setText("کلیپ‌بورد (" + ClipboardDbHelper.toPersianDigits(String.valueOf(count)) + ")");
        tvClipEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        rvClipboard.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
    }

    private void updateBadgeCount() {
        if (tvClipBadge == null) {
            return;
        }
        int count = dbHelper.getTotalCount();
        if (count > 0) {
            tvClipBadge.setVisibility(View.VISIBLE);
            tvClipBadge.setText(ClipboardDbHelper.toPersianDigits(String.valueOf(count)));
        } else {
            tvClipBadge.setVisibility(View.GONE);
        }
    }

    private void captureSystemClipboard(boolean fromListener, boolean forceSave) {
        if (clipboardManager == null) {
            return;
        }
        try {
            if (!clipboardManager.hasPrimaryClip()) {
                return;
            }
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return;
            }
            CharSequence raw = clip.getItemAt(0).coerceToText(this);
            if (raw == null) {
                return;
            }
            String text = raw.toString();
            if (text.trim().isEmpty()) {
                return;
            }

            long clipTs = 0L;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && clip.getDescription() != null) {
                clipTs = clip.getDescription().getTimestamp();
            }

            long now = System.currentTimeMillis();
            if (!forceSave) {
                if (fromListener) {
                    if (text.equals(lastCapturedMemoryText) && Math.abs(now - lastCapturedMemoryTime) < 1200) {
                        return;
                    }
                } else {
                    String lastSavedText = prefs.getString(KEY_LAST_TEXT, "");
                    long lastSavedTs = prefs.getLong(KEY_LAST_TS, 0L);
                    boolean sameText = text.equals(lastSavedText);
                    boolean sameTs = (clipTs == 0L || clipTs == lastSavedTs);
                    if (sameText && sameTs) {
                        return;
                    }
                }
            }

            int assignedNumber = dbHelper.addClip(text);
            if (assignedNumber > 0) {
                lastCapturedMemoryText = text;
                lastCapturedMemoryTime = now;
                prefs.edit()
                        .putString(KEY_LAST_TEXT, text)
                        .putLong(KEY_LAST_TS, clipTs)
                        .apply();
                updateBadgeCount();
                if (clipboardLayout != null && clipboardLayout.getVisibility() == View.VISIBLE) {
                    refreshClipboardList();
                }
                if (forceSave) {
                    Toast.makeText(this, "کپی " + ClipboardDbHelper.toPersianDigits(String.valueOf(assignedNumber)) + " ذخیره شد", Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void commitText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(text, 1);
        }
    }

    private void performBackspace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
        } else {
            ic.deleteSurroundingText(1, 0);
        }
    }

    private void performEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        EditorInfo info = getCurrentInputEditorInfo();
        if (info != null) {
            int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnterAction = (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action);
                return;
            }
        }
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
    }

    private void moveCursor(int keyCode) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        }
    }

    private void switchKeyboard() {
        boolean switched = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switched = switchToNextInputMethod(false);
        } else {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getWindow() != null && getWindow().getWindow() != null) {
                switched = imm.switchToNextInputMethod(getWindow().getWindow().getAttributes().token, false);
            }
        }
        if (!switched) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showInputMethodPicker();
            }
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()));
    }
}
