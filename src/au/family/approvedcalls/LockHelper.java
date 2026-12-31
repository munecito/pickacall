package au.family.approvedcalls;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;

/**
 * Not used by the app itself. Run from the laptop with rooted debugging (see lock.ps1 and unlock.ps1).
 * Stops the Contacts and SMS permissions being switched off and the app being uninstalled. Argument: 1 = lock, 0 = release.
 */
public final class LockHelper {
    private static final int FLAG_PERMISSION_POLICY_FIXED = 1 << 2;
    private static final String APP = "au.family.approvedcalls";
    private static final String[] PERMISSIONS = {"android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS", "android.permission.RECEIVE_SMS",
            "android.permission.READ_SMS", "android.permission.SEND_SMS", "android.permission.RECEIVE_WAP_PUSH",
            "android.permission.RECEIVE_MMS"};

    public static void main(String[] args) throws Exception {
        if (Process.myUid() != 0) { System.out.println("FAILED: rooted debugging is not active"); System.exit(1); }
        boolean lock = !"0".equals(args[0]);
        Looper.prepareMainLooper();

        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thread = at.getMethod("systemMain").invoke(null);
        PackageManager pm = ((Context) at.getMethod("getSystemContext").invoke(thread)).getPackageManager();
        UserHandle user = UserHandle.getUserHandleForUid(0);
        int locked = 0;
        for (String p : PERMISSIONS) {
            PackageManager.class.getMethod("updatePermissionFlags", String.class, String.class, int.class, int.class, UserHandle.class)
                    .invoke(pm, p, APP, FLAG_PERMISSION_POLICY_FIXED, lock ? FLAG_PERMISSION_POLICY_FIXED : 0, user);
            int flags = (Integer) PackageManager.class.getMethod("getPermissionFlags", String.class, String.class, UserHandle.class)
                    .invoke(pm, p, APP, user);
            boolean granted = pm.checkPermission(p, APP) == PackageManager.PERMISSION_GRANTED;
            if ((flags & FLAG_PERMISSION_POLICY_FIXED) != 0 && (granted || !lock)) locked++;
        }

        Object ipm = Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null);
        Class<?> type = Class.forName("android.content.pm.IPackageManager");
        type.getMethod("setBlockUninstallForUser", String.class, boolean.class, int.class).invoke(ipm, APP, lock, 0);
        boolean kept = (Boolean) type.getMethod("getBlockUninstallForUser", String.class, int.class).invoke(ipm, APP, 0);

        System.out.println("RESULT permissions=" + locked + "/" + PERMISSIONS.length + " uninstall=" + (kept ? "locked" : "open"));
        System.exit(locked == (lock ? PERMISSIONS.length : 0) && kept == lock ? 0 : 1);
    }
}
