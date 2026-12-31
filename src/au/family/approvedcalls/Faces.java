package au.family.approvedcalls;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The picture shown for each person: initials, one of our own graphics, or a photo chosen by the parent. */
final class Faces {
    static final String INITIALS = "", PHOTO = "photo";
    private static final int SIDE = 720;
    /** Name -> drawing. The names are saved on the phone, so do not change them. */
    static final Map<String, Integer> GRAPHICS = new LinkedHashMap<>();
    static {
        GRAPHICS.put("Dog", R.drawable.pic_dog);
        GRAPHICS.put("Cat", R.drawable.pic_cat);
        GRAPHICS.put("Rabbit", R.drawable.pic_rabbit);
        GRAPHICS.put("Koala", R.drawable.pic_koala);
        GRAPHICS.put("Fox", R.drawable.pic_fox);
        GRAPHICS.put("Giraffe", R.drawable.pic_giraffe);
        GRAPHICS.put("Panda", R.drawable.pic_panda);
        GRAPHICS.put("Penguin", R.drawable.pic_penguin);
        GRAPHICS.put("Owl", R.drawable.pic_owl);
        GRAPHICS.put("Turtle", R.drawable.pic_turtle);
        GRAPHICS.put("Fish", R.drawable.pic_fish);
        GRAPHICS.put("Whale", R.drawable.pic_whale);
        GRAPHICS.put("Butterfly", R.drawable.pic_butterfly);
        GRAPHICS.put("Ladybird", R.drawable.pic_ladybird);
        GRAPHICS.put("Horse", R.drawable.pic_horse);
        GRAPHICS.put("Daisy", R.drawable.pic_daisy);
        GRAPHICS.put("Tulip", R.drawable.pic_tulip);
        GRAPHICS.put("Cactus", R.drawable.pic_cactus);
        GRAPHICS.put("Strawberry", R.drawable.pic_strawberry);
        GRAPHICS.put("Rainbow", R.drawable.pic_rainbow);
        GRAPHICS.put("Sun", R.drawable.pic_sun);
        GRAPHICS.put("Moon", R.drawable.pic_moon);
    }
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(); // one at a time, in order

    private Faces() {}

    /**
     * Saves the choice, and puts it on the phone's contact so that it shows on calls.
     * A contact that this app did not make is probably copied to a Google account, so it only gets graphics, never a photo.
     */
    static void choose(Context c, Store store, String number, String face) {
        store.setFace(number, face);
        long own = store.contactId(number);
        Context app = c.getApplicationContext();
        WORK.execute(() -> {
            try {
                if (own > 0) PhoneContacts.setPhoto(app, own, image(app, store, number, face));
                else PhoneContacts.lendPicture(app, store, number, face.equals(PHOTO) ? null : image(app, store, number, face));
            } catch (Exception | OutOfMemoryError e) {
                store.log("A picture could not be put on a contact: " + e.getClass().getSimpleName());
            }
        });
    }

    /** Runs off the main thread. Keeps a square copy inside this app. Returns null, or what went wrong. */
    static String savePhoto(Context c, Store store, String number, Uri photo) {
        try {
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), photo), (d, info, s) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int w = info.getSize().getWidth(), h = info.getSize().getHeight(), small = Math.min(w, h);
                if (small > SIDE) {
                    w = Math.max(SIDE, (int) ((long) w * SIDE / small));
                    h = Math.max(SIDE, (int) ((long) h * SIDE / small));
                    small = SIDE;
                    d.setTargetSize(w, h);
                }
                int x = (w - small) / 2, y = (h - small) / 2;
                d.setCrop(new Rect(x, y, x + small, y + small));
            });
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 90, o);
            String name = UUID.randomUUID() + ".jpg";
            Files.write(file(c, name).toPath(), o.toByteArray());
            String old = store.photo(number);
            store.setPhoto(number, name);
            if (old != null) file(c, old).delete();
            return null;
        } catch (Exception | OutOfMemoryError e) {
            return "This photo could not be used.";
        }
    }

    /** Returns null when there is no photo, or it cannot be shown. */
    static Bitmap photo(Context c, Store store, String number, int side) {
        String name = store.photo(number);
        if (name == null) return null;
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file(c, name)), (d, info, s) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int real = Math.min(info.getSize().getWidth(), side);
                d.setTargetSize(real, real);
            });
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    static void forget(Context c, Store store, String number) {
        String old = store.photo(number);
        choose(c, store, number, INITIALS); // also takes our picture off the contact
        store.setPhoto(number, null);
        if (old != null) file(c, old).delete();
    }

    /** The picture as a file for the contact, or null for initials. */
    private static byte[] image(Context c, Store store, String number, String face) throws IOException {
        if (face.equals(PHOTO)) {
            String name = store.photo(number);
            return name == null ? null : Files.readAllBytes(file(c, name).toPath());
        }
        Integer id = GRAPHICS.get(face);
        if (id == null) return null;
        Bitmap b = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        Drawable d = c.getDrawable(id);
        d.setBounds(0, 0, SIDE, SIDE);
        d.draw(new Canvas(b));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    private static File file(Context c, String name) {
        File dir = new File(c.getFilesDir(), "faces");
        dir.mkdirs();
        return new File(dir, name);
    }
}
