package au.family.approvedcalls;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Telephony.Sms;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;
import android.app.Dialog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The child's text screen: approved people, and one conversation at a time. */
public class TextsActivity extends Activity {
    private static final int PICK_PHOTO = 1;
    private final LruCache<String, Bitmap> photos = new LruCache<>(20);
    private boolean sendingPhoto;
    private Ui ui;
    private String open; // number of the open conversation, or null for the list
    private boolean choosing; // the page with the pictures for the open person
    private String draft = "";
    private EditText input;
    private LinearLayout messages;
    private ScrollView scroll;
    private long deletedAt = -10_000; // just after deleting, the page stays where it is
    private ContentObserver watcher;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        if (b != null) { open = b.getString("open"); draft = b.getString("draft", ""); choosing = b.getBoolean("choosing"); }
        else readIntent(getIntent());
    }
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        readIntent(i);
    }
    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("open", open);
        b.putBoolean("choosing", choosing);
        b.putString("draft", input == null ? draft : input.getText().toString());
    }

    private void readIntent(Intent i) {
        open = null;
        choosing = false;
        draft = "";
        input = null;
        Uri u = i == null ? null : i.getData();
        if (u == null) return;
        String key = Texts.key(numberIn(u));
        if (key.isEmpty()) return;
        open = key;
        String body = i.getStringExtra("sms_body");
        draft = body == null ? "" : body;
    }

    static String numberIn(Uri u) {
        String s = u.getSchemeSpecificPart();
        if (s == null) return "";
        int q = s.indexOf('?');
        return q >= 0 ? s.substring(0, q) : s;
    }

    @Override
    protected void onResume() {
        super.onResume();
        watcher = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean self) { if (open == null) show(); else if (!choosing) fillMessages(); }
        };
        getContentResolver().registerContentObserver(Sms.CONTENT_URI, true, watcher);
        getContentResolver().registerContentObserver(Pictures.CHANGED, true, watcher);
        show();
    }
    @Override
    protected void onPause() {
        super.onPause();
        getContentResolver().unregisterContentObserver(watcher);
        if (input != null) draft = input.getText().toString();
    }
    @Override
    public void onBackPressed() {
        if (open == null) { super.onBackPressed(); return; }
        if (choosing) { choosing = false; show(); return; }
        open = null;
        draft = "";
        show();
    }

    private void show() {
        input = null;
        try {
            if (open == null) showList(); else if (choosing) showChoices(); else showConversation();
        } catch (SecurityException e) {
            LinearLayout page = ui.column();
            page.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20));
            page.addView(ui.text("Texts is not the phone's SMS app yet. Ask your parent to finish the set-up.", 18, ui.ink, false));
            ui.setPage(page);
        }
    }

    private void showList() {
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(20));
        TextView title = ui.text("Texts", 32, ui.ink, true);
        title.setPadding(ui.dp(4), 0, 0, 0);
        page.addView(title);
        Store store = new Store(this);
        Set<String> all = new LinkedHashSet<>(store.numbers());
        Set<String> unread = Texts.unread(this);
        if (!store.isOn()) all.addAll(Texts.everyone(this));
        List<String> keys = new ArrayList<>(all);
        keys.sort(Comparator.comparing((String k) -> Texts.nameOf(this, k), String.CASE_INSENSITIVE_ORDER));
        if (keys.isEmpty()) page.addView(ui.text("Nobody is on the approved list yet.", 18, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 14));
        for (int i = 0; i < keys.size(); i += 2) {
            LinearLayout pair = ui.row();
            pair.setBaselineAligned(false);
            pair.addView(tile(keys.get(i), unread), new LinearLayout.LayoutParams(0, Ui.FILL, 1));
            // Every part of the row must be FILL high: one part with a fixed height sets the height of the whole row.
            pair.addView(new Space(this), new LinearLayout.LayoutParams(ui.dp(14), Ui.FILL));
            pair.addView(i + 1 < keys.size() ? tile(keys.get(i + 1), unread) : new Space(this), new LinearLayout.LayoutParams(0, Ui.FILL, 1));
            page.addView(pair, ui.size(Ui.FILL, Ui.WRAP, 14));
        }
        if (!store.isOn()) {
            EditText number = ui.field("Another number", InputType.TYPE_CLASS_PHONE, ui.card);
            page.addView(number, ui.size(Ui.FILL, Ui.WRAP, 20));
            page.addView(ui.button("Write to this number", true, v -> {
                String k = Texts.key(number.getText().toString());
                if (!k.isEmpty()) { open = k; draft = ""; show(); }
            }), ui.size(Ui.FILL, Ui.WRAP, 10));
        }
        ScrollView s = new ScrollView(this);
        s.addView(page);
        ui.setPage(s);
    }

    /** One person: a big circle, the name, and a mark when there is something new. */
    private View tile(String key, Set<String> unread) {
        String name = Texts.nameOf(this, key);
        boolean isNew = unread.contains(key);
        LinearLayout l = ui.column();
        l.setGravity(Gravity.CENTER);
        l.setPadding(ui.dp(10), ui.dp(22), ui.dp(10), ui.dp(18));
        l.addView(ui.face(key, name, 96));
        TextView t = ui.text(name, 20, ui.ink, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        l.addView(t, ui.size(Ui.FILL, Ui.WRAP, 12));
        FrameLayout f = new FrameLayout(this);
        GradientDrawable back = ui.round(ui.card, 26);
        if (isNew) back.setStroke(ui.dp(3), ui.main);
        f.setBackground(ui.tappable(back));
        f.addView(l, new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP, Gravity.CENTER));
        if (isNew) {
            TextView mark = ui.text("New", 14, Color.WHITE, true);
            mark.setBackground(ui.round(ui.main, 14));
            mark.setPadding(ui.dp(12), ui.dp(4), ui.dp(12), ui.dp(4));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.END);
            p.setMargins(0, ui.dp(10), ui.dp(10), 0);
            f.addView(mark, p);
        }
        f.setContentDescription(isNew ? name + ", new text" : name);
        f.setOnClickListener(v -> { open = key; draft = ""; show(); });
        return f;
    }

    private void showConversation() {
        LinearLayout page = ui.column();
        LinearLayout head = ui.row();
        head.setPadding(ui.dp(6), ui.dp(8), ui.dp(16), ui.dp(8));
        head.addView(ui.iconButton(R.drawable.ic_back, "Back", Color.TRANSPARENT, ui.ink, v -> onBackPressed()),
                new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        String name = Texts.nameOf(this, open);
        head.addView(new Store(this).numbers().contains(open) ? faceButton(name) : ui.face(open, name, 52));
        TextView title = ui.text(name, 23, ui.ink, true);
        title.setPadding(ui.dp(12), 0, 0, 0);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(title, ui.share());
        page.addView(head);

        boolean may = Texts.maySend(this, open);
        messages = ui.column();
        messages.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6));
        scroll = new ScrollView(this);
        scroll.addView(messages);
        page.addView(scroll, new LinearLayout.LayoutParams(Ui.FILL, 0, 1));
        if (may) {
            input = ui.field("Write a text", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, ui.card);
            input.setMaxLines(4);
            input.setText(draft);
            LinearLayout write = ui.row();
            write.setGravity(Gravity.BOTTOM);
            write.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));
            LinearLayout.LayoutParams round = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52));
            write.addView(ui.iconButton(R.drawable.ic_photo, "Send a photo", ui.card, ui.ink, v -> startActivityForResult(
                    new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICK_PHOTO)), round);
            LinearLayout.LayoutParams middle = ui.share();
            middle.setMargins(ui.dp(10), 0, ui.dp(10), 0);
            write.addView(input, middle);
            write.addView(ui.iconButton(R.drawable.ic_send, "Send", ui.main, Color.WHITE, v -> send()), round);
            page.addView(write);
        } else {
            TextView no = ui.text("This number is not on the approved list. Ask your parent.", 18, ui.ink, false);
            no.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(20));
            page.addView(no);
        }
        ui.setPage(page);
        fillMessages();
    }

    /** The circle at the top of a conversation, with a pencil: tap it to choose another picture. */
    private View faceButton(String name) {
        FrameLayout f = new FrameLayout(this);
        f.addView(ui.face(open, name, 52), new FrameLayout.LayoutParams(ui.dp(52), ui.dp(52), Gravity.START | Gravity.TOP));
        ImageView pencil = ui.icon(R.drawable.ic_edit, Color.WHITE);
        GradientDrawable back = ui.round(ui.main, 11);
        back.setStroke(ui.dp(2), getColor(R.color.back));
        pencil.setBackground(back);
        pencil.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
        f.addView(pencil, new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.END | Gravity.BOTTOM));
        f.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(58), ui.dp(56)));
        f.setContentDescription("Choose a picture for " + name);
        f.setOnClickListener(v -> {
            if (input != null) draft = input.getText().toString();
            choosing = true;
            show();
        });
        return f;
    }

    /** No PIN here: she chooses the pictures. Names and numbers can only be changed by the parent. */
    private void showChoices() {
        String name = Texts.nameOf(this, open);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(20));
        LinearLayout head = ui.row();
        head.addView(ui.iconButton(R.drawable.ic_back, "Back", Color.TRANSPARENT, ui.ink, v -> onBackPressed()),
                new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        head.addView(ui.text("Choose a picture", 23, ui.ink, true), ui.share());
        page.addView(head);
        LinearLayout.LayoutParams middle = ui.size(ui.dp(112), ui.dp(112), 8);
        middle.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(ui.face(open, name, 112), middle);
        TextView who = ui.text(name, 23, ui.ink, true);
        who.setGravity(Gravity.CENTER);
        page.addView(who, ui.size(Ui.FILL, Ui.WRAP, 10));
        LinearLayout card = ui.card();
        card.setPadding(ui.dp(10), ui.dp(14), ui.dp(10), ui.dp(14));
        ScrollView s = new ScrollView(this);
        card.addView(ui.faceChoices(open, name, () -> {
            int at = s.getScrollY();
            showChoices();
            if (getWindow().getDecorView().findViewWithTag("choices") instanceof ScrollView) {
                ScrollView now = getWindow().getDecorView().findViewWithTag("choices");
                now.post(() -> now.scrollTo(0, at));
            }
        }));
        page.addView(card, ui.size(Ui.FILL, Ui.WRAP, 14));
        s.setTag("choices");
        s.addView(page);
        ui.setPage(s);
    }

    private void fillMessages() {
        int at = scroll.getScrollY();
        messages.removeAllViews();
        if (!Texts.maySend(this, open)) return; // older texts with people who are not approved stay hidden
        String lastDay = "";
        for (Texts.Message m : Texts.conversation(this, open)) {
            boolean mine = m.type != Sms.MESSAGE_TYPE_INBOX;
            String day = DateUtils.isToday(m.date) ? "Today" : DateUtils.isToday(m.date + DateUtils.DAY_IN_MILLIS) ? "Yesterday"
                    : DateUtils.formatDateTime(this, m.date, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_ALL);
            if (!day.equals(lastDay)) line(day, ui.dim, Gravity.CENTER_HORIZONTAL, 12);
            lastDay = day;
            if (m.photo != null) addPhoto(m, mine);
            String words = m.body == null ? "" : m.body;
            if (!words.isEmpty() || m.photo == null) bubble(words, mine, m);
            boolean failed = m.type == Sms.MESSAGE_TYPE_FAILED;
            boolean waiting = m.type == Sms.MESSAGE_TYPE_OUTBOX || m.type == Sms.MESSAGE_TYPE_QUEUED;
            line(DateUtils.formatDateTime(this, m.date, DateUtils.FORMAT_SHOW_TIME) + (failed ? "  Not sent. Hold it to send again." : waiting ? "  Sending..." : ""),
                    failed ? ui.badText : ui.dim, mine ? Gravity.END : Gravity.START, 3);
        }
        Texts.markRead(this, open);
        boolean stay = SystemClock.elapsedRealtime() - deletedAt < 1500;
        scroll.post(() -> { if (stay) scroll.scrollTo(0, at); else scroll.fullScroll(View.FOCUS_DOWN); });
    }

    /** Holding a message: send it again if it was not sent, copy its words, or delete it.
     *  No PIN, but the parent's log shows that one was deleted. */
    private boolean hold(Texts.Message m) {
        String words = m.body == null ? "" : m.body;
        List<String> choices = new ArrayList<>();
        if (m.type == Sms.MESSAGE_TYPE_FAILED) choices.add("Send again");
        if (!words.isEmpty()) choices.add("Copy the words");
        if (choices.isEmpty()) { askDelete(m); return true; }
        choices.add("Delete");
        new AlertDialog.Builder(this).setItems(choices.toArray(new String[0]), (d, which) -> {
            String choice = choices.get(which);
            if (choice.equals("Send again")) sendAgain(m);
            else if (choice.equals("Delete")) askDelete(m);
            else getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Text", words));
        }).show();
        return true;
    }

    private void sendAgain(Texts.Message m) {
        String to = open;
        if (to == null) return;
        new Thread(() -> {
            String problem = m.picture ? Pictures.sendAgain(getApplicationContext(), to, m)
                    : Texts.sendAgain(getApplicationContext(), to, m);
            runOnUiThread(() -> {
                if (problem != null) Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void askDelete(Texts.Message m) {
        String from = open;
        new AlertDialog.Builder(this)
                .setMessage(m.photo != null ? "Delete this photo message? You cannot get it back." : "Delete this message? You cannot get it back.")
                .setPositiveButton("Delete", (d, w) -> {
                    deletedAt = SystemClock.elapsedRealtime();
                    if (from == null || !Texts.delete(this, from, m)) {
                        Toast.makeText(this, "This message could not be deleted.", Toast.LENGTH_LONG).show();
                    } else if (from.equals(open) && !choosing) fillMessages();
                })
                .setNegativeButton("Keep", null).show();
    }

    private void bubble(String words, boolean mine, Texts.Message m) {
        TextView t = ui.text(words, 18, mine ? Color.WHITE : ui.ink, false);
        float big = ui.dp(24), small = ui.dp(6);
        GradientDrawable back = ui.round(mine ? ui.main : ui.card, 24);
        back.setCornerRadii(new float[] {big, big, big, big, mine ? small : big, mine ? small : big, mine ? big : small, mine ? big : small});
        t.setBackground(back);
        t.setPadding(ui.dp(16), ui.dp(11), ui.dp(16), ui.dp(11));
        t.setMaxWidth(getResources().getDisplayMetrics().widthPixels * 3 / 4);
        t.setOnLongClickListener(v -> hold(m));
        LinearLayout.LayoutParams p = ui.size(Ui.WRAP, Ui.WRAP, 8);
        p.gravity = mine ? Gravity.END : Gravity.START;
        messages.addView(t, p);
    }

    private void line(String s, int colour, int side, int gapAbove) {
        LinearLayout.LayoutParams p = ui.size(Ui.WRAP, Ui.WRAP, gapAbove);
        p.gravity = side;
        TextView t = ui.text(s, 13, colour, false);
        t.setPadding(ui.dp(6), 0, ui.dp(6), ui.dp(4));
        messages.addView(t, p);
    }

    private void send() {
        String body = input.getText().toString();
        if (body.trim().isEmpty()) return;
        String problem = Texts.send(this, open, body);
        if (problem != null) { Toast.makeText(this, problem, Toast.LENGTH_LONG).show(); return; }
        input.setText("");
        draft = "";
    }

    private void addPhoto(Texts.Message m, boolean mine) {
        String file = m.photo;
        Bitmap b = photos.get(file);
        if (b == null) {
            b = Pictures.load(this, file, 700);
            if (b == null) { bubble("[This photo cannot be shown.]", mine, m); return; }
            photos.put(file, b);
        }
        ImageView v = new ImageView(this);
        v.setImageBitmap(b);
        v.setAdjustViewBounds(true);
        v.setBackground(ui.round(ui.card, 24));
        v.setClipToOutline(true); // round corners
        v.setContentDescription("Photo. Tap to make it bigger, hold for choices.");
        int width = getResources().getDisplayMetrics().widthPixels * 3 / 5;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, LayoutParams.WRAP_CONTENT);
        p.gravity = mine ? Gravity.END : Gravity.START;
        p.topMargin = ui.dp(8);
        messages.addView(v, p);
        v.setOnLongClickListener(x -> hold(m));
        v.setOnClickListener(x -> {
            Bitmap big = Pictures.load(this, file, 2000);
            if (big == null) return;
            Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            ImageView full = new ImageView(this);
            full.setImageBitmap(big);
            full.setOnClickListener(y -> d.dismiss());
            d.setContentView(full);
            d.show();
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_PHOTO || result != RESULT_OK || data == null || data.getData() == null || open == null || sendingPhoto) return;
        String to = open, words = draft;
        Uri photo = data.getData();
        draft = "";
        sendingPhoto = true;
        Toast.makeText(this, "Sending the photo...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String problem = Pictures.send(getApplicationContext(), to, photo, words);
            runOnUiThread(() -> {
                sendingPhoto = false;
                if (problem != null) Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
            });
        }).start();
    }
}
