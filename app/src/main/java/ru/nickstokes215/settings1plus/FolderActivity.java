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

/**
 * Экран своего раздела.
 * Только имя раздела, приложения и текст, которые заданы в персонализации.
 * Служебных подписей модуля здесь нет. Карточки как у тёмных Настроек OxygenOS.
 */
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
        scroll.setBackgroundColor(0xFF000000);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(24));

        TextView header = new TextView(this);
        header.setText(UserFolders.titleOf(this, section));
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);

        ArrayList<String> rows = SectionMap.parseLayout(section, TargetStore.get(this, SectionMap.layoutKey(section), ""));
        ArrayList<UserApps> apps = UserApps.parse(TargetStore.get(this, SectionMap.appsKey(section), ""));
        LinearLayout card = null;
        for (int i = 0; i < rows.size(); i++) {
            String token = rows.get(i);
            if (HomeOrder.isGap(token)) {
                if (card != null) {
                    root.addView(card);
                    card = null;
                }
                String title = HomeOrder.gapTitle(token);
                if (title.length() > 0) {
                    root.addView(caption(title));
                }
                continue;
            }
            if (SectionMap.isSep(token)) {
                card = card == null ? card() : card;
                if (card.getChildCount() > 0) {
                    card.addView(hairline());
                }
                String text = SectionMap.sepTitle(token);
                if (text.length() > 0) {
                    card.addView(sepText(text));
                }
                continue;
            }
            if (!HomeOrder.isUser(token)) {
                continue;
            }
            UserApps app = UserApps.find(apps, token);
            if (app == null) {
                continue;
            }
            card = card == null ? card() : card;
            if (card.getChildCount() > 0) {
                card.addView(hairline());
            }
            card.addView(appRow(section, app));
        }
        if (card != null) {
            root.addView(card);
        }

        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF000000);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Screen.apply(this, scroll);
        setContentView(frame);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF191919);
        bg.setCornerRadius(dp(20));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        card.setLayoutParams(lp);
        return card;
    }

    private View appRow(String section, UserApps app) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        String custom = TargetStore.get(this, SectionMap.titleKey(section, app.id), "");
        TextView title = new TextView(this);
        title.setText(custom.length() == 0 ? app.title : custom);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        row.addView(title);
        String summary = TargetStore.get(this, SectionMap.summaryKey(section, app.id), "");
        if (summary.length() > 0) {
            TextView sub = new TextView(this);
            sub.setText(summary);
            sub.setTextColor(0xFF8C8C8C);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            sub.setPadding(0, dp(2), 0, 0);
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
        view.setTextColor(0xFF8C8C8C);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setPadding(dp(8), dp(18), dp(8), dp(6));
        return view;
    }

    private TextView sepText(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFF8C8C8C);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        return view;
    }

    private View hairline() {
        View line = new View(this);
        line.setBackgroundColor(0xFF2A2A2A);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        line.setLayoutParams(lp);
        return line;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
