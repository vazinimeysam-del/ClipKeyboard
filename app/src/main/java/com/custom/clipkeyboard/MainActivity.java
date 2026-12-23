package com.custom.clipkeyboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class MainActivity extends Activity {

    private ClipboardDbHelper dbHelper;
    private ClipboardAdapter adapter;
    private TextView tvStatus;
    private TextView tvMainCount;
    private TextView btnMainSort;
    private EditText etSearch;
    private boolean newestFirst = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = ClipboardDbHelper.getInstance(this);
        tvStatus = findViewById(R.id.tv_status);
        tvMainCount = findViewById(R.id.tv_main_count);
        btnMainSort = findViewById(R.id.btn_main_sort);
        etSearch = findViewById(R.id.et_search);
        Button btnEnable = findViewById(R.id.btn_enable_ime);
        Button btnSelect = findViewById(R.id.btn_select_ime);
        TextView btnExport = findViewById(R.id.btn_main_export);
        RecyclerView rv = findViewById(R.id.rv_main_clips);

        btnEnable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));

        btnSelect.setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showInputMethodPicker();
            }
        });

        btnMainSort.setOnClickListener(v -> {
            newestFirst = !newestFirst;
            btnMainSort.setText(newestFirst ? "جدیدترین" : "از کپی ۱");
            refreshList();
        });

        btnExport.setOnClickListener(v -> exportAllClips());

        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ClipboardAdapter(new ClipboardAdapter.OnClipActionListener() {
            @Override
            public void onPaste(ClipboardItem item) {
                copyToClipboard(item.content);
                Toast.makeText(MainActivity.this, "کپی " + ClipboardDbHelper.toPersianDigits(String.valueOf(item.copyNumber)) + " در کلیپ‌بورد قرار گرفت", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onLongPaste(ClipboardItem item) {
                copyToClipboard(item.content);
                Toast.makeText(MainActivity.this, "متن کپی شد", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onPin(ClipboardItem item) {
                dbHelper.togglePin(item.id, item.pinned);
                refreshList();
            }

            @Override
            public void onDelete(ClipboardItem item) {
                dbHelper.deleteClip(item.id);
                refreshList();
            }
        });
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshList();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateImeStatus();
        refreshList();
    }

    private void updateImeStatus() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        boolean enabled = false;
        if (imm != null) {
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(info.getPackageName())) {
                    enabled = true;
                    break;
                }
            }
        }
        tvStatus.setText(enabled
                ? "وضعیت کیبورد: فعال است (برای استفاده گزینه ۲ را بزنید)"
                : "وضعیت کیبورد: غیرفعال (ابتدا گزینه ۱ را بزنید و کیبورد را فعال کنید)");
    }

    private void refreshList() {
        String query = etSearch.getText() != null ? etSearch.getText().toString() : "";
        List<ClipboardItem> items = dbHelper.getAllClips(newestFirst, query);
        adapter.setItems(items);
        tvMainCount.setText("آرشیو کپی‌ها (" + ClipboardDbHelper.toPersianDigits(String.valueOf(items.size())) + ")");
    }

    private void exportAllClips() {
        List<ClipboardItem> all = dbHelper.getAllClips(false, null);
        if (all.isEmpty()) {
            Toast.makeText(this, "آرشیو خالی است", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (ClipboardItem item : all) {
            sb.append("کپی ")
                    .append(ClipboardDbHelper.toPersianDigits(String.valueOf(item.copyNumber)))
                    .append(": ")
                    .append(item.content)
                    .append("\n");
        }
        copyToClipboard(sb.toString().trim());
        Toast.makeText(this, "کل آرشیو شماره‌گذاری‌شده کپی شد", Toast.LENGTH_SHORT).show();
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ClipKeyboard", text));
        }
    }
}
