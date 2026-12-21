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
        async(c,"正在启动分身…",()->{ProfileRpc.call("start",pkg,id);prepareClone(id);},()->{
            try{
                Intent launch=c.getPackageManager().getLaunchIntentForPackage(pkg);
                if(launch==null)throw new IllegalStateException("应用没有启动入口");
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);launch.putExtra("android.intent.extra.xspace_userid_selected",true);
                launch.putExtra("android.intent.extra.picked_user_id",id);
                Reflect.call(c,"startActivityAsUser",launch,HookReflect.newInstance(UserHandle.class,id));
            }catch(Exception e){message(c,e);}
        });
    }
    static void prepareClone(int id)throws Exception{
        // Also repairs visibility when the currently loaded system Hook predates this fix.
        ProfileStartup.boot(ProfileBackend.service("activity","android.app.IActivityManager"),
                            ProfileBackend.service("user","android.os.IUserManager"),id);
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
        for(int id:ids)if(id==saved){launch(runner,original,outer,id);return;}
        Object builder=JavaBindings.get("resolver.builder",runner);
        JavaBindings.call("dialog.cancelable",builder,false);JavaBindings.call("dialog.icon",builder);JavaBindings.call("dialog.title",builder,"选择要使用的应用");
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(context,20),dp(context,6),dp(context,20),dp(context,8));
        CheckBox remember=new CheckBox(context);remember.setText("下次默认选择此项，不再提示");
        LinearLayout list=new LinearLayout(context);list.setOrientation(LinearLayout.VERTICAL);
        android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();
        boolean landscape=metrics.widthPixels>metrics.heightPixels;
        int shortSide=Math.min(metrics.widthPixels,metrics.heightPixels);
        int maxList=(int)(shortSide*0.46f);
        int naturalRow=dp(context,landscape?40:56);
        int minRow=dp(context,34);
        int rowHeight=Math.min(naturalRow,Math.max(minRow,maxList/ids.length));
        int contentHeight=rowHeight*ids.length;
        int visibleRows=Math.min(ids.length,3);
        final int listHeight=Math.min(contentHeight,rowHeight*visibleRows);
        int iconSize=Math.min(dp(context,48),Math.max(dp(context,24),rowHeight-dp(context,12)));
        boolean compact=rowHeight<dp(context,52);
        CharSequence label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg,0));
        for(int id:ids){
            LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(context,8),dp(context,4),dp(context,8),dp(context,4));
            ImageView image=new ImageView(context);
            android.graphics.drawable.Drawable fresh=context.getPackageManager().getApplicationIcon(pkg);
            image.setImageDrawable(id==0?fresh:context.getPackageManager().getUserBadgedIcon(fresh,(UserHandle)HookReflect.newInstance(UserHandle.class,id)));
            row.addView(image,new LinearLayout.LayoutParams(iconSize,iconSize));
            TextView text=new TextView(context);text.setText(CloneSlots.label(label,id));text.setTextSize(compact?15:17);text.setSingleLine(true);text.setEllipsize(android.text.TextUtils.TruncateAt.END);text.setPadding(dp(context,16),0,0,0);row.addView(text,new LinearLayout.LayoutParams(-1,-2));
            row.setContentDescription(label+"，"+name(id));row.setOnClickListener(v->{
                try{
                    if(remember.isChecked())prefs.edit().putInt(savedKey,id).apply();
                    launch(runner,original,outer,id);
                }catch(Exception e){message(context,e);}
            });
            list.addView(row,new LinearLayout.LayoutParams(-1,rowHeight));
        }
        ScrollView scroll=new ScrollView(context){
            @Override public boolean dispatchTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                    ViewParent p=getParent();
                    while(p!=null){p.requestDisallowInterceptTouchEvent(true);p=p.getParent();}
                }
                return super.dispatchTouchEvent(e);
            }
        };
        final float[] startY={0f};final int[] startScroll={0};
        scroll.setOnTouchListener((v,e)->{
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){startY[0]=e.getRawY();startScroll[0]=v.getScrollY();return false;}
            if(action==MotionEvent.ACTION_MOVE){
                int dy=(int)(startY[0]-e.getRawY());
                if(Math.abs(dy)>dp(context,10)){v.scrollTo(0,startScroll[0]+dy);return true;}
            }
            return false;
        });
        scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(contentHeight>listHeight);scroll.setScrollbarFadingEnabled(false);
        scroll.addView(list,new FrameLayout.LayoutParams(-1,contentHeight));
        content.addView(remember);
        content.addView(scroll,new LinearLayout.LayoutParams(-1,listHeight));
        android.util.Log.i(ProfileHook.TAG,"chooser landscape="+landscape+" items="+ids.length+" row="+rowHeight+" content="+contentHeight+" list="+listHeight+" max="+maxList+" screen="+metrics.widthPixels+"x"+metrics.heightPixels);
        scroll.post(()->android.util.Log.i(ProfileHook.TAG,"chooser measured scroll="+scroll.getHeight()+" list="+list.getHeight()+" canScroll="+(list.getHeight()>scroll.getHeight())));JavaBindings.call("dialog.view",builder,content);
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
