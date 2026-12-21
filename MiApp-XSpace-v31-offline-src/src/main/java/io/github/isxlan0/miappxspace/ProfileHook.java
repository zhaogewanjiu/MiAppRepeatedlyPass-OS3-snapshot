package io.github.isxlan0.miappxspace;

import android.os.Binder;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import java.io.*;
import java.util.*;



/** Narrow extension of native CLONE profiles; no APK or PackageSetting rewrites. */
public final class ProfileHook extends io.github.libxposed.api.XposedModule {
    static final String TAG="MiAppXSpace";
    private static final ThreadLocal<Integer> requested=new ThreadLocal<>();
    private static volatile Properties cached=new Properties();
    private static volatile long checked;
    private String processName;
    private boolean systemServer;
    private final Set<String> loaded=new HashSet<>();
    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        Hooks.api=this; processName=param.getProcessName();systemServer=param.isSystemServer();
        RuntimeHealth.initialize(this,processName,param.isSystemServer());
    }
    @Override public void onSystemServerStarting(SystemServerStartingParam param) {
        load(new PackageContext("android",processName,param.getClassLoader(),null));
    }
    @Override public void onPackageReady(PackageReadyParam param) {
        if(!systemServer&&!"android".equals(param.getPackageName()))
            load(new PackageContext(param.getPackageName(),processName,param.getClassLoader(),param.getApplicationInfo()));
    }
    private synchronized void load(PackageContext p) {
        if(!RuntimeHealth.scoped(p.packageName)||!loaded.add(p.packageName))return;
        RuntimeHealth.begin(p.packageName);
        try {
            if("android".equals(p.packageName))RuntimeHealth.installEndpoint(p.classLoader);
            Hooks.begin();
            handleLoadPackage(p);
            RuntimeHealth.ready(Hooks.commit());
        }catch(Throwable error) {
            Hooks.rollback();
            RuntimeHealth.failure("加载/适配失败",error);
            Hooks.log(error);
        }
    }
    static void logEnvironment(PackageContext p){
        Hooks.log(TAG+": Runtime environment: module="+BuildConfig.VERSION_NAME+" ("+BuildConfig.VERSION_CODE+")"+
                "; libxposed API="+Hooks.api.getApiVersion()+"; package="+p.packageName+"; process="+p.processName);
        Hooks.log(TAG+": device="+Build.MANUFACTURER+" "+Build.MODEL+" ("+Build.DEVICE+")"+
                "; Android="+Build.VERSION.RELEASE+"; SDK="+Build.VERSION.SDK_INT+"; incremental="+Build.VERSION.INCREMENTAL);
        Hooks.log(TAG+": fingerprint="+Build.FINGERPRINT);
    }
    static void logRefusal(String stage,Throwable error){
        if(!(error instanceof Exception)){Hooks.log(stage+": "+error);return;}
        logRefusalException(stage,(Exception)error);
    }
    static void logRefusalException(String stage,Exception error){
        // A single giant exception line is truncated by Android's log buffer.
        for(String line:(stage+": "+error).split("\n"))Hooks.log(TAG+": "+line);
    }
    static boolean extra(int id){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return false;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-checked>500){
            try{cached=CloneRegistry.read();checked=now;}catch(IOException e){Log.e(TAG,"Registry unavailable",e);return false;}
        }
        return CloneRegistry.extra(id,cached)||(requested.get()!=null&&requested.get()==id);
    }
    /** Only the name this module itself writes may claim a reserved id. */
    private static int match(Object name){
        if(!(name instanceof String))return -1;
        for(int id=CloneRegistry.MIN;id<=CloneRegistry.MAX;id++)if(CloneRegistry.name(id).equals(name))return id;
        return -1;
    }
    /** UserManagerService.getUserInfo(int) gained a permission gate on OS3. */
    private static Object userInfo(Object service,int id)throws Exception{
        long token=Binder.clearCallingIdentity();
        try{return Reflect.call(service,"getUserInfo",id);}finally{Binder.restoreCallingIdentity(token);}
    }
    private void handleLoadPackage(PackageContext p)throws Throwable{
        if("android".equals(p.packageName)||"com.miui.home".equals(p.packageName)||"com.miui.securitycore".equals(p.packageName)||"com.miui.securitycenter".equals(p.packageName)||"com.android.systemui".equals(p.packageName)||"com.android.settings".equals(p.packageName))logEnvironment(p);
        // OS3 (SDK 35) has no native CLONE page. Java-layer hooks still install, so
        // never abort the whole process load on an unexpected SDK: an aborted load is
        // exactly what lets a later create-user request fall back to stock allocation.
        if(Build.VERSION.SDK_INT<35){
            throw new IllegalStateException("Unsupported Android SDK: "+Build.VERSION.SDK_INT+" (requires >=35)");
        }
        if(Build.VERSION.SDK_INT>37)Hooks.log(TAG+": Unreviewed SDK "+Build.VERSION.SDK_INT+"; installing the verified subset only");
        if(!"android".equals(p.packageName)){
            if("com.miui.home".equals(p.packageName)||"com.miui.securitycore".equals(p.packageName)||"com.miui.securitycenter".equals(p.packageName)||"com.android.systemui".equals(p.packageName)||"com.android.settings".equals(p.packageName)){
                // These optional UI adaptation sets are per-ROM signatures. On a
                // mismatched ROM they must degrade, never fail the whole process:
                // load() would rollback ClientHook too, losing XSpace recognition.
                if("com.miui.securitycore".equals(p.packageName))try{JavaBindings.prepare(p.appInfo,p.classLoader);}
                catch(Exception error){logRefusal("Java adaptation refused",error);}
                ClientHook.install(p);
                if("com.miui.securitycore".equals(p.packageName))try{SecurityUi.install(p.classLoader);}
                catch(Throwable error){logRefusal("XSpace UI adaptation refused",error);}
                if("com.miui.securitycenter".equals(p.packageName))try{ManagementHooks.install(p.appInfo,p.classLoader);}
                catch(Throwable error){logRefusal("App management adaptation refused",error);}
                if("com.android.settings".equals(p.packageName)){
                    try{NotificationHooks.install(p.classLoader);}catch(Throwable error){logRefusal("Notification adaptation refused",error);}
                    try{PermissionSettingsHooks.install(p.classLoader);}catch(Throwable error){logRefusal("Permission settings adaptation refused",error);}
                }
            }
            return;
        }
        // API 102 identifies this process through its lifecycle. LSPosed reports
        // its name as "system"; legacy process-name filters skip every hook here.
        if(!systemServer)throw new IllegalStateException("System hooks require the system-server lifecycle");
        final java.lang.reflect.Method creation;
        final Properties framework=new Properties();
        try{
            JavaPrepare.framework(new File("/system"),new File("/system_ext"),JavaPrepare.patterns(),framework);
            String descriptor=JavaPrepare.required(framework,"framework.binding."+JavaPrepare.CREATE_USER);
            creation=(java.lang.reflect.Method)JavaBindings.resolve("M:"+descriptor,p.classLoader);
            Hooks.log(TAG+": Verified user creation method: "+descriptor);
            // Written before any create-user request can arrive; ProfileControl refuses
            // to create a profile when this marker is missing.
            RuntimeHealth.verified("creation",descriptor);
        }
        catch(Exception error){logRefusal("Framework adaptation refused",error);throw error;}
        Class<?> ums=HookReflect.findClass("com.android.server.pm.UserManagerService",p.classLoader);
        Class<?> details=HookReflect.findClass("com.android.server.pm.UserTypeDetails",p.classLoader);
        Class<?> xspace=HookReflect.findClass("miui.securityspace.XSpaceUserHandle",p.classLoader);
        // The stock SecurityCore selector uses the first XSpace entry; preserve its 999 target.
        if(Hooks.hookAllMethods(ums,"getProfiles",new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||!(m.getResult() instanceof List))return;
                List<?> result=(List<?>)m.getResult();Object stock=null;
                for(Object user:result)if(user.getClass().getField("id").getInt(user)==999){stock=user;break;}
                if(stock==null)return;
                List<Object> ordered=new ArrayList<>(result);ordered.remove(stock);
                int at=0;if(!ordered.isEmpty()&&ordered.get(0).getClass().getField("id").getInt(ordered.get(0))==0)at=1;
                ordered.add(at,stock);m.setResult(ordered);
            }
        }).isEmpty())throw new IllegalStateException("Profile query method missing");
        HookCallback quota=new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(CloneRegistry.TYPE.equals(Reflect.call(m.thisObject,"getName"))){
                    // Existing legacy spaces remain usable without consuming the three new slots.
                    int legacy=0;Properties p=CloneRegistry.read();
                    for(int id=CloneRegistry.MIN;id<CloneRegistry.FLOOR;id++)if(CloneRegistry.extra(id,p)){
                        Object u=userInfo(HookReflect.getStaticObjectField(ums,"sInstance"),id);
                        if(u!=null&&CloneRegistry.TYPE.equals(u.getClass().getField("userType").get(u))&&Integer.valueOf(0).equals(u.getClass().getField("profileGroupId").get(u)))legacy++;
                    }
                    m.setResult(CloneRegistry.LIMIT+legacy);
                }
            }
        };
        if(Hooks.hookAllMethods(details,"getMaxAllowed",quota).isEmpty()||Hooks.hookAllMethods(details,"getMaxAllowedPerParent",quota).isEmpty())throw new IllegalStateException("CLONE quota methods missing");
        // Only a root request matching the protected registry may select a reserved ID.
        // Hook exactly the reviewed signature selected from this ROM, including trailing parameters.
        Hooks.hookMethod(creation,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                m.setObjectExtra("previous",requested.get());
                // Identify our own request by name first: foreign requests cost nothing.
                int target=match(m.args[0]);
                if(target<0)return;
                int uid=Binder.getCallingUid();
                if(uid!=0&&uid!=1000)throw new SecurityException("Untrusted creator uid "+uid+" for "+target);
                if(!CloneRegistry.TYPE.equals(m.args[1]))throw new SecurityException("Unexpected user type "+m.args[1]+" for "+target);
                if(!Integer.valueOf(0).equals(m.args[3]))throw new SecurityException("Module profiles must be parent-0: "+target);
                try{
                    int id=target;Properties registry=CloneRegistry.read();
                    if(!CloneSlots.allowed(id))throw new SecurityException("Only 998 and 997 may be created by this module");
                    if(!registry.containsKey("pending."+id)||!CloneRegistry.extra(id,registry))throw new SecurityException("No protected creation request for "+id);
                        Object existing=userInfo(m.thisObject,id);
                        if(existing!=null)throw new IllegalStateException("Requested ID already exists: "+id);
                        synchronized(HookReflect.getObjectField(m.thisObject,"mUsersLock")){
                            android.util.SparseBooleanArray removing=(android.util.SparseBooleanArray)HookReflect.getObjectField(m.thisObject,"mRemovingUserIds");
                            if(removing.get(id))throw new IllegalStateException("ID "+id+" is reserved after removal until reboot; use another ID or reboot before reusing it");
                        }
                        requested.set(id);m.args[2]=((Integer)m.args[2])|CloneRegistry.FLAG;
                        cached=registry;checked=android.os.SystemClock.elapsedRealtime();
                        Log.i(TAG,"Approved native CLONE creation id="+id);return;
                }catch(Throwable error){
                    // Xposed swallows callback exceptions; explicitly abort to prevent fallback ID allocation.
                    Log.e(TAG,"Refused module profile request "+target,error);m.setThrowable(error);
                }
            }
            @Override protected void afterHookedMethod(Param m){
                Integer previous=(Integer)m.getObjectExtra("previous"),approved=requested.get();
                try{
                    Object created=m.getResult();
                    if(approved!=null&&!m.hasThrowable()&&created!=null){
                        int actual=(Integer)created.getClass().getField("id").get(created);
                        if(actual!=approved.intValue()){
                            // 0x800000 silent fallback: the ROM ignored the approved id.
                            Log.e(TAG,"Refused fallback allocation actual="+actual+" approved="+approved);
                            m.setThrowable(new IllegalStateException("ID allocation fell back to "+actual+" (approved "+approved+")"));
                        }
                    }
                }catch(Throwable error){Log.e(TAG,"Post-create verification failed",error);m.setThrowable(error);}
                finally{if(previous==null)requested.remove();else requested.set(previous);}
            }
        });
        HookReflect.findAndHookMethod(xspace,"checkAndGetXSpaceUserId",int.class,int.class,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m){
                Integer id=requested.get();if(id!=null&&(((Integer)m.args[0])&CloneRegistry.FLAG)!=0)m.setResult(id);
            }
        });
        HookReflect.findAndHookMethod(xspace,"isXSpaceUserId",int.class,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){if(extra((Integer)m.args[0]))m.setResult(true);}
        });
        HookReflect.findAndHookMethod(xspace,"canCrossUser",int.class,int.class,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                int from=(Integer)m.args[0],to=(Integer)m.args[1];
                if(ProfileRouting.crossUser(from,to))m.setResult(true);
            }
        });
        Class<?> manager=HookReflect.findClass("com.miui.server.xspace.XSpaceManagerServiceImpl",p.classLoader);
        HookReflect.findMethodExact(manager,"resolveActivity",android.content.Intent.class,
            HookReflect.findClass("com.android.server.wm.ActivityTaskSupervisor",p.classLoader),String.class,int.class,
            HookReflect.findClass("android.app.ProfilerInfo",p.classLoader),int.class,int.class,int.class);
        ProfileBackend.install(p.classLoader);
        DisplayHooks.install(p.classLoader,framework);
        ManagementRouting.install(p.classLoader);
        RoutingIdentity.install(p.classLoader);
        // Extend the existing MIUI resolver using actual installed native instances.
        if(!JavaPrepare.disabled(framework,ProfileRouting.CHECK_CONTROL)&&Hooks.hookAllMethods(manager,"checkXSpaceControl",new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                ProfileRouting.check(m);
            }
        }).isEmpty())throw new IllegalStateException("XSpace launch control missing");
        if(!JavaPrepare.disabled(framework,ProfileRouting.RESOLVE_INTENT)&&Hooks.hookAllMethods(manager,"resolveXSpaceIntent",new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                ProfileRouting.resolve(m);
            }
        }).isEmpty())throw new IllegalStateException("XSpace intent resolver missing");
        Hooks.hookAllMethods(manager,"getUserTypeCount",new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                int count=(Integer)m.getResult();for(int id:(int[])m.args[0])if(extra(id))count--;m.setResult(count);
            }
        });
        try {
            HookReflect.findAndHookMethod("com.android.server.am.UserController",p.classLoader,
                "setInitialConfig",boolean.class,int.class,boolean.class,int.class,new HookCallback(){
                    @Override protected void beforeHookedMethod(Param m) {
                        if(!Integer.valueOf(3).equals(m.args[1]) || Build.VERSION.SDK_INT!=35
                            || !"OS3.0.8.0.VMNCNXM".equals(Build.VERSION.INCREMENTAL))return;
                        if(new File(Registry.DIR,"stock-user-limit").exists())return;
                        m.args[1]=4;
                        Hooks.log(TAG+": Running user limit 3 -> 4 for XSpace");
                    }
                });
        }catch(Exception error){logRefusal("Running user limit hook unavailable",error);}
        Hooks.log(TAG+": native CLONE hooks ready pid="+Process.myPid());
    }
}
