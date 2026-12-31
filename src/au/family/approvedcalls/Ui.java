package au.family.approvedcalls;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The look, shared by both screens. Colours for light and dark are in res/values and res/values-night. */
final class Ui {
    static final int FILL = LayoutParams.MATCH_PARENT, WRAP = LayoutParams.WRAP_CONTENT;
    // White letters are easy to read on all of these.
    private static final int[] PEOPLE = {0xFFC2447A, 0xFF3C67C9, 0xFF7B52C9, 0xFF1F7F86, 0xFFB5561A, 0xFF4B7F2C, 0xFF8A4B3C, 0xFF5A6478};
    private final Activity a;
    final int ink, dim, card, main, good, bad, badText;

    Ui(Activity a) {
        this.a = a;
        ink = a.getColor(R.color.ink);
        dim = a.getColor(R.color.dim);
        card = a.getColor(R.color.card);
        main = a.getColor(R.color.main);
        good = a.getColor(R.color.good);
        bad = a.getColor(R.color.bad);
        badText = a.getColor(R.color.bad_text);
    }

    int dp(float n) { return Math.round(n * a.getResources().getDisplayMetrics().density); }

    /** Puts a page on screen, clear of the status bar, the navigation bar and the keyboard. */
    void setPage(View page) {
        FrameLayout f = new FrameLayout(a);
        f.setFitsSystemWindows(true);
        f.addView(page, new FrameLayout.LayoutParams(FILL, FILL));
        a.setContentView(f);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    LinearLayout.LayoutParams size(int w, int h, int gapAbove) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(gapAbove);
        return p;
    }
    LinearLayout.LayoutParams share() { return new LinearLayout.LayoutParams(0, WRAP, 1); }

    TextView text(String s, float sp, int colour, boolean strong) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(colour);
        if (strong) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    GradientDrawable round(int colour, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(radius));
        return d;
    }
    Drawable tappable(Drawable d) { return new RippleDrawable(ColorStateList.valueOf(0x33808080), d, null); }

    LinearLayout card() {
        LinearLayout c = column();
        c.setBackground(round(card, 24));
        c.setPadding(dp(18), dp(14), dp(18), dp(14));
        return c;
    }

    Button button(String label, boolean strong, View.OnClickListener l) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setTextColor(strong ? Color.WHITE : ink);
        b.setBackground(tappable(round(strong ? main : card, 27)));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(54));
        b.setPadding(dp(18), dp(8), dp(18), dp(8));
        b.setOnClickListener(l);
        return b;
    }
    ImageButton iconButton(int icon, String says, int back, int colour, View.OnClickListener l) {
        ImageButton b = new ImageButton(a);
        b.setImageResource(icon);
        b.setImageTintList(ColorStateList.valueOf(colour));
        b.setContentDescription(says);
        b.setBackground(tappable(round(back, 26)));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setOnClickListener(l);
        return b;
    }
    ImageView icon(int icon, int colour) {
        ImageView v = new ImageView(a);
        v.setImageResource(icon);
        v.setImageTintList(ColorStateList.valueOf(colour));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    EditText field(String hint, int type, int back) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextSize(18);
        e.setTextColor(ink);
        e.setHintTextColor(dim);
        e.setBackground(round(back, 26));
        e.setMinHeight(dp(52));
        e.setPadding(dp(18), dp(10), dp(18), dp(10));
        return e;
    }

    /** The circle for a person, with what was chosen for them. */
    View face(String key, String name, int size) { return face(key, name, size, new Store(a).face(key)); }

    View face(String key, String name, int size, String choice) {
        Integer graphic = Faces.GRAPHICS.get(choice);
        Bitmap photo = choice.equals(Faces.PHOTO) ? Faces.photo(a, new Store(a), key, dp(size)) : null;
        if (graphic == null && photo == null) return initialsFace(key, name, size);
        ImageView v = new ImageView(a);
        if (photo != null) v.setImageBitmap(photo); else v.setImageResource(graphic);
        v.setScaleType(ImageView.ScaleType.FIT_XY); // both are square
        v.setBackground(round(card, size / 2f));
        v.setClipToOutline(true); // makes it a circle
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** All the circles to choose from, four to a row. Tapping one saves it and then runs after. */
    LinearLayout faceChoices(String key, String name, Runnable after) {
        Store store = new Store(a);
        List<String> all = new ArrayList<>();
        all.add(Faces.INITIALS);
        if (store.photo(key) != null) all.add(Faces.PHOTO);
        all.addAll(Faces.GRAPHICS.keySet());
        String now = store.face(key);
        LinearLayout rows = column();
        LinearLayout row = null;
        for (int i = 0; i < all.size() || i % 4 != 0; i++) {
            if (i % 4 == 0) {
                row = row();
                rows.addView(row, size(FILL, WRAP, i == 0 ? 0 : 6));
            }
            FrameLayout cell = new FrameLayout(a);
            row.addView(cell, new LinearLayout.LayoutParams(0, dp(72), 1));
            if (i >= all.size()) continue; // keeps the last row in line
            String choice = all.get(i);
            boolean chosen = choice.equals(now);
            FrameLayout ring = new FrameLayout(a);
            GradientDrawable back = round(Color.TRANSPARENT, 35);
            if (chosen) back.setStroke(dp(3), main);
            ring.setBackground(back);
            ring.addView(face(key, name, 60, choice), new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER));
            ring.setContentDescription((choice.equals(Faces.INITIALS) ? "Initials" : choice.equals(Faces.PHOTO) ? "Photo" : choice)
                    + (chosen ? ", chosen" : ""));
            ring.setOnClickListener(v -> { Faces.choose(a, store, key, choice); after.run(); });
            cell.addView(ring, new FrameLayout.LayoutParams(dp(70), dp(70), Gravity.CENTER));
        }
        return rows;
    }

    private TextView initialsFace(String key, String name, int size) {
        TextView t = text(initials(name), 18, Color.WHITE, true);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(size) * 0.38f); // stays inside the circle with large text
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(colourOf(a, key), size / 2f));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    static String initials(String name) {
        String[] w = name.trim().split("\\s+");
        String first = letter(w[0]), last = w.length > 1 ? letter(w[w.length - 1]) : "";
        return first.isEmpty() ? "#" : first + last;
    }
    private static String letter(String word) {
        if (word.isEmpty() || !Character.isLetter(word.codePointAt(0))) return "";
        return new String(Character.toChars(Character.toUpperCase(word.codePointAt(0))));
    }

    /** A person keeps the same colour, and two people only share one when there are more people than colours. */
    private static int colourOf(Context c, String key) {
        Set<Integer> used = new HashSet<>();
        for (String k : new Store(c).people().keySet()) {
            int i = Math.floorMod(k.hashCode(), PEOPLE.length);
            if (used.size() == PEOPLE.length) used.clear();
            while (!used.add(i)) i = (i + 1) % PEOPLE.length;
            if (k.equals(key)) return PEOPLE[i];
        }
        return PEOPLE[PEOPLE.length - 1];
    }
}
