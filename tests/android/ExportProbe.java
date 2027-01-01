package studio.flow.probe;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

/** Clean API 35 emulator and isolated preview only. Generate tones instead of using a music account. */
public final class ExportProbe extends Instrumentation {
    private Activity activity;
    private Object wizard;
    private String step="bind";
    private final List<Uri> fixtures=new ArrayList<>();

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private Object get(Object o,String name) throws Exception {
        Field f=o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }
    private Object call(Object o,String name,Class<?> type,Object arg) throws Exception {
        Method m=o.getClass().getDeclaredMethod(name,type);
        m.setAccessible(true);
        return m.invoke(o,arg);
    }
    private <T>T main(Callable<T> task) throws Exception {
        FutureTask<T> pending=new FutureTask<>(task);
        runOnMainSync(pending);
        return pending.get();
    }
    private void waitFor(String label,Callable<Boolean> condition) throws Exception {
        step=label;
        for (int i=0;i<160;i++) {
            if (condition.call()) {
                Bundle status=new Bundle(); status.putString("export",label);
                sendStatus(1,status);
                return;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError(label);
    }
    private void tap(String key) throws Exception {
        waitFor("canvas "+key,()->main(()->{
            for (Object h:(List<?>)get(get(activity,"ui"),"hits")) {
                if (key.equals(get(h,"key"))) {
                    call(activity,"act",String.class,key);
                    return true;
                }
            }
            return false;
        }));
        SystemClock.sleep(650);
    }
    private View find(View view, String label) {
        if (view instanceof TextView && label.equals(((TextView)view).getText().toString())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) {
                View hit=find(group.getChildAt(i),label);
                if (hit!=null) return hit;
            }
        }
        return null;
    }
    private View find(String label) throws Exception { return find((View)get(wizard,"body"),label); }
    private void press(String label) throws Exception {
        waitFor(label,()->main(()->{
            View v=find(label);
            if (v==null) return false;
            if (v.performClick()) return true;
            for (ViewParent parent=v.getParent();parent!=null;parent=parent.getParent()) {
                if (parent instanceof ListView) {
                    ListView list=(ListView)parent;
                    int pos=list.getPositionForView(v);
                    return list.performItemClick(v,pos,pos);
                }
            }
            return false;
        }));
        SystemClock.sleep(300);
    }
    private boolean systemButton(AccessibilityNodeInfo node,String label) {
        if (node==null) return false;
        if (node.getText()!=null && node.getText().toString().equalsIgnoreCase(label)) {
            for (AccessibilityNodeInfo p=node;p!=null;p=p.getParent())
                if (p.isClickable() && p.isEnabled()) return p.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        for (int i=0;i<node.getChildCount();i++) if (systemButton(node.getChild(i),label)) return true;
        return false;
    }
    private void folder() throws Exception {
        ActivityMonitor location=new ActivityMonitor(){
            @Override public ActivityResult onStartActivity(Intent intent) {
                if (Intent.ACTION_OPEN_DOCUMENT_TREE.equals(intent.getAction())) {
                    Uri start=DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Music/P0Output");
                    intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,start);
                }
                return null;
            }
        };
        addMonitor(location);
        press("选择目标目录");
        UiAutomation automation=getUiAutomation();
        waitFor("system tree picker",()->systemButton(automation.getRootInActiveWindow(),"Use this folder"));
        waitFor("grant test folder",()->systemButton(automation.getRootInActiveWindow(),"Allow"));
        removeMonitor(location);
        waitFor("received tree",()->main(()->get(wizard,"folder")!=null));
        Uri folder=(Uri)main(()->get(wizard,"folder"));
        if (!DocumentsContract.getTreeDocumentId(folder).equals("primary:Music/P0Output"))
            throw new AssertionError("wrong output directory");
    }
    private Uri createTone(String name, int frequency) throws Exception {
        int n=44100, bytes=n*2;
        ByteBuffer b=ByteBuffer.allocate(44+bytes).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes("US-ASCII")).putInt(36+bytes).put("WAVEfmt ".getBytes("US-ASCII"));
        b.putInt(16).putShort((short)1).putShort((short)1).putInt(n).putInt(2*n).putShort((short)2).putShort((short)16);
        b.put("data".getBytes("US-ASCII")).putInt(bytes);
        for (int i=0;i<n;i++) b.putShort((short)(Math.sin(i*2*Math.PI*frequency/n)*3000));
        ContentValues values=new ContentValues();
        values.put("_display_name",name+".wav"); values.put("mime_type","audio/wav");
        values.put("relative_path","Music/FlowProbe");
        ContentResolver cr=activity.getContentResolver();
        Uri uri=cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values);
        try (OutputStream out=cr.openOutputStream(uri)) { out.write(b.array()); }
        return uri;
    }
    private void importAudio(int from,int to) throws Exception {
        Intent data=new Intent();
        ClipData clip=ClipData.newRawUri("tone",fixtures.get(from));
        for (int i=from+1;i<to;i++) clip.addItem(new ClipData.Item(fixtures.get(i)));
        data.setClipData(clip);
        ActivityMonitor picker=new ActivityMonitor(){
            @Override public ActivityResult onStartActivity(Intent intent) {
                return Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())?new ActivityResult(Activity.RESULT_OK,data):null;
            }
        };
        addMonitor(picker);
        tap("audio");
        waitFor("import "+to,()->main(()->((List<?>)get(get(activity,"lib"),"songs")).size()==4+to));
        removeMonitor(picker);
    }
    private void checkFiles(int expected) throws Exception {
        Uri folder=(Uri)main(()->get(wizard,"folder"));
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder));
        ContentResolver cr=activity.getContentResolver();
        int count=0;
        try(Cursor c=cr.query(children,new String[]{"document_id","_display_name"},null,null,null)) {
            while (c.moveToNext()) {
                if (!c.getString(1).endsWith(".mp3")) throw new AssertionError("unfinished document");
                Uri file=DocumentsContract.buildDocumentUriUsingTree(folder,c.getString(0));
                try (InputStream in=cr.openInputStream(file)) {
                    if (in.read()!='I' || in.read()!='D' || in.read()!='3') throw new AssertionError("missing ID3");
                }
                android.media.MediaExtractor ex=new android.media.MediaExtractor();
                try {
                    ex.setDataSource(activity,file,null);
                    if (!"audio/mpeg".equals(ex.getTrackFormat(0).getString("mime"))) throw new AssertionError("bad codec");
                    ex.selectTrack(0);
                    if (ex.readSampleData(ByteBuffer.allocate(65536),0)<=0) throw new AssertionError("no samples");
                } finally { ex.release(); }
                count++;
            }
        }
        if (count!=expected) throw new AssertionError("expected "+expected+", got "+count);
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            String pkg=getTargetContext().getPackageName();
            if (!pkg.equals("studio.flow.music.preview01430") && !pkg.equals("studio.flow.music.preview01811")) throw new AssertionError("preview only");
            activity=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            waitFor("binding",()->main(()->get(activity,"media")!=null));
            wizard=get(activity,"exportDialog");
            fixtures.add(createTone("Amber",330));
            fixtures.add(createTone("Birch",440));
            fixtures.add(createTone("Cobalt",550));
            tap("tab:2"); tap("tools"); tap("devices");
            importAudio(0,1);
            tap("transfer");
            folder();
            press("确认曲目"); press("开始");
            waitFor("one complete",()->main(()->find("导出完成")!=null));
            checkFiles(1);
            press("完成");
            importAudio(1,3);
            main(()->{
                Object list=call(get(activity,"lib"),"createPlaylist",String.class,"Synth");
                ((List<Integer>)get(list,"songIds")).addAll(Arrays.asList(4,5,6));
                return true;
            });
            tap("exportPlaylist"); press("选择歌单");
            main(()->{
                ViewGroup body=(ViewGroup)get(wizard,"body");
                for (int i=0;i<body.getChildCount();i++) if (body.getChildAt(i) instanceof EditText)
                    ((EditText)body.getChildAt(i)).setText("synt");
                return true;
            });
            press("Synth");
            press("全不选"); press("全选");
            waitFor("all selected",()->main(()->find("已选 3 / 3 首")!=null));
            press("Birch");
            waitFor("single removed",()->main(()->find("已选 2 / 3 首")!=null));
            press("Birch"); press("开始");
            waitFor("two more plus one duplicate",()->main(()->find("已完成 2   跳过 1   失败 0   待处理 0")!=null));
            checkFiles(3);
            press("继续添加");
            press("本地曲库");
            waitFor("return to selection",()->main(()->find("已选 3 / 3 首")!=null));
            main(()->{
                find("开始").performClick();
                find("取消").performClick();
                return true;
            });
            waitFor("cancel without completing",()->main(()->find("已取消")!=null));
            press("重试未完成  ·  3 首");
            waitFor("retry skips all identical files",()->main(()->find("已完成 0   跳过 3   失败 0   待处理 0")!=null));
            checkFiles(3);
            press("继续添加"); press("本地曲库");
            press("全不选"); press("Birch");
            press("返回"); press("128 kbps"); press("确认曲目");
            press("开始");
            waitFor("different bitrate kept separately",()->main(()->find("已完成 1   跳过 0   失败 0   待处理 0")!=null));
            checkFiles(4);
            Uri granted=(Uri)main(()->get(wizard,"folder"));
            press("完成");
            activity.getContentResolver().releasePersistableUriPermission(granted,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            tap("exportPlaylist");
            waitFor("revoked tree not reused",()->main(()->find("选择目标目录")!=null));
            result.putString("probe","FLOW_PROBE_PASS");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable e) {
            result.putString("probe","FAIL "+step+" "+android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
