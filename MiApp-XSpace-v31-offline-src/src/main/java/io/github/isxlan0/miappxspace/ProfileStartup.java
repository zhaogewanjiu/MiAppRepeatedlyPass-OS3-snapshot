package io.github.isxlan0.miappxspace;

import android.os.SystemClock;

/** Called under profile-control.lock. No automatic restarts or user switching. */
final class ProfileStartup {
    private static final long[] retryAfter=new long[1000];
    static boolean flag(Object service,String method,int id)throws Exception {
        Object value=Reflect.call(service,method,id);
        if(!(value instanceof Boolean))throw new IllegalStateException("无法确认分身状态");
        return (Boolean)value;
    }
    static boolean ready(Object users,int id)throws Exception {
        return flag(users,"isUserUnlocked",id)&&flag(users,"isUserVisible",id);
    }
    static void boot(Object am,Object users,int id)throws Exception {
        boolean complete="1".equals(Class.forName("android.os.SystemProperties").getMethod("get",String.class).invoke(null,"sys.boot_completed"));
        request(am,users,id,complete);
    }
    static synchronized void request(Object am,Object users,int id,boolean complete)throws Exception {
        if(id<CloneRegistry.MIN||id>999)throw new IllegalArgumentException("Invalid XSpace profile: "+id);
        if(!complete||!flag(users,"isUserUnlocked",0)||!flag(users,"isUserVisible",0))
            throw new IllegalStateException("请等待主空间启动并解锁");
        if(ready(users,id))return;
        if(flag(users,"isUserRunning",id)||Boolean.TRUE.equals(Reflect.call(am,"isUserRunning",id,1)))
            throw new IllegalStateException(flag(users,"isUserUnlocked",id)?"分身已解锁，暂不可见":"分身正在启动或仍锁定，未重复启动");
        long now=SystemClock.elapsedRealtime();
        if(now<retryAfter[id])throw new IllegalStateException("上次启动尚未就绪，请稍后重试");
        retryAfter[id]=now+60000;
        if(!Boolean.TRUE.equals(Reflect.call(am,"startProfile",id)))throw new IllegalStateException("系统拒绝启动分身 "+id);
        for(int i=0;i<30;i++){
            if(ready(users,id)){retryAfter[id]=0;return;}
            SystemClock.sleep(100);
        }
        throw new IllegalStateException("已提交一次启动请求，分身尚未解锁或不可见，请稍后再点");
    }
}
