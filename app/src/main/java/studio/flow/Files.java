package studio.flow;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.provider.*;
import android.util.LruCache;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;

final class Files {
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static final LruCache<Song,Bitmap> art=new LruCache<Song,Bitmap>(12*1024){
        protected int sizeOf(Song k,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };
    static String value(String raw,String fallback){
        String s=raw==null||raw.trim().isEmpty()?fallback:raw.trim();
        return s.length()>300?s.substring(0,300):s;
    }
    static String name(ContentResolver cr,Uri u){
        try(Cursor c=cr.query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return value(c.getString(0),"本地音乐");
        }catch(Exception ignored){}
        return "本地音乐";
    }
    static int number(String value){try{return Math.max(0,Integer.parseInt(value));}catch(Exception e){return 0;}}
    static String safeName(String raw,int max){
        String s=raw==null?"":raw.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("\\s+"," ").trim();
        s=s.replaceAll("[. ]+$","");
        if(s.isEmpty())s="未命名";
        if(s.length()>max)s=s.substring(0,max).trim();
        if(s.isEmpty())s="未命名";
        return s;
    }
    static int fmt(MediaFormat f,String key){try{return f.getInteger(key);}catch(Exception e){return 0;}}
    static void cover(MediaMetadataRetriever r,Song song){
        try{
            byte[] raw=r.getEmbeddedPicture();if(raw==null||raw.length>12*1024*1024)return;
            BitmapFactory.Options op=new BitmapFactory.Options();op.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(raw,0,raw.length,op);
            op.inJustDecodeBounds=false;op.inSampleSize=1;
            while(Math.max(op.outWidth,op.outHeight)/op.inSampleSize>800)op.inSampleSize*=2;
            Bitmap b=BitmapFactory.decodeByteArray(raw,0,raw.length,op);if(b!=null)art.put(song,b);
        }catch(RuntimeException ignored){}
    }
    static void loadCover(Context context,Song song,String uri){
        if(art.get(song)!=null)return;
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{r.setDataSource(context,Uri.parse(uri));cover(r,song);}catch(Exception ignored){}finally{try{r.release();}catch(Exception ignored){}}
    }
    static Song read(Context ctx,Uri u)throws Exception{
        if(!"content".equals(u.getScheme()))throw new IOException();
        ContentResolver cr=ctx.getContentResolver();
        String file=name(cr,u);if(file.toLowerCase(Locale.ROOT).endsWith(".ncm"))throw new IOException();
        String title=file.replaceFirst("\\.[^.]{1,7}$",""),artist="",album="";
        if(title.contains(" - ")){String[] parts=title.split(" - ",2);artist=parts[0];title=parts[1];}
        MediaMetadataRetriever r=new MediaMetadataRetriever();MediaExtractor ex=new MediaExtractor();
        try{
            ex.setDataSource(ctx,u,null);MediaFormat form=null;String codec=null;
            for(int k=0;k<ex.getTrackCount();k++){
                MediaFormat f=ex.getTrackFormat(k);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){form=f;codec=mime;break;}
            }
            if(form==null||ex.getDrmInitData()!=null)throw new IOException();
            r.setDataSource(ctx,u);
            title=value(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),title);
            artist=value(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),artist);
            album=value(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),album);
            int ms=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            int kbps=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE))/1000;
            int rate=fmt(form,MediaFormat.KEY_SAMPLE_RATE),bits=fmt(form,"bits-per-sample");
            if(android.os.Build.VERSION.SDK_INT>=31&&bits==0)bits=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE));
            Song song=new Song(title,artist,album,ms,-1,Library.LOCAL);
            if("audio/mpeg".equals(codec)&&(!file.toLowerCase(Locale.ROOT).endsWith(".mp3")||ex.getTrackCount()!=1))codec="audio/mp3-track";
            song.files.add(new FileRef(u.toString(),codec,rate,bits,kbps));
            cover(r,song);
            try{cr.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            return song;
        }finally{try{r.release();}catch(Exception ignored){}ex.release();}
    }
    static List<Song> readList(Context ctx,Uri u,int origin)throws Exception{
        if(!"content".equals(u.getScheme()))throw new IOException();
        try(InputStream input=ctx.getContentResolver().openInputStream(u);ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            byte[] chunk=new byte[8192];int n;
            while((n=input.read(chunk))!=-1){
                buffer.write(chunk,0,n);if(buffer.size()>3*1024*1024)throw new IOException("CSV 超过 3 MB");
            }
            return Library.parse(new String(buffer.toByteArray(),StandardCharsets.UTF_8),origin);
        }
    }
    static final class Copy {
        final String file,uri;
        Copy(Song s,int n){
            String base=(s.artist.isEmpty()?"":s.artist+" - ")+s.name;
            base=base.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").trim();
            if(base.length()>63)base=base.substring(0,63);
            file=String.format(Locale.ROOT,"%04d %s.mp3",n,base);uri=s.exportable().uri;
        }
    }
    static String export(ContentResolver cr,Uri tree,List<Copy> copies)throws Exception{
        String id=DocumentsContract.getTreeDocumentId(tree);
        Uri root=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        Set<String> seen=new HashSet<>();
        try(Cursor c=cr.query(children,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext())if(c.getString(0)!=null)seen.add(c.getString(0).toLowerCase(Locale.ROOT));
        }
        int ok=0,skipped=0,bad=0;
        byte[] buf=new byte[65536];
        for(Copy item:copies){
            if(!seen.add(item.file.toLowerCase(Locale.ROOT))){skipped++;continue;}
            Uri dest=null;
            try{
                try(InputStream in=cr.openInputStream(Uri.parse(item.uri))){
                    if(in==null)throw new IOException();
                    dest=DocumentsContract.createDocument(cr,root,"audio/mpeg",item.file);
                    if(dest==null)throw new IOException();
                    try(OutputStream out=cr.openOutputStream(dest,"w")){
                        if(out==null)throw new IOException();
                        int count;long total=0;
                        while((count=in.read(buf))!=-1){out.write(buf,0,count);total+=count;}
                        if(total==0)throw new IOException();
                    }
                }
                ok++;
            }catch(Exception e){
                bad++;
                if(dest!=null)try{DocumentsContract.deleteDocument(cr,dest);}catch(Exception ignored){}
            }
        }
        return "复制 "+ok+" 首，跳过 "+skipped+" 首，失败 "+bad+" 首";
    }
    /** A user-picked document tree; writes are streamed and verified against the source size. */
    static final class Tree {
        final ContentResolver cr;
        final Uri root,children;
        final Set<String> names=new HashSet<>();
        Tree(ContentResolver resolver,Uri tree)throws Exception{
            cr=resolver;
            String id=DocumentsContract.getTreeDocumentId(tree);
            root=DocumentsContract.buildDocumentUriUsingTree(tree,id);
            children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
            try(Cursor c=cr.query(children,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
                if(c==null)throw new IOException("无法读取目标文件夹");
                while(c.moveToNext())if(c.getString(0)!=null)names.add(c.getString(0).toLowerCase(Locale.ROOT));
            }
        }
        boolean contains(String name){return names.contains(name.toLowerCase(Locale.ROOT));}
        boolean containsBase(String base){
            String key=base.toLowerCase(Locale.ROOT);
            for(String ext:new String[]{".mp3",".flac",".m4a",".ogg",".wav"})if(names.contains(key+ext))return true;
            return false;
        }
        String unique(String base,String ext){
            String name=base+"."+ext;int n=1;
            while(names.contains(name.toLowerCase(Locale.ROOT)))name=base+" ("+(n++)+")."+ext;
            return name;
        }
        Uri write(String name,String mime,File source)throws Exception{
            Uri dest=null;
            try{
                dest=DocumentsContract.createDocument(cr,root,mime,name);
                if(dest==null)throw new IOException("无法创建目标文件");
                try(InputStream in=new FileInputStream(source);OutputStream out=cr.openOutputStream(dest,"w")){
                    if(out==null)throw new IOException("无法写入目标文件");
                    byte[] buf=new byte[65536];int n;long total=0;
                    while((n=in.read(buf))>0){out.write(buf,0,n);total+=n;}
                    if(total!=source.length())throw new IOException("文件写入不完整");
                }
                names.add(name.toLowerCase(Locale.ROOT));
                return dest;
            }catch(Exception e){
                if(dest!=null)try{DocumentsContract.deleteDocument(cr,dest);}catch(Exception ignored){}
                throw e;
            }
        }
    }
}
