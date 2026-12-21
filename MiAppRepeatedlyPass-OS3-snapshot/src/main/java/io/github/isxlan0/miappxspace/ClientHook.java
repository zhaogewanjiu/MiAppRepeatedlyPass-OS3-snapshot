package io.github.isxlan0.miappxspace;

import android.os.Bundle;
import android.os.SystemClock;
import android.os.UserHandle;

import java.util.HashMap;
import java.util.Map;

final class ClientHook {
    /** pkg -> expire time; isAppInXSpace() is on the list-scroll path. */
    private static final Map<String,long[]> CLONE_CACHE=new HashMap<>();
    private static final java.util.Set<Integer> SEEN_USERS=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> SEEN_TITLES=java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static boolean installedInClone(String pkg){
        long now=SystemClock.elapsedRealtime();
        long[] cached;
        synchronized(CLONE_CACHE){
            cached=CLONE_CACHE.get(pkg);
            if(cached!=null&&now<cached[0])return cached[1]==1;
        }
        boolean installed=false;
        try{
            Bundle result=ProfileRpc.call("instances",pkg,-1);
            int[] ids=result==null?null:result.getIntArray("ids");
            if(ids!=null)for(int id:ids)if(id==CloneSlots.SECOND||id==CloneSlots.THIRD){installed=true;break;}
        }catch(Throwable ignored){
            // Caller cannot reach the system endpoint (not SecurityCore, or Hooks
            // not ready). Treat as "unknown" and keep the stock answer.
        }
        synchronized(CLONE_CACHE){CLONE_CACHE.put(pkg,new long[]{now+2000,installed?1:0});}
        return installed;
    }

    static void install(PackageContext p)throws Throwable{
        Class<?> xspace=HookReflect.findClass("miui.securityspace.XSpaceUserHandle",p.classLoader);
        HookReflect.findAndHookMethod(xspace,"isXSpaceUserId",int.class,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){if(ProfileRpc.extra((Integer)m.args[0]))m.setResult(true);}
        });
        // Clone numbers identify instances; return plain icons without changing users.
        Class<?> pm=HookReflect.findClass("android.app.ApplicationPackageManager",p.classLoader);
        Hooks.hookAllMethods(pm,"getUserBadgedIcon",new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                if(m.args.length>1&&m.args[1] instanceof UserHandle){
                    int id=(Integer)Reflect.call(m.args[1],"getIdentifier");
                    if(id==999||ProfileRpc.extra(id))m.setResult(m.args[0]);
                }
            }
        });
        Class<?> factory=HookReflect.findClass("android.util.IconDrawableFactory",p.classLoader);
        Hooks.hookAllMethods(factory,"getBadgedIcon",new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                if(m.args.length!=3||!(m.args[1] instanceof android.content.pm.ApplicationInfo)||!(m.args[2] instanceof Integer))return;
                int id=(Integer)m.args[2];if(id!=999&&!ProfileRpc.extra(id))return;
                Object packageManager=HookReflect.getObjectField(m.thisObject,"mPm");
                Object icon=Reflect.call(packageManager,"loadUnbadgedItemIcon",m.args[0],m.args[1]);
                m.setResult(icon);
            }
        });
        Hooks.hookAllMethods(pm,"getUserBadgedLabel",new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                int id=(Integer)Reflect.call(m.args[1],"getIdentifier");
                if(id==999||ProfileRpc.extra(id))m.setResult(m.args[0]);
            }
        });
        try{
            Class<?> item=HookReflect.findClass("android.content.pm.PackageItemInfo",p.classLoader);
            Hooks.hookAllMethods(item,"loadLabel",new HookCallback(){
                @Override protected void afterHookedMethod(Param m)throws Throwable{
                    if(m.getResult()==null||!(m.thisObject instanceof android.content.pm.PackageItemInfo))return;
                    android.content.pm.PackageItemInfo info=(android.content.pm.PackageItemInfo)m.thisObject;
                    Object app=null;
                    try{app=HookReflect.getObjectField(info,"applicationInfo");}catch(Throwable ignored){}
                    Object holder=app!=null?app:info;
                    int uid;
                    try{uid=HookReflect.getIntField(holder,"uid");}catch(Throwable missing){return;}
                    if(uid<0)return;
                    int id=uid/100000;
                    if(id<996||id>999)return;
                    CharSequence base=(CharSequence)m.getResult();
                    String text=base==null?"":base.toString();
                    if(!text.isEmpty()&&Character.isDigit(text.charAt(text.length()-1)))return;
                    m.setResult(CloneSlots.label(base,id));
                    if(SEEN_USERS.add(id))Hooks.log(ProfileHook.TAG+": label override user="+id+" base="+base);
                }
            });
        }catch(Throwable error){Hooks.log(ProfileHook.TAG+": loadLabel hook skipped: "+error);}
        try{
            Class<?> apm=HookReflect.findClass("android.app.ApplicationPackageManager",p.classLoader);
            Hooks.hookAllMethods(apm,"getApplicationLabel",new HookCallback(){
                @Override protected void afterHookedMethod(Param m)throws Throwable{
                    if(m.getResult()==null||m.args.length!=1||!(m.args[0] instanceof android.content.pm.ApplicationInfo))return;
                    int uid;
                    try{uid=HookReflect.getIntField(m.args[0],"uid");}catch(Throwable missing){return;}
                    int id=uid/100000;
                    if(id<996||id>999)return;
                    CharSequence base=(CharSequence)m.getResult();
                    String text=base==null?"":base.toString();
                    if(!text.isEmpty()&&Character.isDigit(text.charAt(text.length()-1)))return;
                    m.setResult(CloneSlots.label(base,id));
                }
            });
        }catch(Throwable error){Hooks.log(ProfileHook.TAG+": applabel hook skipped: "+error);}
        if("com.miui.home".equals(p.packageName))try{
            Class<?> icon=HookReflect.findClass("com.miui.home.ItemIcon",p.classLoader);
            Hooks.hookAllMethods(icon,"setTitle",new HookCallback(){
                @Override protected void afterHookedMethod(Param m)throws Throwable{
                    if(m.args.length!=1||!(m.args[0] instanceof CharSequence))return;
                    String title=m.args[0].toString();
                    if(!SEEN_TITLES.add(title))return;
                    StackTraceElement[] st=new Throwable().getStackTrace();
                    StringBuilder sb=new StringBuilder("setTitle \"").append(title).append("\" <- ");
                    for(int i=1;i<Math.min(st.length,8);i++)sb.append(st[i].getClassName()).append('.').append(st[i].getMethodName()).append(" | ");
                    Hooks.log(ProfileHook.TAG+": "+sb);
                }
            });
        }catch(Throwable error){Hooks.log(ProfileHook.TAG+": setTitle probe skipped: "+error);}
        Hooks.log(ProfileHook.TAG+": client hooks ready "+p.packageName+"/"+p.processName);
    }
}