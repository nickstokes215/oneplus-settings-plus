package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Папка своего раздела на главной Настроек. Открывает только добавленные пункты. */
public class FolderActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String section = getIntent() == null ? "" : getIntent().getStringExtra("section");
        if (!HomeOrder.isFolder(section)) {
            finish();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF101114);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(28));

        TextView header = new TextView(this);
        header.setText(UserFolders.titleOf(this, section));
        header.setTextColor(0xFFF4F6F8);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);

        TextView lead = new TextView(this);
        lead.setText("Свои пункты этого раздела. Системный экран здесь не подменяется.");
        lead.setTextColor(0xFFB7BDC7);
        lead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lead.setPadding(0, dp(8), 0, dp(16));
        root.addView(lead);

        ArrayList<String> rows = SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), ""));
        ArrayList<UserApps> apps = UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), ""));
        int shown = 0;
        for (int i = 0; i < rows.size(); i++) {
            String token = rows.get(i);
            if (HomeOrder.isGap(token)) {
                String title = HomeOrder.gapTitle(token);
                if (title.length() > 0) {
                    root.addView(caption(title));
                    shown++;
                }
                continue;
            }
            if (SectionMap.isSep(token)) {
                root.addView(line(SectionMap.sepTitle(token)));
                shown++;
                continue;
            }
            if (!HomeOrder.isUser(token)) {
                continue;
            }
            UserApps app = UserApps.find(apps, token);
            if (app == null) {
                continue;
            }
            root.addView(appRow(app));
            shown++;
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Пока пусто. Пункты добавляются кнопкой «Персонализация» в модуле.");
            empty.setTextColor(0xFFE7C36A);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            root.addView(empty);
        }

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF101114);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, scroll);
        setContentView(frame);
    }

    private View appRow(UserApps app) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF3A2E14);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0xFFE7C36A);
        row.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        TextView title = new TextView(this);
        title.setText(app.title);
        title.setTextColor(0xFFE7C36A);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        row.addView(title);
        String summary = TargetStore.get(this, SectionMap.summaryKey(getIntent().getStringExtra("section"), app.id), "");
        if (summary.length() > 0) {
            TextView sub = new TextView(this);
            sub.setText(summary);
            sub.setTextColor(0xFFC5CBD4);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            row.addView(sub);
        }
        row.setOnClickListener(v -> open(app));
        return row;
    }

    private void open(UserApps app) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(app.pkg);
        if (launch == null) {
            Toast.makeText(this, "Не открыть " + app.pkg, Toast.LENGTH_LONG).show();
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
        } catch (Throwable t) {
            Toast.makeText(this, "Не открыть " + app.title, Toast.LENGTH_LONG).show();
        }
    }

    private TextView caption(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFFE7C36A);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setPadding(dp(4), dp(12), dp(4), dp(6));
        return view;
    }

    private TextView line(String text) {
        TextView view = new TextView(this);
        view.setText(text.length() == 0 ? "—" : text);
        view.setTextColor(0xFFE7C36A);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setPadding(dp(4), dp(6), dp(4), dp(6));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
