package io.github.isxlan0.miappxspace;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;


/** Extends the ROM's existing SecurityCore screens and MIUI resolver dialog. */
final class SecurityUi {
    static final String SETTING="com.miui.xspace.ui.activity.XSpaceSettingActivity";
    static void install(ClassLoader loader)throws Throwable{
        // The stock service must never adopt an extra CLONE when 999 is absent.
                try{
    Hooks.hookMethod(JavaBindings.method("stock.user"),new HookCallback(){
                @Override protected void beforeHookedMethod(Param m)throws Throwable{
                    if(m.args.length==1&&m.args[0] instanceof UserManager)m.setResult(Reflect.call(m.args[0],"getUserInfo",999));
                }
            });
        }catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias stock.user: "+ignored.getMessage());}

                try{AccountResetUi.install(loader);}catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias AccountResetUi.install: "+ignored.getMessage());}

                try{
    Hooks.hookMethod(JavaBindings.method("stock.change"),new HookCallback(){
                @Override protected void beforeHookedMethod(Param m)throws Throwable{
                    if(m.args.length!=3||!(m.args[1] instanceof String)||!(m.args[2] instanceof Boolean))return;
                    String pkg=(String)m.args[1];boolean enable=(Boolean)m.args[2];
                    int[] ids=ProfileRpc.call("instances",pkg,-1).getIntArray("ids");
                    if(enable&&!CloneSlots.contains(ids,999)){
                        try{CloneSlots.requireCreate(ids,999);}catch(Exception e){m.setThrowable(e);}
                    }else if(!enable){
                        for(int id:ids)if(id!=0&&id!=999){m.setThrowable(new IllegalStateException("请先删除其余分身，再删除系统分身。"));break;}
                    }
                }
            });
        }catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias stock.change: "+ignored.getMessage());}

                try{
    Hooks.hookMethod(JavaBindings.method("ui.bind"),new HookCallback(){
                @Override protected void afterHookedMethod(Param m)throws Throwable{
                    if(m.args.length!=2||!(m.args[1] instanceof Integer))return;
                    List<?> data=(List<?>)JavaBindings.get("ui.data",m.thisObject);
                    int position=(Integer)m.args[1];if(position<0||position>=data.size())return;
                    Object item=data.get(position);String pkg=(String)JavaBindings.get("ui.package",item);
                    if(pkg==null||!Registry.PACKAGE.matcher(pkg).matches())return;
                    View row=(View)JavaBindings.get("ui.row",m.args[0]);Context context=row.getContext();
                    CharSequence label=(CharSequence)JavaBindings.get("ui.label",item);
                    row.setOnClickListener(v->NativePages.open(context,pkg,-1));
                    TextView title=(TextView)row.findViewById(JavaBindings.resource("id/title"));
                    if(title!=null){title.setText(label);title.setContentDescription(label+"，点击管理分身");}
                    View toggle=row.findViewById(JavaBindings.resource("id/sliding_button"));
                    if(toggle!=null){toggle.setVisibility(View.GONE);toggle.setEnabled(false);toggle.setClickable(false);}
                    TextView summary=(TextView)row.findViewById(JavaBindings.resource("id/enable"));
                    if(summary!=null){summary.setText("管理分身");summary.setVisibility(View.VISIBLE);}
                }
            });
        }catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias ui.bind: "+ignored.getMessage());}

                try{NativePages.install(loader);}catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias NativePages.install: "+ignored.getMessage());}

                try{
    Hooks.hookMethod(JavaBindings.method("ui.resolve"),new HookCallback(){
                @Override protected void beforeHookedMethod(Param m)throws Throwable{
                    Intent outer=(Intent)JavaBindings.get("resolver.outer",m.thisObject);
                    String pkg=outer.getStringExtra("android.intent.extra.xspace_resolver_activity_aim_package");
                    if(pkg==null)return;
                    android.util.Log.i(ProfileHook.TAG,"ui.resolve enter pkg="+pkg);
                    int[] ids=null;
                    try{ids=ProfileRpc.call("instances",pkg,-1).getIntArray("ids");}
                    catch(Throwable t){android.util.Log.w(ProfileHook.TAG,"instances rpc failed: "+t);}
                    if(ids==null||ids.length<2)ids=instancesDirect(pkg);
                    android.util.Log.i(ProfileHook.TAG,"ui.resolve ids="+java.util.Arrays.toString(ids));
                    if(ids==null||ids.length<2)return;
                    chooser(m.thisObject,outer,pkg,ids);m.setResult(null);
                }
            });
        }catch(Throwable ignored){Hooks.log(ProfileHook.TAG+": skipped alias ui.resolve: "+ignored.getMessage());}

    }
    static int dp(Context c,int n){return (int)(n*c.getResources().getDisplayMetrics().density+.5f);}
    static String name(int id){return CloneSlots.description(id);}
    static void message(Context c,Throwable e){Toast.makeText(c,e.getMessage(),Toast.LENGTH_LONG).show();}
    interface Work{void run()throws Exception;}
    static boolean valid(Context c){
        Context current=c;for(int i=0;i<8;i++){
            if(current instanceof Activity)return !((Activity)current).isFinishing()&&!((Activity)current).isDestroyed();
            if(!(current instanceof ContextWrapper))break;current=((ContextWrapper)current).getBaseContext();
        }
        return true;
    }
    static void async(Context c,String text,Work work,Runnable after){
        Toast.makeText(c,text,Toast.LENGTH_SHORT).show();
        new Thread(()->{
            Throwable error=null;try{work.run();}catch(Throwable e){error=e;}
            Throwable failure=error;new Handler(Looper.getMainLooper()).post(()->{
                if(!valid(c))return;
                if(failure!=null)message(c,failure);else after.run();
            });
        },"XSpace-management").start();
    }
    static void start(Context c,String pkg,int id){
        async(c,"正在启动分身…",()->{ProfileRpc.call("start",pkg,id);},()->{
            try{
                Intent launch=c.getPackageManager().getLaunchIntentForPackage(pkg);
                if(launch==null)throw new IllegalStateException("应用没有启动入口");
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);launch.putExtra("android.intent.extra.xspace_userid_selected",true);
                launch.putExtra("android.intent.extra.picked_user_id",id);
                Reflect.call(c,"startActivityAsUser",launch,HookReflect.newInstance(UserHandle.class,id));
            }catch(Exception e){message(c,e);}
        });
    }
    static int[] instancesDirect(String pkg){
        java.util.ArrayList<Integer> list=new java.util.ArrayList<>();
        try{
            java.lang.reflect.Method get=Class.forName("android.os.ServiceManager").getMethod("getService",String.class);
            Object umStub=Class.forName("android.os.IUserManager$Stub").getMethod("asInterface",android.os.IBinder.class).invoke(null,get.invoke(null,"user"));
            Object pmStub=Class.forName("android.content.pm.IPackageManager$Stub").getMethod("asInterface",android.os.IBinder.class).invoke(null,get.invoke(null,"package"));
            long token=android.os.Binder.clearCallingIdentity();
            try{
                for(int id:new int[]{0,999,998,997,996}){
                    try{
                        if(id!=0&&Reflect.call(umStub,"getUserInfo",id)==null)continue;
                        if(Reflect.call(pmStub,"getApplicationInfo",pkg,0L,id)!=null)list.add(id);
                    }catch(Throwable ignored){}
                }
            }finally{android.os.Binder.restoreCallingIdentity(token);}
        }catch(Throwable error){android.util.Log.w(ProfileHook.TAG,"instancesDirect failed: "+error);}
        if(!list.contains(0))list.add(0);
        int[] out=new int[list.size()];for(int i=0;i<out.length;i++)out[i]=list.get(i);
        return out;
    }
    static void chooser(Object runner,Intent outer,String pkg,int[] ids)throws Exception{
        try{
        Activity activity=(Activity)JavaBindings.get("resolver.activity",runner);Context context=activity;
        Intent original=outer.getParcelableExtra("android.intent.extra.xspace_resolver_activity_original_intent");
        if(original==null)throw new IllegalArgumentException("Missing original Intent");
        JavaBindings.set("resolver.original",runner,original);JavaBindings.set("resolver.package",runner,pkg);
        String key=original.getComponent()==null?pkg:original.getComponent().getClassName();
        String calling=original.getStringExtra("miui.intent.extra.xspace_resolver_activity_calling_package");
        if("com.miui.voiceassist".equals(calling)||"com.google.android.googlequicksearchbox".equals(calling))key=calling+"-"+pkg;
        final String savedKey=pkg+"|"+key;
        SharedPreferences prefs=context.getSharedPreferences("miapp_xspace_defaults",0);
        Class<?> settings=HookReflect.findClass("android.provider.MiuiSettings$XSpace",context.getClassLoader());
        int ask=(Integer)HookReflect.callStaticMethod(settings,"getAskType",context,key);
        int saved=outer.getBooleanExtra(ProfileRouting.FORCE_ASK,false)?ResolverDefaults.ASK:
            ResolverDefaults.selected(prefs.getAll(),pkg,key,ask,ids);
        for(int id:ids)if(id==saved){
            boolean ready=id==0;
            if(!ready)try{ready=ProfileStartup.ready(ProfileBackend.service("user","android.os.IUserManager"),id);}catch(Exception ignored){}
            if(ready){launch(runner,original,outer,id);return;}
        }
        final java.util.concurrent.atomic.AtomicBoolean selecting=new java.util.concurrent.atomic.AtomicBoolean();
        Object builder=JavaBindings.get("resolver.builder",runner);
        JavaBindings.call("dialog.cancelable",builder,false);JavaBindings.call("dialog.icon",builder);JavaBindings.call("dialog.title",builder,"选择应用");
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(context,16),0,dp(context,16),0);
        CheckBox remember=new CheckBox(context);remember.setText("记住本次选择");
        LinearLayout list=new LinearLayout(context);list.setOrientation(LinearLayout.VERTICAL);
        android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();
        boolean landscape=metrics.widthPixels>metrics.heightPixels;
        boolean night=(context.getResources().getConfiguration().uiMode & 0x30)==0x20;
        int columns=ids.length==1?1:2, rows=(ids.length+columns-1)/columns;
        int gap=dp(context,8), iconSize=dp(context,30);
        int rowHeight=dp(context,landscape?48:56);
        int contentHeight=rows*rowHeight+(rows-1)*gap;
        int maxList=Math.max(rowHeight,metrics.heightPixels-dp(context,landscape?230:260));
        int listHeight=Math.min(contentHeight,maxList);
        LinearLayout line=null;
        int index=0;
        remember.setTextSize(14);remember.setMinHeight(dp(context,40));
        remember.setTextColor(night?0xffc5c9d1:0xff525866);
        CharSequence label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg,0));
        for(int id:ids){
            if(index%columns==0){
                line=new LinearLayout(context);line.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,rowHeight);
                if(index>0)params.topMargin=gap;
                list.addView(line,params);
            }
            LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context,10),0,dp(context,8),0);row.setFocusable(true);
            android.graphics.drawable.GradientDrawable tile=new android.graphics.drawable.GradientDrawable();
            tile.setCornerRadius(dp(context,14));tile.setColor(night?0xff30333b:0xfff1f4f9);
            row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x404078ef),tile,null));
            ImageView image=new ImageView(context);
            android.graphics.drawable.Drawable fresh=context.getPackageManager().getApplicationIcon(pkg);
            image.setImageDrawable(id==0?fresh:context.getPackageManager().getUserBadgedIcon(fresh,(UserHandle)HookReflect.newInstance(UserHandle.class,id)));
            row.addView(image,new LinearLayout.LayoutParams(iconSize,iconSize));
            TextView text=new TextView(context);text.setText(CloneSlots.label(label,id));
            text.setTextSize(16);text.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
            text.setTextColor(night?0xfff4f6ff:0xff202833);text.setSingleLine(true);
            text.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);text.setPadding(dp(context,8),0,0,0);
            row.addView(text,new LinearLayout.LayoutParams(0,-2,1f));
            row.setContentDescription(label+"，"+name(id));row.setOnClickListener(v->{
                if(!selecting.compareAndSet(false,true))return;
                final boolean save=remember.isChecked();
                Runnable route=()->{
                    try{
                        launch(runner,original,outer,id);
                        if(save)prefs.edit().putInt(savedKey,id).apply();
                    }catch(Exception error){selecting.set(false);message(context,error);}
                };
                if(id==0){route.run();return;}
                new Thread(()->{
                    try{ProfileRpc.call("start",pkg,id);}
                    catch(Throwable error){activity.runOnUiThread(()->{
                        selecting.set(false);if(valid(context))message(context,error);
                    });return;}
                    activity.runOnUiThread(()->{if(valid(context))route.run();});
                },"XSpace-selection").start();
            });
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-1,1f);
            if(index%columns!=0)cell.leftMargin=gap;
            line.addView(row,cell);index++;
        }
        if(listHeight==contentHeight)content.addView(list,new LinearLayout.LayoutParams(-1,contentHeight));
        else {
            ScrollView scroll=new ScrollView(context);
            scroll.setScrollbarFadingEnabled(false);scroll.addView(list,new FrameLayout.LayoutParams(-1,contentHeight));
            content.addView(scroll,new LinearLayout.LayoutParams(-1,listHeight));
        }
        content.addView(remember,new LinearLayout.LayoutParams(-1,-2));
        android.util.Log.i(ProfileHook.TAG,"chooser v29 items="+ids.length+" rows="+rows+" height="+listHeight);
        JavaBindings.call("dialog.view",builder,content);
        JavaBindings.call("dialog.cancel",builder,android.R.string.cancel,(DialogInterface.OnClickListener)(d,n)->activity.finish());
        android.util.Log.i(ProfileHook.TAG,"chooser shown ok items="+ids.length);
        }catch(Throwable error){android.util.Log.e(ProfileHook.TAG,"chooser failed: "+error,error);throw error;}
    }
    static void launch(Object runner,Intent original,Intent outer,int id)throws Exception{
        Class<?> compat=HookReflect.findClass("miui.securityspace.XSpaceIntentCompat",runner.getClass().getClassLoader());
        HookReflect.callStaticMethod(compat,"prepareToLeaveUser",original,outer.getIntExtra("io.github.isxlan0.miappxspace.source_user",0));
        original.putExtra("android.intent.extra.xspace_userid_selected",true);
        original.putExtra("android.intent.extra.picked_user_id",id);
        android.util.Log.i(ProfileHook.TAG,"Selected package="+original.getComponent()+" actualUser="+id+" displayNumber="+(id==0?1:1001-id));
        JavaBindings.call("ui.launch",runner,id);
    }
}
