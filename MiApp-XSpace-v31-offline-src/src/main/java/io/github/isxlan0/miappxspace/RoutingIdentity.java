package io.github.isxlan0.miappxspace;

import java.lang.reflect.Method;

/** startActivityAsCaller retains the app UID separately from the system dialog's UID. */
final class RoutingIdentity {
    private static final ThreadLocal<Integer> user=new ThreadLocal<>();
    static int user(int fallback){Integer current=user.get();return current==null?fallback:current;}

    /** OS3 hooks Request.resolveActivity(Supervisor): the Request is thisObject, not args[0]. */
    private static Object requestOf(HookCallback.Param m){
        Object[] candidates={m.thisObject,m.args.length>0?m.args[0]:null,m.args.length>1?m.args[1]:null};
        for(Object candidate:candidates){
            if(candidate==null)continue;
            try{HookReflect.getIntField(candidate,"callingUid");return candidate;}
            catch(NoSuchFieldException ignored){ }catch(Throwable ignored){return null;}
        }
        return null;
    }

    static final HookCallback scope=new HookCallback(){
        @Override protected void beforeHookedMethod(Param m)throws Throwable{
            m.setObjectExtra("previous",user.get());
            try{
                Object request=requestOf(m);
                if(request==null){user.remove();return;}
                int uid=HookReflect.getIntField(request,"callingUid");
                if(uid<0)uid=HookReflect.getIntField(request,"realCallingUid");
                if(uid>=0)user.set(uid/100000);else user.remove();
            }catch(Throwable error){
                // Never let this optional refinement poison RuntimeHealth.
                user.remove();
                Hooks.log(ProfileHook.TAG+": identity scope skipped: "+error);
            }
        }
        @Override protected void afterHookedMethod(Param m){
            Integer previous=(Integer)m.getObjectExtra("previous");if(previous==null)user.remove();else user.set(previous);
        }
    };

    static void install(ClassLoader loader)throws Exception{
        Class<?> request=HookReflect.findClass("com.android.server.wm.ActivityStarter$Request",loader);
        Class<?> supervisor=HookReflect.findClass("com.android.server.wm.ActivityTaskSupervisor",loader);
        // OS4: ActivityStarterImpl.resolveXSpaceIntent(Request, Supervisor)
        // OS3: ActivityStarter$Request.resolveActivity(Supervisor)
        // OS3 alt: ActivityStarterImpl.resolveCheckIntent(Request)
        Object[][] candidates={
            {"resolveXSpaceIntent","com.android.server.wm.ActivityStarterImpl",new Class<?>[]{request,supervisor}},
            {"resolveActivity","com.android.server.wm.ActivityStarter$Request",new Class<?>[]{supervisor}},
            {"resolveCheckIntent","com.android.server.wm.ActivityStarterImpl",new Class<?>[]{request}},
        };
        for(Object[] entry:candidates){
            String name=(String)entry[0], ownerName=(String)entry[1];
            Class<?>[] parameters=(Class<?>[])entry[2];
            Class<?> owner;
            try{owner=HookReflect.findClass(ownerName,loader);}catch(ClassNotFoundException missing){continue;}
            try{
                Method method=HookReflect.findMethodExact(owner,name,parameters);
                Hooks.hookMethod(method,scope);
                Hooks.log(ProfileHook.TAG+": identity scope bound "+ownerName+"#"+name);
                return;
            }catch(NoSuchMethodException absent){
                Hooks.log(ProfileHook.TAG+": "+ownerName+"#"+name+" absent, trying next");
            }
        }
        Hooks.log(ProfileHook.TAG+": no identity scope entry point on this ROM; caller UID falls back to system");
    }
}