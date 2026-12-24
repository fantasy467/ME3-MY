package com.me3.icon;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int ink = Color.parseColor("#374955");
        final int bg = Color.parseColor("#F6FBFF");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(28));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(ink);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        String[] labels = getResources().getStringArray(R.array.app_labels);
        String[] slugs = getResources().getStringArray(R.array.app_slugs);

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.covered, labels.length));
        sub.setTextColor(ink);
        sub.setAlpha(0.72f);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        slp.bottomMargin = dp(18);
        root.addView(sub, slp);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        for (int i = 0; i < labels.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));

            ImageView iv = new ImageView(this);
            int id = getResources().getIdentifier("drawable/" + slugs[i], null, getPackageName());
            if (id != 0) {
                iv.setImageDrawable(getResources().getDrawable(id, getTheme()));
            }
            row.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));

            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextColor(ink);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(16);
            row.addView(tv, tlp);

            list.addView(row);
        }

        TextView hint = new TextView(this);
        hint.setText(R.string.hint);
        hint.setTextColor(ink);
        hint.setAlpha(0.55f);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(20);
        root.addView(hint, hlp);

        scroll.addView(root);
        setContentView(scroll);
    }
}
