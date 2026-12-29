package studio.flow;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.text.InputFilter;
import android.util.AtomicFile;
import android.widget.EditText;
import java.io.*;

/** An app-private, resized copy avoids retaining picker permissions or photo metadata. */
final class ProfileEditor {
    static final int AVATAR=16,COVER=17;
    private final Main host;
    ProfileEditor(Main host){this.host=host;}
    private AtomicFile file(boolean cover){
        return new AtomicFile(new File(host.getNoBackupFilesDir(),cover?"profile-background.png":"profile-avatar.png"));
    }
    void load(){
        host.ui.profile.nickname=ProfilePage.cleanName(host.getSharedPreferences("profile",0).getString("name",""));
        for(boolean cover:new boolean[]{false,true})Files.worker.execute(()->{
            try(FileInputStream in=file(cover).openRead()){
                Bitmap b=BitmapFactory.decodeStream(in);
                if(b!=null)publish(cover,b);
            }catch(IOException ignored){}
        });
    }
    private void publish(boolean cover,Bitmap bitmap){
        host.main.post(()->{
            if(host.isDestroyed()||host.canvas==null)return;
            AndroidBrush b=host.canvas.brush;
            if(cover)b.backgroundPhoto=bitmap;else b.avatarPhoto=bitmap;
            host.canvas.invalidate();
        });
    }
    void rename(){
        EditText input=new EditText(host);
        input.setSingleLine();input.setTextColor(Color.WHITE);input.setHintTextColor(Studio.SECOND);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        input.setHint("最多 20 个字，留空恢复默认");
        input.setText(host.ui.profile.nickname);input.setSelectAllOnFocus(true);
        int pad=(int)(22*host.getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box=new android.widget.FrameLayout(host);
        box.setPadding(pad,0,pad,0);box.addView(input);
        host.styleGlassDialog(new AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("编辑昵称").setView(box).setNegativeButton("取消",null)
            .setPositiveButton("保存",(dialog,which)->{
                saveName(input.getText().toString());
            }).create());
    }
    void saveName(String raw){
        String name=ProfilePage.cleanName(raw);
        host.getSharedPreferences("profile",0).edit().putString("name",name).apply();
        host.ui.profile.nickname=name;
        host.canvas.invalidate();
    }
    void choose(boolean cover){
        AndroidBrush brush=host.canvas.brush;
        if((cover?brush.backgroundPhoto:brush.avatarPhoto)==null){pick(cover);return;}
        host.styleGlassDialog(new AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(cover?"主页背景":"头像").setItems(new String[]{"选择新图片","恢复默认"},(d,i)->{
                if(i==0)pick(cover);
                else Files.worker.execute(()->{file(cover).delete();publish(cover,null);});
            }).setNegativeButton("取消",null).create());
    }
    private void pick(boolean cover){
        Intent open=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try{host.startActivityForResult(open,cover?COVER:AVATAR);}
        catch(android.content.ActivityNotFoundException e){host.notice("没有可用的图片选择器");}
    }
    void receive(int code,Uri uri){
        if(uri==null)return;
        boolean cover=code==COVER;
        Files.worker.execute(()->{
            try{
                ImageDecoder.Source src=ImageDecoder.createSource(host.getContentResolver(),uri);
                Bitmap b=ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    float scale=Math.min(1f,(cover?1280f:512f)/Math.max(w,h));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                });
                AtomicFile out=file(cover);
                FileOutputStream stream=out.startWrite();
                try{
                    if(!b.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException();
                    out.finishWrite(stream);
                }catch(IOException|RuntimeException e){out.failWrite(stream);throw e;}
                publish(cover,b);
            }catch(IOException|RuntimeException e){
                host.main.post(()->{if(!host.isDestroyed())host.notice("图片读取或保存失败，已保留原图");});
            }
        });
    }
}
