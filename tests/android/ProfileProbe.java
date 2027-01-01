package studio.flow.probe;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.*;
import java.util.concurrent.*;

/** Disposable preview only. Exercise the photo result path without a gallery or permissions. */
public final class ProfileProbe extends Instrumentation {
    private String phase;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        phase=args.getString("phase");
        start();
    }
    private Object get(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    private <T>T ui(Callable<T> job)throws Exception{
        FutureTask<T> t=new FutureTask<>(job);
        runOnMainSync(t);return t.get();
    }
    private void waitFor(Callable<Boolean> job,String name)throws Exception{
        for(int i=0;i<160;i++){
            if(ui(job))return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(name);
    }
    private static TextView find(View root,String title){
        if(root instanceof TextView&&title.contentEquals(((TextView)root).getText()))return (TextView)root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                TextView result=find(group.getChildAt(i),title);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private static TextView visible(String title){
        for(View root:WindowInspector.getGlobalWindowViews()){
            TextView result=find(root,title);
            if(result!=null&&result.isShown())return result;
        }
        return null;
    }
    private void tap(Activity a,String key)throws Exception{
        int[] point=new int[2];
        waitFor(()->{
            View canvas=(View)get(a,"canvas");
            if(!canvas.hasWindowFocus())return false;
            Object u=get(a,"ui");
            if(key.startsWith("profile")&&!"profile".equals(key)&&(float)get(u,"sheetOpen")<.995f)return false;
            float scale=(float)get(canvas,"scale");
            for(Object hit:(java.util.List<?>)get(u,"hits")){
                if(!key.equals(get(hit,"key"))||(float)get(hit,"h")<44)continue;
                canvas.getLocationOnScreen(point);
                point[0]+=Math.round(scale*((float)get(hit,"x")+(float)get(hit,"w")/2));
                point[1]+=Math.round(scale*((float)get(hit,"y")+(float)get(hit,"h")/2));
                return true;
            }
            return false;
        },"missing target "+key);
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,point[0],point[1],0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(90);
        }
    }
    private void openProfile(Activity a)throws Exception{
        tap(a,"tab:2");
        waitFor(()->(int)get(get(a,"ui"),"tab")==2,"open Mine");
        tap(a,"profile");
        waitFor(()->"profile".equals(get(get(a,"ui"),"sheet"))
            &&(float)get(get(a,"ui"),"sheetOpen")>.995f,"open profile");
    }
    private void platformRows(Activity a,boolean local)throws Exception{
        waitFor(()->"profile".equals(get(get(a,"ui"),"sheet")),"profile after editing");
        if(local)ui(()->{
            Object studio=get(a,"ui");
            Field order=studio.getClass().getDeclaredField("globalSourceOrder");order.setAccessible(true);
            order.setInt(studio,3);((View)get(a,"canvas")).invalidate();return true;
        });
        for(boolean n:new boolean[]{true,false}){
            String title=n?"管理网易云音乐":"管理 QQ 音乐";
            String action=n?"验证并保存":"保存绑定";
            tap(a,n?"profileNetease":"profileQq");
            waitFor(()->visible(title)!=null&&visible("完成")!=null,title);
            ui(()->{
                TextView save=visible(action),clear=visible("解绑");
                if(save==null||save.isEnabled()==local||clear==null||!clear.isEnabled()
                    ||visible(n?"保存绑定":"验证并保存")!=null)throw new AssertionError("provider isolation");
                visible("完成").performClick();return true;
            });
            waitFor(()->visible(title)==null&&((View)get(a,"canvas")).hasWindowFocus(),"dismiss");
            ui(()->{
                Object u=get(a,"ui");
                if(!"profile".equals(get(u,"sheet"))||(boolean)get(u,"neteaseBound")
                    ||(boolean)get(u,"qqBound")||!"听海的人".equals(get(get(u,"profile"),"nickname")))
                    throw new AssertionError("profile changed");
                return true;
            });
        }
    }
    private void expectPosition(Activity a,int pos)throws Exception{
        waitFor(()->{
            Object u=get(a,"ui"),s=get(u,"shelf");
            if((boolean)get(u,"playing")||(boolean)get(u,"player")||!"".equals(get(u,"sheet")))
                throw new AssertionError("locator opened a playlist or started playback");
            for(Object hit:(java.util.List<?>)get(u,"hits"))
                if(("shelfPick:"+pos).equals(get(hit,"key"))&&(int)get(s,"filter")==1)return true;
            return false;
        },"playlist "+pos);
    }
    private <T extends View>T child(View v,Class<T> kind){
        if(kind.isInstance(v))return kind.cast(v);
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                T result=child(g.getChildAt(i),kind);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private void shelf(Activity a)throws Exception{
        ui(()->{
            Object lib=get(get(a,"ui"),"lib");
            Method create=lib.getClass().getDeclaredMethod("createPlaylist",String.class);
            create.setAccessible(true);
            for(int i=150;i>=0;i--)create.invoke(lib,"Fixture-"+i+" · 合成歌单");
            return true;
        });
        tap(a,"tab:1");tap(a,"section:1");tap(a,"shelfFilter");
        waitFor(()->(float)get(get(a,"ui"),"sheetOpen")>.995f,"group sheet");
        tap(a,"shelfGroup:1");
        waitFor(()->(float)get(get(a,"ui"),"sheetOpen")<.01f,"close group sheet");
        int n=ui(()->(int)get(get(get(a,"ui"),"shelf"),"count"));
        if(n<151)throw new AssertionError("fixtures");
        tap(a,"shelfLast");expectPosition(a,n-1);
        tap(a,"shelfFirst");expectPosition(a,0);
        float[] bar=ui(()->{
            View canvas=(View)get(a,"canvas");int[] xy=new int[2];canvas.getLocationOnScreen(xy);
            float scale=(float)get(canvas,"scale");
            for(Object hit:(java.util.List<?>)get(get(a,"ui"),"hits"))
                if("shelfSeek".equals(get(hit,"key")))return new float[]{
                    xy[0]+scale*((float)get(hit,"x")+14),scale*((float)get(hit,"w")-28),
                    xy[1]+scale*((float)get(hit,"y")+23)};
            throw new AssertionError("missing rail");
        });
        long t=SystemClock.uptimeMillis();
        for(int i=0;i<=12;i++){
            int action=i==0?MotionEvent.ACTION_DOWN:i==12?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
            float fraction=i==12?.5f:Math.min(1,i*.1f);
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,bar[0]+fraction*bar[1],bar[2],0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(35);
            if(i==10)expectPosition(a,0);
        }
        expectPosition(a,Math.round((n-1)*.5f));
        locateByName(a);
        tap(a,"shelfPick:137");
        waitFor(()->"playlistView".equals(get(get(a,"ui"),"sheet"))
            &&(float)get(get(a,"ui"),"sheetOpen")>.995f,"explicit open");
        tap(a,"dismiss");
        waitFor(()->(float)get(get(a,"ui"),"sheetOpen")<.01f,"return from playlist");
        expectPosition(a,137);
        for(int mode:new int[]{1,2,0}){
            tap(a,"shelfMode");
            waitFor(()->(float)get(get(a,"ui"),"sheetOpen")>.995f,"mode selector");
            tap(a,"shelfView:"+mode);
            waitFor(()->(float)get(get(a,"ui"),"sheetOpen")<.01f,"mode selected");
            expectPosition(a,137);
            if(mode==2)continue;
            int[] point=ui(()->{
                View canvas=(View)get(a,"canvas");
                int[] origin=new int[2];canvas.getLocationOnScreen(origin);
                float scale=(float)get(canvas,"scale");
                for(Object hit:(java.util.List<?>)get(get(a,"ui"),"hits"))
                    if("shelfPick:137".equals(get(hit,"key"))){
                        origin[0]+=Math.round(scale*((float)get(hit,"x")+(float)get(hit,"w")+13));
                        origin[1]+=Math.round(scale*((float)get(hit,"y")+(float)get(hit,"h")*.75f));
                        return origin;
                    }
                throw new AssertionError("missing center");
            });
            long down=SystemClock.uptimeMillis();
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,point[0],point[1],0);
                try{sendPointerSync(e);}finally{e.recycle();}
                SystemClock.sleep(80);
            }
            expectPosition(a,138);
            SystemClock.sleep(650);
            tap(a,"shelfSeek");expectPosition(a,Math.round((n-1)*.5f));
            if(mode==1)locateByName(a);
        }
    }
    private void locateByName(Activity a)throws Exception{
        tap(a,"shelfFind");
        waitFor(()->visible("定位歌单")!=null,"locator dialog");
        android.widget.ListView list=ui(()->{
            View root=visible("定位歌单").getRootView();
            child(root,android.widget.EditText.class).setText("fIxTuRe-137");
            return child(root,android.widget.ListView.class);
        });
        waitFor(()->list.getCount()==1&&list.getHeight()>0&&list.getChildCount()==1,"single visible match");
        ui(()->list.performItemClick(list.getChildAt(0),0,list.getItemIdAtPosition(0)));
        waitFor(()->visible("定位歌单")==null,"close finder");
        expectPosition(a,137);
    }
    @SuppressWarnings("unchecked")
    private void daily(Activity a,Bundle result)throws Exception{
        Object u=ui(()->get(a,"ui")),lib=ui(()->get(u,"lib"));
        Object mix=ui(()->get(get(u,"shelf"),"mix"));
        java.util.List<Integer> members=ui(()->{
            Object playlist=((java.util.List<?>)get(lib,"playlists")).get(0);
            java.util.List<Integer> ids=(java.util.List<Integer>)get(playlist,"songIds");
            ids.addAll(java.util.Arrays.asList(0,1,2,3,0));return ids;
        });
        java.util.List<Integer> queue=ui(()->new java.util.ArrayList<>((java.util.List<Integer>)get(lib,"queue")));
        tap(a,"section:2");
        waitFor(()->((java.util.List<?>)get(mix,"ids")).size()>=4,"daily playlist selection");
        java.util.List<Integer> first=ui(()->new java.util.ArrayList<>((java.util.List<Integer>)get(mix,"ids")));
        if(first.size()!=new java.util.HashSet<>(first).size())throw new AssertionError("duplicates");
        tap(a,"dailyRefresh");
        waitFor(()->!first.equals(get(mix,"ids")),"another set");
        java.util.List<Integer> next=ui(()->new java.util.ArrayList<>((java.util.List<Integer>)get(mix,"ids")));
        if(!ui(()->queue.equals(get(lib,"queue"))&&!(boolean)get(u,"playing")))throw new AssertionError("changed queue");
        tap(a,"section:1");tap(a,"section:2");
        waitFor(()->next.equals(get(mix,"ids")),"return preserves today's selection");
        tap(a,"dailyPlay");
        waitFor(()->next.equals(get(lib,"queue"))&&(boolean)get(lib,"localQueue")
            &&(boolean)get(u,"playing"),"daily play all");
        tap(a,"dailyRefresh");
        waitFor(()->!next.equals(get(mix,"ids")),"refresh during playback");
        if(!ui(()->next.equals(get(lib,"queue"))&&members.equals(java.util.Arrays.asList(0,1,2,3,0))))
            throw new AssertionError("source or active queue changed");
        result.putString("daily","deduplicated, refresh, return, local playback and queue isolation");
    }
    private void enter(Activity a,String query,boolean submit)throws Exception{
        waitFor(()->get(a,"field")!=null&&((View)get(a,"field")).hasFocus(),"focused search input");
        ui(()->{
            android.widget.EditText input=(android.widget.EditText)get(a,"field");
            input.selectAll();
            android.view.inputmethod.InputConnection ime=
                input.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
            if(ime==null||!ime.commitText(query,1))throw new AssertionError("IME commit");
            if(submit)input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            return true;
        });
        waitFor(()->query.equals(get(get(a,"ui"),"query"))&&(!submit||get(a,"field")==null),"search text "+query);
    }
    private boolean target(Object u,String key,String label)throws Exception{
        for(Object h:(java.util.List<?>)get(u,"hits"))
            if(key.equals(get(h,"key"))&&label.equals(get(h,"label"))&&(float)get(h,"h")>=44)return true;
        return false;
    }

    private void diagnostics(Activity a, Object u, Object lib, Bundle result) throws Exception {
        int original = ui(() -> (int)get(lib, "current"));
        for (String button : new String[]{"关闭", "复制摘要"}) {
            tap(a, "diagnostics");
            waitFor(() -> visible("脱敏诊断") != null && visible(button) != null, "diagnostics dialog");
            ui(() -> {
                TextView action = visible(button);
                TextView message = action.getRootView().findViewById(android.R.id.message);
                if (message == null || !message.getText().toString().contains("本次运行的分类计数")) {
                    throw new AssertionError("missing diagnostics snapshot");
                }
                if (!action.performClick()) throw new AssertionError("diagnostics button not handled");
                return true;
            });
            // Android dispatches AlertDialog listeners via the main message queue.
            // Yield the UI thread before checking the result. Never read the clipboard.
            if ("复制摘要".equals(button)) {
                waitFor(() -> {
                    Object status = get(u, "status");
                    if ("剪贴板不可用".equals(status) || "无法复制诊断摘要".equals(status)) {
                        throw new AssertionError("clipboard rejected snapshot");
                    }
                    return "已复制脱敏诊断".equals(status);
                }, "diagnostics copy acknowledgement");
            }
            waitFor(() -> visible("脱敏诊断") == null && ((View)get(a,"canvas")).hasWindowFocus()
                && target(u, "verifyApp", "检查本地安装包"), "return to about");
            if (!ui(() -> (boolean)get(u,"playing") && (int)get(lib,"current") == original)) {
                throw new AssertionError("diagnostics disturbed playback");
            }
        }
        result.putString("diagnostics", "opened, closed, copied visible snapshot, same track playing");
    }

    private void mix(Activity a, Bundle out) throws Exception {
        Object u = ui(() -> get(a, "ui"));
        Object lib = ui(() -> get(u, "lib"));
        int original = ui(() -> ((java.util.List<?>)get(lib, "playlists")).size());
        // Supply metadata only, with the network locked for this disposable process.
        Object list = ui(() -> {
            Method block = Class.forName("studio.flow.NetworkGate").getDeclaredMethod("offline", boolean.class);
            block.setAccessible(true);
            block.invoke(null, true);
            Object source = Class.forName("studio.flow.provider.RemotePlaylist").getConstructor().newInstance();
            Method track = Class.forName("studio.flow.provider.OnlineTrack").getMethod("netease",
                long.class, String.class, String.class, String.class, int.class, String.class, boolean.class);
            java.util.List rows = (java.util.List)get(source, "tracks");
            for (int i : new int[]{1, 2, 1}) {
                rows.add(track.invoke(null, 900000L + i, "合成组合" + i, "测试", "", 4000, "", false));
            }
            Field active = u.getClass().getDeclaredField("activeExtPlaylist");
            active.setAccessible(true);
            active.set(u, source);
            Method sheet = a.getClass().getDeclaredMethod("showSheet", String.class);
            sheet.setAccessible(true);
            sheet.invoke(a, "extPlaylist");
            return source;
        });
        waitFor(() -> (float)get(u,"sheetOpen") >= .995f, "external fixture");
        tap(a, "selectMode");
        tap(a, "pickLoaded");
        tap(a, "reviewMix");
        waitFor(() -> visible("融合与整合（2 首）") != null, "deduplicated preview");
        ui(() -> {
            android.widget.ListView options = child(visible("融合与整合（2 首）").getRootView(),
                android.widget.ListView.class);
            if (options == null || !options.getItemAtPosition(0).toString().startsWith("合并到")) {
                throw new AssertionError("missing local destination");
            }
            return options.performItemClick(options.getChildAt(0), 0, options.getItemIdAtPosition(0));
        });
        waitFor(() -> visible("确认合并") != null, "merge preview");
        ui(() -> {
            if (((java.util.List<?>)get(lib,"playlists")).size() != original) throw new AssertionError("premature write");
            return visible("确认合并").performClick();
        });
        waitFor(() -> "playlistView".equals(get(u,"sheet")) && target(u,"playPlaylist","播放全部  ·  2 首"),
            "confirmed merge");
        if (!ui(() -> ((java.util.List<?>)get(list,"tracks")).size() == 3 && !(boolean)get(u,"playing"))) {
            throw new AssertionError("source or playback changed");
        }
        out.putString("mix", "offline multi-select, dedupe, preview, confirm, source intact");
    }

    private void navigation(Activity a,Bundle result)throws Exception{
        Object u=ui(()->get(a,"ui"));
        String version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;
        if (!"0.18.1-dev1".equals(version)
                || a.getPackageManager().getPackageInfo(a.getPackageName(),0).getLongVersionCode() != 40) {
            throw new AssertionError("expected 0.18.1-dev1 / 40");
        }
        waitFor(()->(int)get(u,"tab")==0&&target(u,"search","搜索音乐"),"home search");
        Object lib=ui(()->get(u,"lib"));
        java.util.List<?> deck=ui(()->(java.util.List<?>)get(lib,"deck"));
        int track=ui(()->(int)get(lib,"current"));
        int next=ui(()->((int)get(u,"index")+1)%deck.size());
        tap(a,"nextCard");
        waitFor(()->(int)get(u,"index")==next
            &&Math.abs((float)get(u,"deckPos")-Math.round((float)get(u,"deckPos")))<.002f,
            "home next card");
        if(ui(()->(int)get(lib,"current")!=track))throw new AssertionError("browsing changed playback");
        tap(a,"deckPlay");
        waitFor(()->(boolean)get(u,"playing")&&deck.get(next).equals(get(lib,"current"))
            &&!(boolean)get(u,"player"),"home inline playback");
        tap(a,"deckPlay");
        waitFor(()->!(boolean)get(u,"playing"),"home inline pause");
        tap(a,"tab:1");
        waitFor(()->(int)get(u,"tab")==4&&target(u,"shelfTools","唱片架选项"),"shelf");
        openProfile(a);
        waitFor(()->target(u,"profileName","编辑昵称"),"profile header");
        tap(a,"dismiss");
        waitFor(()->(float)get(u,"sheetOpen")<.01f&&target(u,"settings","设置与账号"),"Mine settings");
        tap(a,"toggle");
        waitFor(()->(boolean)get(u,"playing"),"resume before settings");
        tap(a,"settings");
        waitFor(()->(float)get(u,"sheetOpen")>=.995f&&target(u,"settingsSection:5","备份与关于"),"directory");
        tap(a,"settingsSection:5");
        waitFor(()->target(u,"verifyApp","检查本地安装包")&&target(u,"dismiss","返回设置")
            &&version.equals(get(u,"versionLabel")),"about version and final row");

        // Intercept the real picker intent with cancellation. Never open a user document.
        android.content.IntentFilter filter=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        ActivityMonitor picker=addMonitor(filter,new ActivityResult(Activity.RESULT_CANCELED,null),true);
        try{
            tap(a,"verifyApp");
            waitFor(()->picker.getHits()==1,"about last row launch");
        }finally{removeMonitor(picker);}
        diagnostics(a,u,lib,result);
        tap(a,"dismiss");
        waitFor(()->target(u,"dismiss","关闭设置"),"return to directory");
        tap(a,"dismiss");
        waitFor(()->(int)get(u,"tab")==2&&(float)get(u,"sheetOpen")<.01f,"return to Mine");
        tap(a,"toggle");
        waitFor(()->!(boolean)get(u,"playing"),"pause after settings");
        result.putString("navigation","home next/play/pause, shelf, Mine, profile, settings, about "+version+", picker cancelled, returned");
    }
    private void search(Activity a,Bundle result)throws Exception{
        Object u=ui(()->get(a,"ui")),lib=ui(()->get(u,"lib"));
        String playlist=ui(()->{
            // Offline in this disposable process only. No account or service data is needed.
            Method prefs=Class.forName("studio.flow.Prefs").getDeclaredMethod("get",android.content.Context.class);
            prefs.setAccessible(true);
            for(Object target:new Object[]{prefs.invoke(null,a),u}){
                Field order=target.getClass().getDeclaredField("globalSourceOrder");
                order.setAccessible(true);order.setInt(target,3);
            }
            Method offline=Class.forName("studio.flow.NetworkGate").getDeclaredMethod("offline",boolean.class);
            offline.setAccessible(true);offline.invoke(null,true);
            Method create=lib.getClass().getDeclaredMethod("createPlaylist",String.class);
            create.setAccessible(true);
            return (String)get(create.invoke(lib,"合成云帆"),"id");
        });
        int count=ui(()->((java.util.List<?>)get(lib,"songs")).size());
        tap(a,"tab:1");tap(a,"section:1");tap(a,"search");
        waitFor(()->(int)get(u,"tab")==1,"global search");
        tap(a,"searchFilter");tap(a,"source:2");
        enter(a,"未命中关键词",false);
        enter(a,"海风",false);
        tap(a,"clear");
        waitFor(()->"".equals(get(u,"query"))&&((TextView)get(a,"field")).length()==0,"clear editor");
        tap(a,"searchFilter");tap(a,"source:0");
        enter(a,"海风",true);
        tap(a,"clear");tap(a,"recentQuery:0");
        waitFor(()->"海风".equals(get(u,"query")),"recent query");
        tap(a,"searchType:2");tap(a,"input");enter(a,"原声",true);
        tap(a,"searchGroup:0");tap(a,"searchUp");
        tap(a,"searchType:1");tap(a,"input");enter(a,"Shangyin",true);
        tap(a,"searchGroup:0");tap(a,"searchUp");
        tap(a,"searchType:3");tap(a,"input");enter(a,"云帆",true);
        tap(a,"pl:"+playlist);
        waitFor(()->"playlistView".equals(get(u,"sheet"))&&(float)get(u,"sheetOpen")>.995f,"playlist open");
        tap(a,"dismiss");
        waitFor(()->(float)get(u,"sheetOpen")<.01f&&"云帆".equals(get(u,"query")),"playlist back");
        tap(a,"clear");tap(a,"forgetQueries");
        if(!ui(()->((java.util.List<?>)get(u,"recentQueries")).isEmpty()
            &&!((boolean)get(get(u,"searchPage"),"loading"))
            &&((java.util.List<?>)get(u,"onlineResults")).isEmpty()
            &&((java.util.List<?>)get(u,"artistResults")).isEmpty()&&count==((java.util.List<?>)get(lib,"songs")).size()))
            throw new AssertionError("offline isolation or history");
        tap(a,"back");
        waitFor(()->(int)get(u,"tab")==4&&(int)get(get(u,"shelf"),"category")==1,"shelf return");
        tap(a,"search");enter(a,"海风来信",true);tap(a,"row:0");
        waitFor(()->(boolean)get(u,"playing")&&(int)get(lib,"current")==0,"local play from search");
        result.putString("search","offline, Chinese IME, clear, history, sources, categories, detail, shelf return, local play");
    }
    private int sample(Activity a,Handler handler)throws Exception{
        Bitmap frame=Bitmap.createBitmap(80,160,Bitmap.Config.ARGB_8888);
        java.util.concurrent.ArrayBlockingQueue<Integer> done=new java.util.concurrent.ArrayBlockingQueue<>(1);
        PixelCopy.request(a.getWindow(),frame,code->done.offer(code),handler);
        Integer code=done.poll(3,TimeUnit.SECONDS);
        if(code==null||code!=PixelCopy.SUCCESS)throw new AssertionError("PixelCopy "+code);
        int lit=0;
        for(int y=9;y<150;y++)for(int x=4;x<76;x++){
            int c=frame.getPixel(x,y);
            if(Color.red(c)+Color.green(c)+Color.blue(c)>135)lit++;
        }
        frame.recycle();
        if(lit<30)throw new AssertionError("dark player sample "+lit);
        return lit;
    }
    private void travel(Activity a,Bundle result)throws Exception{
        Object u=ui(()->get(a,"ui")),lib=ui(()->get(u,"lib"));
        int original=ui(()->(int)get(lib,"current"));
        HandlerThread thread=new HandlerThread("preview-frames");thread.start();
        Handler worker=new Handler(thread.getLooper());
        java.util.List<Long> samples=new java.util.concurrent.CopyOnWriteArrayList<>();
        Window.OnFrameMetricsAvailableListener listener=(w,frame,missed)->{
            long nanos=frame.getMetric(FrameMetrics.TOTAL_DURATION);
            if(nanos>0)samples.add(nanos);
        };
        ui(()->{a.getWindow().addOnFrameMetricsAvailableListener(listener,worker);return true;});
        int minLit=Integer.MAX_VALUE;
        try{
            for(int round=0;round<3;round++){
                tap(a,"full");
                if(round==1){
                    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                }else{
                    for(int i=0;i<5;i++)minLit=Math.min(minLit,sample(a,worker));
                    waitFor(()->(float)get(u,"playerOpen")==1f,"expanded");
                    if (round == 0) {
                        int first = ui(() -> (int)get(lib, "mode"));
                        for (int n=1; n<=3; n++) {
                            int next = (first+n)%3;
                            ui(() -> {
                                Method notice = a.getClass().getDeclaredMethod("notice", String.class);
                                notice.setAccessible(true);
                                notice.invoke(a, "测试重要提醒");
                                return true;
                            });
                            tap(a, "mode");
                            waitFor(() -> (int)get(lib,"mode")==next, "play mode " + next);
                            if (!"测试重要提醒".equals(ui(() -> get(u,"status"))))
                                throw new AssertionError("mode obscured important message");
                        }
                        result.putString("modes","three taps, preserved notice");
                    }
                    tap(a,"back");
                }
                for(int i=0;i<5;i++)minLit=Math.min(minLit,sample(a,worker));
                waitFor(()->!(boolean)get(u,"player")&&(float)get(u,"playerOpen")==0,"collapsed");
            }
            if(ui(()->(int)get(lib,"current")!=original||!"".equals(get(u,"sheet"))))
                throw new AssertionError("transport changed during travel");
        }finally{
            ui(()->{a.getWindow().removeOnFrameMetricsAvailableListener(listener);return true;});
            thread.quitSafely();
        }
        java.util.List<Long> sorted=new java.util.ArrayList<>(samples);
        java.util.Collections.sort(sorted);
        int n=sorted.size();
        if(n<6)throw new AssertionError("insufficient frame metrics "+n);
        result.putString("motion","3 cycles including early back, min lit "+minLit+"/10152 (25 samples), "+
            n+" window frames, median "+sorted.get(n/2)/1000000+"ms p95 "+sorted.get((n-1)*95/100)/1000000+"ms");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            boolean p1=pkg.equals("studio.flow.music.preview01811");
            if(!p1&&!pkg.equals("studio.flow.music.preview0143"))throw new AssertionError(pkg);
            Activity a=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor(()->get(a,"canvas")!=null,"binding");
            if (p1 && "mix".equals(phase)) {
                mix(a, out);
                out.putString("probe", "FLOW_PROBE_PASS");
                finish(Activity.RESULT_OK, out);
                return;
            }
            if(p1&&"navigation".equals(phase)){
                navigation(a,out);
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(p1&&"motion".equals(phase)){
                travel(a,out);
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(p1&&"search".equals(phase)){
                search(a,out);
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(p1&&"shelf".equals(phase)){
                shelf(a);daily(a,out);
                out.putString("shelf","151 fixtures, group, endpoints, drag, name, open, return, three layouts and exposed spines");
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            // Photo selection returns to the profile sheet, which covers the tabs.
            if(p1)openProfile(a);
            Object brush=ui(()->get(get(a,"canvas"),"brush"));
            if("write".equals(phase)){
                File src=new File(a.getCacheDir(),"fixture.png");
                Bitmap photo=Bitmap.createBitmap(1600,900,Bitmap.Config.ARGB_8888);
                Canvas cv=new Canvas(photo);cv.drawColor(0xff24314d);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(0xffffd199);cv.drawCircle(800,375,220,paint);
                for(int n=0;n<4;n++){
                    paint.setColor(new int[]{0xff725067,0xff50405e,0xff342f50,0xff182541}[n]);
                    cv.drawCircle(n%2==0?410:1200,1650+n*100,1280,paint);
                }
                try(FileOutputStream f=new FileOutputStream(src)){photo.compress(Bitmap.CompressFormat.PNG,100,f);}
                ui(()->{
                    Object editor=get(a,"profileEditor");
                    Method save=editor.getClass().getDeclaredMethod("saveName",String.class);
                    save.setAccessible(true);save.invoke(editor,"听海的人");
                    Method m=a.getClass().getDeclaredMethod("receive",int.class,Intent.class);
                    m.setAccessible(true);
                    for(int code=16;code<=17;code++)m.invoke(a,code,new Intent().setData(Uri.fromFile(src)));
                    return true;
                });
                waitFor(()->get(brush,"backgroundPhoto")!=null,"decode");
                if(!src.delete())throw new AssertionError("source cleanup");
            }
            waitFor(()->get(brush,"avatarPhoto")!=null&&get(brush,"backgroundPhoto")!=null,"load both photos");
            ui(()->{
                if(!"听海的人".equals(get(get(get(a,"ui"),"profile"),"nickname")))throw new AssertionError("name");
                if(((Bitmap)get(brush,"avatarPhoto")).getWidth()!=512||
                    ((Bitmap)get(brush,"backgroundPhoto")).getWidth()!=1280)throw new AssertionError("size");
                return true;
            });
            if(p1){
                boolean local="read".equals(phase);
                platformRows(a,local);
                out.putString("profile","Mine, profile, Netease and QQ dialogs, close, identity intact; localOnly="+local);
            }
            out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            out.putString("probe",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,out);
        }
    }
}
