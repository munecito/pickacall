package au.family.approvedcalls;

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentUris;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.Photo;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.PhoneLookup;
import android.provider.ContactsContract.RawContacts;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;

/** Keeps the phone's Contacts in step with the approved list, so that names show in the Phone app. */
final class PhoneContacts {
    private PhoneContacts() {}

    /** Adds the person to Contacts unless the number is already there. Returns null, or what went wrong. */
    static String add(Context c, Store store, String number, String name) {
        try {
            Uri find = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            try (Cursor q = c.getContentResolver().query(find, new String[] {PhoneLookup._ID}, null, null, null)) {
                if (q != null && q.moveToFirst()) return null;
            }
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                    .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build());
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                    .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(StructuredName.DISPLAY_NAME, name).build());
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                    .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER, number).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build());
            ContentProviderResult[] r = c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            store.setContactId(number, ContentUris.parseId(r[0].uri));
            return null;
        } catch (Exception e) {
            return "Approved, but the name could not be saved in Contacts: " + e.getMessage();
        }
    }

    /** Sets the picture of a contact that this app made. Null takes it away. Runs off the main thread. */
    static void setPhoto(Context c, long rawContact, byte[] image) throws IOException {
        if (image == null) {
            c.getContentResolver().delete(Data.CONTENT_URI, Data.RAW_CONTACT_ID + "=? AND " + Data.MIMETYPE + "=?",
                    new String[] {String.valueOf(rawContact), Photo.CONTENT_ITEM_TYPE});
            return;
        }
        Uri to = Uri.withAppendedPath(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawContact),
                RawContacts.DisplayPhoto.CONTENT_DIRECTORY);
        try (AssetFileDescriptor f = c.getContentResolver().openAssetFileDescriptor(to, "rw")) {
            if (f == null) throw new IOException();
            try (OutputStream o = f.createOutputStream()) { o.write(image); }
        }
    }

    /**
     * Puts a graphic on a contact that was already on the phone, or takes it away again (null).
     * A picture that this app did not put there is never replaced or removed. Runs off the main thread.
     */
    static void lendPicture(Context c, Store store, String number, byte[] image) throws IOException {
        boolean ours = store.lent(number);
        if (image == null && !ours) return;
        long contact = first(c, Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), PhoneLookup.CONTACT_ID, null);
        if (contact <= 0) return;
        long raw = first(c, RawContacts.CONTENT_URI, RawContacts._ID,
                RawContacts.CONTACT_ID + "=" + contact + " AND " + RawContacts.DELETED + "=0");
        if (raw <= 0) return;
        if (!ours && first(c, Data.CONTENT_URI, Data._ID,
                Data.CONTACT_ID + "=" + contact + " AND " + Data.MIMETYPE + "='" + Photo.CONTENT_ITEM_TYPE + "'") > 0) {
            store.log("A contact already has another picture, so it was left as it is");
            return;
        }
        if (image != null) store.setLent(number, true); // noted first, so that it can always be taken away again
        try {
            setPhoto(c, raw, image);
            if (image == null) store.setLent(number, false);
        } catch (IOException | RuntimeException e) {
            if (!ours) store.setLent(number, false);
            throw e;
        }
    }

    private static long first(Context c, Uri from, String column, String where) {
        try (Cursor q = c.getContentResolver().query(from, new String[] {column}, where, null, null)) {
            return q != null && q.moveToFirst() ? q.getLong(0) : 0;
        }
    }

    /** Removes the contact only if this app made it. */
    static void remove(Context c, Store store, String number) {
        long id = store.contactId(number);
        if (id <= 0) return;
        try {
            c.getContentResolver().delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, id), null, null);
        } catch (Exception ignored) {
            // the approved list is what counts; a leftover name changes nothing
        }
        store.setContactId(number, 0);
    }
}
