package au.family.approvedcalls;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import au.family.approvedcalls.core.CallRules;
import au.family.approvedcalls.core.PhoneNumbers;
import au.family.approvedcalls.core.Pin;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Status for everyone. The list, the switch and the log are behind the PIN. */
public class MainActivity extends Activity {
    private static final int PICK_CONTACT = 1, PICK_PHOTO = 2;
    private enum Screen { HOME, ADD, LOG, PIN, PERSON, RESET_NUMBERS }
    private Screen screen = Screen.HOME; // only used after the PIN
    private enum Forgot { NO, CODE, NEW_PIN }
    private Forgot forgot = Forgot.NO; // only used before the PIN
    private String chosen; // number of the person whose page is open
    private Ui ui;
    private Store store;
    private ScrollView scroll;
    private LinearLayout page;
    private boolean parent;
    private boolean picking;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store = new Store(this);
        ui = new Ui(this);
        scroll = new ScrollView(this);
        page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(24));
        scroll.addView(page);
        ui.setPage(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!picking) lock(); // leaving the app locks it again
    }

    @Override
    public void onBackPressed() {
        if (parent && screen != Screen.HOME) go(Screen.HOME);
        else if (!parent && forgot != Forgot.NO) { forgot = Forgot.NO; show(); }
        else super.onBackPressed();
    }

    private void lock() { parent = false; screen = Screen.HOME; forgot = Forgot.NO; chosen = null; }

    private void go(Screen s) {
        screen = s;
        show();
        scroll.scrollTo(0, 0);
    }

    private void show() {
        page.removeAllViews();
        if (store.pinHash() == null) showFirstStart();
        else if (!parent && forgot == Forgot.CODE) showCode();
        else if (!parent && forgot == Forgot.NEW_PIN) showNewPin();
        else if (!parent) showLocked();
        else if (screen == Screen.PERSON && chosen != null) showPerson();
        else if (screen == Screen.RESET_NUMBERS) showResetNumbers();
        else if (screen == Screen.ADD) showAdd();
        else if (screen == Screen.LOG) showLog();
        else if (screen == Screen.PIN) showChangePin();
        else showParent();
    }

    /** The coloured card at the top. The switch is only on it after the PIN. */
    private void showStatus(boolean withSwitch) {
        String problem = problem();
        boolean on = store.isOn(), broken = on && problem != null;
        int ink = on ? Color.WHITE : ui.ink;
        LinearLayout card = ui.row();
        card.setBackground(ui.round(broken ? ui.bad : on ? ui.good : ui.card, 24));
        card.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));
        card.addView(ui.icon(R.drawable.ic_shield, ink), new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        LinearLayout words = ui.column();
        words.setPadding(ui.dp(14), 0, ui.dp(10), 0);
        words.addView(ui.text(broken ? "Limit is on, but NOT WORKING PROPERLY" : on ? "Limit is on" : "Limit is off", 21, ink, true));
        words.addView(ui.text(broken ? problem
                : on ? "Only approved people can call or text, or be called or texted. Emergency calls are not blocked."
                : "All calls and texts are allowed." + (problem == null ? "" : " Set-up is not finished: " + problem), 15, ink, false),
                ui.size(Ui.FILL, Ui.WRAP, 3));
        card.addView(words, ui.share());
        if (withSwitch) {
            Switch s = new Switch(this);
            s.setContentDescription("Limit calls and texts to approved people");
            s.setChecked(on);
            s.setThumbTintList(ColorStateList.valueOf(on ? Color.WHITE : ui.dim));
            s.setTrackTintList(ColorStateList.valueOf(on ? 0xFF14351F : ui.dim));
            s.setMinHeight(ui.dp(48));
            s.setOnCheckedChangeListener((v, now) -> { store.setOn(now); store.log(now ? "Switched ON" : "Switched OFF"); show(); });
            card.addView(s);
        }
        page.addView(card, ui.size(Ui.FILL, Ui.WRAP, 12));
    }

    private String problem() {
        RoleManager r = getSystemService(RoleManager.class);
        StringBuilder b = new StringBuilder();
        if (!r.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) b.append("incoming calls are not checked. ");
        if (!r.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)) b.append("outgoing calls are not checked. ");
        if (!r.isRoleHeld(RoleManager.ROLE_SMS)) b.append("texts are not checked. ");
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            b.append("callers in Contacts are not checked. ");
        return b.length() == 0 ? null : b.toString().trim();
    }

    private void showFirstStart() {
        title("Pickacall", false, false);
        choosePin("Parent: choose a PIN of 6 to 12 digits. Do not use the phone's own PIN.", () -> { parent = true; show(); });
    }

    private void showChangePin() {
        title("Change PIN", true, false);
        choosePin("Use 6 to 12 digits. Do not use the phone's own PIN.", () -> go(Screen.HOME));
    }

    private void choosePin(String help, Runnable done) {
        page.addView(ui.text(help, 17, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 12));
        EditText one = pinField("New PIN"), two = pinField("Same PIN again");
        button("Save PIN", true, v -> { if (savePin(one, two)) done.run(); });
    }

    private boolean savePin(EditText one, EditText two) {
        String a = one.getText().toString();
        if (!a.equals(two.getText().toString())) return say("The two PINs are different.");
        if (!Pin.isAcceptable(a)) return say("Use 6 to 12 digits, not all the same and not in a row.");
        try {
            store.setPinHash(Pin.create(a));
            store.clearWrongTries();
            say("PIN saved.");
            return true;
        } catch (Exception e) {
            return say("Could not save the PIN: " + e.getMessage());
        }
    }

    private void showLocked() {
        title("Pickacall", false, false);
        showStatus(false);
        page.addView(ui.text("The list and the settings are behind the parent PIN.", 17, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 24));
        EditText pin = pinField("Parent PIN");
        button("Open parent settings", true, v -> tryPin(pin));
        if (store.codeUsable()) button("Type the code from the text", false, v -> { forgot = Forgot.CODE; show(); });
        else button("Forgot PIN", false, v -> new AlertDialog.Builder(this)
                .setMessage("Send a code by text to both parent phones?")
                .setPositiveButton("Send", (d, w) -> {
                    String problem = PinReset.sendCode(this, store);
                    if (problem != null) { say(problem); return; }
                    forgot = Forgot.CODE;
                    show();
                })
                .setNegativeButton("Cancel", null).show());
    }

    private void showCode() {
        title("Forgot PIN", true, false);
        page.addView(ui.text("A code is on its way to both parent phones. It lasts 10 minutes. "
                + "You can close this page and come back.", 17, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 12));
        EditText code = field("Code from the text", InputType.TYPE_CLASS_NUMBER);
        button("Check the code", true, v -> {
            String problem = PinReset.check(store, code.getText().toString().trim());
            code.setText("");
            if (problem == null) forgot = Forgot.NEW_PIN;
            else say(problem);
            if (problem == null || !store.codeUsable()) {
                if (problem != null) forgot = Forgot.NO;
                show();
            }
        });
    }

    private void showNewPin() {
        title("New PIN", true, false);
        choosePin("The code is right. Choose a new PIN of 6 to 12 digits. Do not use the phone's own PIN.", () -> {
            PinReset.done(this, store);
            forgot = Forgot.NO;
            parent = true;
            show();
        });
    }

    private void showResetNumbers() {
        title("Forgot PIN numbers", true, false);
        page.addView(ui.text("If the PIN is forgotten, a code goes by text to both of these mobiles. "
                + "Do not use the number of this phone.", 17, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 12));
        List<String> now = store.resetNumbers();
        EditText one = field("First mobile", InputType.TYPE_CLASS_PHONE), two = field("Second mobile", InputType.TYPE_CLASS_PHONE);
        if (now.size() == 2) { one.setText(now.get(0)); two.setText(now.get(1)); }
        button("Save both numbers", true, v -> {
            String a = PhoneNumbers.normalise(one.getText().toString()), b = PhoneNumbers.normalise(two.getText().toString());
            if (!PhoneNumbers.isMobile(a) || !PhoneNumbers.isMobile(b)) { say("Type two Australian mobile numbers, such as 04..."); return; }
            if (a.equals(b)) { say("The two numbers are the same."); return; }
            store.setResetNumbers(a, b);
            store.clearCode();
            store.log("Forgot PIN numbers saved");
            say("Saved.");
            go(Screen.HOME);
        });
    }

    /** One person: choose a photo or one of the graphics. */
    private void showPerson() {
        String name = store.people().get(chosen);
        if (name == null) { go(Screen.HOME); return; }
        String number = chosen;
        title(name, true, false);
        LinearLayout.LayoutParams middle = ui.size(ui.dp(112), ui.dp(112), 8);
        middle.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(ui.face(number, name, 112), middle);
        TextView n = ui.text(number, 17, ui.dim, false);
        n.setGravity(Gravity.CENTER);
        page.addView(n, ui.size(Ui.FILL, Ui.WRAP, 8));
        button("Choose a photo", true, v -> {
            picking = true;
            try {
                startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICK_PHOTO);
            } catch (ActivityNotFoundException e) {
                picking = false;
                say("No app can choose a photo.");
            }
        });
        LinearLayout card = ui.card();
        card.setPadding(ui.dp(10), ui.dp(14), ui.dp(10), ui.dp(14));
        card.addView(ui.faceChoices(number, name, this::show));
        page.addView(card, ui.size(Ui.FILL, Ui.WRAP, 12));
        page.addView(ui.text("She can change the picture in Texts, without the PIN."
                + (store.contactId(number) > 0 ? "" : " On calls only the graphics show, not photos, because this person was already in Contacts."),
                15, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 12));
    }

    private void tryPin(EditText field) {
        long wait = Pin.waitLeft(store.wrongTries(), Store.now(), store.boot(), store.lastWrong(), store.lastWrongBoot());
        if (wait > 0) { say("Too many wrong tries. Wait " + (wait / 1000 + 1) + " seconds."); return; }
        String typed = field.getText().toString();
        field.setText("");
        store.addWrongTry(); // counted first, so closing the app cannot avoid it
        try {
            if (Pin.matches(typed, store.pinHash())) {
                store.clearWrongTries();
                parent = true;
                show();
            } else {
                store.log("Wrong parent PIN");
                say("Wrong PIN.");
            }
        } catch (Exception e) {
            say("Could not check the PIN: " + e.getMessage());
        }
    }

    private void showParent() {
        title("Pickacall", false, true);
        showStatus(true);

        Map<String, String> people = store.people();
        List<String> numbers = new ArrayList<>(people.keySet());
        numbers.sort(Comparator.comparing((String n) -> people.get(n), String.CASE_INSENSITIVE_ORDER));
        LinearLayout list = ui.card();
        LinearLayout top = ui.row();
        top.addView(ui.text("Approved people", 19, ui.ink, true), ui.share());
        top.addView(ui.text(String.valueOf(people.size()), 17, ui.dim, true));
        list.addView(top);
        for (String number : numbers) list.addView(person(number, people.get(number)), ui.size(Ui.FILL, Ui.WRAP, 10));
        if (numbers.isEmpty()) list.addView(ui.text("Nobody yet.", 17, ui.dim, false), ui.size(Ui.FILL, Ui.WRAP, 10));
        list.addView(ui.button("Add a person", true, v -> go(Screen.ADD)), ui.size(Ui.FILL, Ui.WRAP, 16));
        page.addView(list, ui.size(Ui.FILL, Ui.WRAP, 12));

        LinearLayout more = ui.card();
        more.setPadding(0, ui.dp(6), 0, ui.dp(6));
        more.addView(link("Blocked calls and texts", Screen.LOG));
        more.addView(link("Change PIN", Screen.PIN));
        more.addView(link(store.resetNumbers().isEmpty() ? "Forgot PIN numbers: not set" : "Forgot PIN numbers", Screen.RESET_NUMBERS));
        page.addView(more, ui.size(Ui.FILL, Ui.WRAP, 12));
    }

    private View person(String number, String name) {
        LinearLayout l = ui.row();
        l.setBackground(ui.tappable(ui.round(ui.card, 18)));
        l.setContentDescription(name + ", choose a picture");
        l.setOnClickListener(v -> { chosen = number; go(Screen.PERSON); });
        l.addView(ui.face(number, name, 46));
        LinearLayout words = ui.column();
        words.setPadding(ui.dp(14), 0, ui.dp(6), 0);
        words.addView(ui.text(name, 18, ui.ink, true));
        words.addView(ui.text(number, 15, ui.dim, false));
        l.addView(words, ui.share());
        l.addView(ui.iconButton(R.drawable.ic_bin, "Remove " + name, Color.TRANSPARENT, ui.dim, v -> new AlertDialog.Builder(this)
                .setMessage("Remove " + name + "?")
                .setPositiveButton("Remove", (d, w) -> {
                    store.remove(number);
                    Faces.forget(this, store, number);
                    PhoneContacts.remove(this, store, number);
                    show();
                })
                .setNegativeButton("Keep", null).show()), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        return l;
    }

    private View link(String label, Screen to) {
        LinearLayout l = ui.row();
        l.setPadding(ui.dp(18), ui.dp(14), ui.dp(16), ui.dp(14));
        l.setBackground(ui.tappable(ui.round(ui.card, 18)));
        l.addView(ui.text(label, 18, ui.ink, false), ui.share());
        l.addView(ui.icon(R.drawable.ic_next, ui.dim), new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        l.setOnClickListener(v -> go(to));
        return l;
    }

    private void showAdd() {
        title("Add a person", true, false);
        EditText name = field("Name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText number = field("Phone number, with area code", InputType.TYPE_CLASS_PHONE);
        button("Add this person", true, v -> add(name.getText().toString().trim(), number.getText().toString()));
        button("Choose from Contacts", false, v -> {
            picking = true;
            try {
                startActivityForResult(new Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), PICK_CONTACT);
            } catch (ActivityNotFoundException e) { // the Contacts app is blocked in Family Link
                picking = false;
                say("The Contacts app is blocked on this phone. Type the name and number instead.");
            }
        });
    }

    private void showLog() {
        title("Blocked calls and texts", true, false);
        LinearLayout card = ui.card();
        card.addView(ui.text(store.log().isEmpty() ? "Nothing yet." : store.log(), 15, ui.ink, false));
        page.addView(card, ui.size(Ui.FILL, Ui.WRAP, 12));
        button("Clear this log", false, v -> { store.clearLog(); show(); });
    }

    private void add(String name, String raw) {
        if (CallRules.isKnownEmergency(raw)) { say("Emergency numbers are always allowed."); return; }
        String n = PhoneNumbers.normalise(raw);
        if (n == null) { say("That number is not complete. Landlines need the area code, such as 02."); return; }
        String shown = name.isEmpty() ? "No name" : name;
        store.add(n, shown);
        String problem = PhoneContacts.add(this, store, n, shown);
        if (problem != null) say(problem);
        go(Screen.HOME);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        picking = false;
        if (request == PICK_PHOTO) {
            String number = chosen;
            if (result != RESULT_OK || data == null || data.getData() == null || !parent || number == null) return;
            Uri photo = data.getData();
            new Thread(() -> {
                String problem = Faces.savePhoto(getApplicationContext(), store, number, photo);
                runOnUiThread(() -> {
                    if (problem != null) say(problem);
                    else Faces.choose(this, store, number, Faces.PHOTO);
                    if (parent && screen == Screen.PERSON) show();
                });
            }).start();
            return;
        }
        if (request != PICK_CONTACT || result != RESULT_OK || data == null || data.getData() == null || !parent) return;
        try (Cursor c = getContentResolver().query(data.getData(),
                new String[] {Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null)) {
            if (c != null && c.moveToFirst()) add(String.valueOf(c.getString(0)), c.getString(1));
        } catch (Exception e) {
            say("Could not read that contact.");
        }
    }

    private void title(String s, boolean back, boolean withLock) {
        LinearLayout l = ui.row();
        l.setMinimumHeight(ui.dp(52));
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52));
        if (back) l.addView(ui.iconButton(R.drawable.ic_back, "Back", Color.TRANSPARENT, ui.ink, v -> onBackPressed()), small);
        TextView t = ui.text(s, back ? 24 : 27, ui.ink, true);
        t.setPadding(ui.dp(4), 0, 0, 0);
        l.addView(t, ui.share());
        if (withLock) l.addView(ui.iconButton(R.drawable.ic_lock, "Lock", Color.TRANSPARENT, ui.ink, v -> { lock(); show(); }), small);
        page.addView(l);
    }
    private EditText field(String hint, int type) {
        EditText e = ui.field(hint, type, ui.card);
        page.addView(e, ui.size(Ui.FILL, Ui.WRAP, 12));
        return e;
    }
    private EditText pinField(String hint) {
        return field(hint, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }
    private void button(String label, boolean strong, View.OnClickListener l) {
        page.addView(ui.button(label, strong, l), ui.size(Ui.FILL, Ui.WRAP, 12));
    }
    private boolean say(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        return false;
    }
}
