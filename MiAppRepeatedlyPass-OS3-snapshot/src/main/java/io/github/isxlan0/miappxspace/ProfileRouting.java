package io.github.isxlan0.miappxspace;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.Binder;

import java.util.*;

final class ProfileRouting {
    /** Hook targets, keyed so java-patterns can disable an unreviewed body wholesale. */
    static final String CHECK_CONTROL="Lcom/miui/server/xspace/XSpaceManagerServiceImpl;->checkXSpaceControl(Landroid/content/Context;Landroid/content/pm/ActivityInfo;Landroid/content/Intent;ZIILjava/lang/String;ILcom/android/server/wm/SafeActivityOptions;)Landroid/content/Intent;";
    static final String RESOLVE_INTENT="Lcom/miui/server/xspace/XSpaceManagerServiceImpl;->resolveXSpaceIntent(Landroid/content/pm/ActivityInfo;Landroid/content/Intent;Lcom/android/server/wm/ActivityTaskSupervisor;Landroid/app/ProfilerInfo;Ljava/lang/String;IILjava/lang/String;II)Landroid/content/pm/ActivityInfo;";
    private static final CallingRelations relations=new CallingRelations();
    private static final ReturnRouteTokens returnTokens=new ReturnRouteTokens();
    static final String CACHED="android.intent.extra.xspace_cached_uid";
    static final String FORCE_ASK="io.github.isxlan0.miappxspace.force_ask";
    static final String RETURN_TOKEN="io.github.isxlan0.miappxspace.return_token";
    private static boolean clone(int user){return user==999||ProfileHook.extra(user);}
    static boolean crossUser(int from,int to){
        return (from==0||clone(from))&&(to==0||clone(to))&&(ProfileHook.extra(from)||ProfileHook.extra(to));
    }
    private static void prepare(Object manager,Intent intent,int caller)throws Exception{
        Class<?> compat=HookReflect.findClass("miui.securityspace.XSpaceIntentCompat",manager.getClass().getClassLoader());
        HookReflect.callStaticMethod(compat,"prepareToLeaveUser",intent,caller);
    }
    static boolean listed(Class<?> c,String field,String value)throws Exception{
        Object set=HookReflect.getStaticObjectField(c,field);return set instanceof Collection&&((Collection<?>)set).contains(value);
    }
    /** OS3 dropped XSpaceManagerServiceImpl.isHideApp(String). Reflecting into a missing
     *  method throws on every resolver call and poisons RuntimeHealth, which then refuses
     *  every later profile operation. Missing => "not hidden", never an exception. */
    private static java.lang.reflect.Method hiddenMethod;
    private static boolean hidden(Object manager,String pkg){
        try{
            java.lang.reflect.Method method=hiddenMethod;
            if(method==null){
                for(Class<?> type=manager.getClass();type!=null&&method==null;type=type.getSuperclass())
                    for(java.lang.reflect.Method candidate:type.getDeclaredMethods())
                        if(candidate.getName().equals("isHideApp")&&candidate.getParameterTypes().length==1
                                &&candidate.getParameterTypes()[0]==String.class){candidate.setAccessible(true);method=candidate;break;}
                if(method==null)return false;
                hiddenMethod=method;
            }
            return Boolean.TRUE.equals(method.invoke(manager,pkg));
        }catch(Throwable error){
            android.util.Log.w(ProfileHook.TAG,"isHideApp unavailable on this ROM; treating "+pkg+" as visible",error);
            return false;
        }
    }
    static void check(HookCallback.Param m)throws Throwable{
        Intent intent=(Intent)m.args[2];ActivityInfo info=(ActivityInfo)m.args[1];
        int target=(Integer)m.args[5],caller=RoutingIdentity.user((Integer)m.args[7]);String calling=(String)m.args[6];
        boolean targetExtra=ProfileHook.extra(target),callerExtra=ProfileHook.extra(caller);
        if(caller!=0&&caller!=999&&!callerExtra)return;
        if(intent==null)return;
        String pkg=info!=null?info.packageName:intent.getComponent()!=null?intent.getComponent().getPackageName():intent.getPackage();
        if(pkg==null||pkg.equals(calling)||!Boolean.TRUE.equals(Reflect.call(m.thisObject,"isPublicIntent",intent,calling,info))){if(targetExtra||callerExtra)m.setResult(intent);return;}
        long token=Binder.clearCallingIdentity();int[] ids;boolean sourceHasClone=false;
        try{
            if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
            if(ProfileBackend.ums==null)ProfileBackend.ums=ProfileBackend.service("user","android.os.IUserManager");
            ids=ProfileBackend.instances(pkg,CloneRegistry.read());
            if(caller==0&&calling!=null)for(int id:ProfileBackend.instances(calling,CloneRegistry.read()))if(clone(id))sourceHasClone=true;
        }finally{Binder.restoreCallingIdentity(token);}
        boolean hasClone=false;for(int id:ids)if(clone(id))hasClone=true;
        android.util.Log.i(ProfileHook.TAG,"check pkg="+pkg+" caller="+caller+" target="+target+" calling="+calling+" ids="+java.util.Arrays.toString(ids)+" clone="+hasClone+" src="+sourceHasClone);
        if(!hasClone&&!sourceHasClone&&!clone(caller)&&!clone(target))return;
        // ManagementRouting preserves the target UID when launching owner-only Settings.
        if(ManagementIntent.supported(intent)){m.setResult(intent);return;}
        if(intent.hasExtra("android.intent.extra.xspace_userid_selected")){
            intent.removeExtra("android.intent.extra.xspace_resolve_intent_again");
            try{Reflect.call(intent,"removeLaunchSecurityProtection");}catch(Throwable ignored){}
            prepare(m.thisObject,intent,caller);
            if(CloneSlots.contains(ids,target))relations.remember(calling,caller,pkg,target,android.os.SystemClock.elapsedRealtime());
            m.setResult(intent);
            return;
        }
        if((intent.getFlags()&1048576)!=0||Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_LAUNCHER)){
            if(targetExtra||callerExtra)m.setResult(intent);return;
        }
        Class<?> manager=m.thisObject.getClass();String action=intent.getAction();
        if((listed(manager,"sCrossUserCallingPackagesWhiteList",calling)&&!listed(manager,"sPublicActionList",action))||listed(manager,"sCrossUserAimPackagesWhiteList",pkg)){
            if(targetExtra||callerExtra)m.setResult(intent);return;
        }
        long now=android.os.SystemClock.elapsedRealtime();
        int cached=returnTokens.lookup(intent.getStringExtra(RETURN_TOKEN),calling,caller,pkg,now);
        if(cached==CallingRelations.NONE){
            intent.removeExtra(RETURN_TOKEN);
            cached=relations.take(calling,caller,pkg,now);
            if(cached>=0&&CloneSlots.contains(ids,cached))intent.putExtra(RETURN_TOKEN,returnTokens.issue(calling,caller,pkg,cached,now));
        }
        if(cached!=CallingRelations.NONE&&CloneSlots.contains(ids,cached)){
            prepare(m.thisObject,intent,caller);intent.putExtra(CACHED,cached);m.setResult(intent);return;
        }
        if(ids.length>1&&hasClone){
            boolean auth=intent.hasExtra("android.intent.extra.auth_to_call_xspace")&&Boolean.TRUE.equals(Reflect.call(m.thisObject,"checkCallXSpacePermission",calling));
            // Keep privileged OS launches and hidden-app policy; third-party SDKs
            // use the same resolver as every other app, regardless of brand or action.
            if(auth||hidden(m.thisObject,pkg)){m.setResult(intent);return;}
            Intent resolver=(Intent)Reflect.call(m.thisObject,"getResolverActivity",intent,pkg,(Integer)m.args[4],calling);
            resolver.putExtra("io.github.isxlan0.miappxspace.source_user",caller);
            resolver.putExtra(FORCE_ASK,cached==CallingRelations.AMBIGUOUS);
            resolver.putExtra("android.intent.extra.xspace_cached_uid",0);
            android.util.Log.i(ProfileHook.TAG,"Native resolver for "+pkg+" instances="+Arrays.toString(ids)+" from="+caller);
            m.setResult(resolver);return;
        }
        if(ids.length==1&&ids[0]==0){
            prepare(m.thisObject,intent,caller);
            relations.remember(calling,caller,pkg,0,android.os.SystemClock.elapsedRealtime());
            intent.putExtra(CACHED,0);m.setResult(intent);
        }else if(targetExtra||callerExtra)m.setResult(intent);
    }

    static void resolve(HookCallback.Param m)throws Throwable{
        Intent intent=(Intent)m.args[1];if(intent==null)return;
        int target=(Integer)m.args[6],caller=RoutingIdentity.user((Integer)m.args[8]);
        int cached=intent.getIntExtra(CACHED,CallingRelations.NONE);
        if(!ProfileHook.extra(target)&&!ProfileHook.extra(caller)&&!ProfileHook.extra(cached))return;
        if(cached==CallingRelations.NONE){m.setResult(m.args[0]);return;}
        if(cached!=0&&!clone(cached))return;
        // The ROM returns early for 997/998 before consuming the cached destination.
        // Invoke its existing resolver with the real destination; never pretend it is 999.
        int callingUid=Binder.getCallingUid();long token=Binder.clearCallingIdentity();
        try{
            intent.removeExtra(CACHED);
            Object info=Reflect.call(m.thisObject,"resolveActivity",intent,m.args[2],m.args[4],m.args[5],m.args[3],cached,callingUid,m.args[9]);
            m.setResult(info);
        }finally{Binder.restoreCallingIdentity(token);}
    }
}
