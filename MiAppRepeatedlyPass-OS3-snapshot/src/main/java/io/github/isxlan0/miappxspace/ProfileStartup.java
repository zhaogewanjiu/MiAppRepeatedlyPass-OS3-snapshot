package io.github.isxlan0.miappxspace;

import android.os.SystemClock;

/** A background CLONE must also be visible on the owner's display to show activities. */
final class ProfileStartup {
    static void boot(Object activityManager,Object userManager,int id)throws Exception{
        if(id<CloneRegistry.MIN||id>999)throw new IllegalArgumentException("Invalid XSpace profile: "+id);
        // startProfile selects visible mode when the profile's parent is current.
        // The generic visible-background-user API is disabled on this tablet.
        boolean started=Boolean.TRUE.equals(Reflect.call(activityManager,"startProfile",id));
        if (!started) {
            throw new IllegalStateException("系统未能启动分身空间（用户 " + id + "）");
        }
        for (int i = 0; ; i++) {
            boolean unlocked = Boolean.TRUE.equals(Reflect.call(userManager, "isUserUnlocked", id));
            if (unlocked && Boolean.TRUE.equals(Reflect.call(userManager, "isUserVisible", id))) {
                return;
            }
            if (i == 100) {
                String state = unlocked ? "分身空间已解锁，但尚未在主屏可见" : "分身空间仍处于锁定状态";
                throw new IllegalStateException(state + "（用户 " + id + "）");
            }
            SystemClock.sleep(100);
        }
    }
}
