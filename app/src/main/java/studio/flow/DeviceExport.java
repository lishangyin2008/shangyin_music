package studio.flow;

import android.content.*;
import android.database.Cursor;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;
import studio.flow.ExportPlan.Row;

/** SAF-only writer. Existing final documents are never opened for writing. */
final class DeviceExport implements ExportBatch.Writer {
    private final Context app;
    private final ContentResolver resolver;
    private final SharedPreferences pending;
    private final Uri tree, root, children;
    private final Map<String,Uri> existing=new HashMap<>();
    private boolean indexed;

    DeviceExport(Context app, Uri folder) {
        this.app=app.getApplicationContext();
        tree=folder;
        resolver=app.getContentResolver();
        pending=app.getSharedPreferences("otg-progress",Context.MODE_PRIVATE);
        String id=DocumentsContract.getTreeDocumentId(tree);
        root=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
    }

    private void index(ExportBatch job) throws IOException {
        existing.clear();
        try (Cursor c=resolver.query(children,new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID},null,null,null)) {
            if (c==null) throw new ExportBatch.Disconnected();
            while (c.moveToNext()) {
                job.check();
                if (c.getString(0)!=null)
                    existing.put(c.getString(0).toLowerCase(Locale.ROOT),DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(1)));
            }
            indexed=true;
        } catch (RuntimeException e) { throw new ExportBatch.Disconnected(); }
    }

    private InputStream open(Uri uri) throws IOException {
        InputStream in=resolver.openInputStream(uri);
        if (in==null) throw new FileNotFoundException();
        return in;
    }

    private long size(Uri uri) {
        try (Cursor c=resolver.query(uri,new String[]{Document.COLUMN_SIZE},null,null,null)) {
            if (c!=null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (RuntimeException ignored) {}
        return -1;
    }

    private boolean canRename(Uri uri) {
        try (Cursor c=resolver.query(uri,new String[]{Document.COLUMN_FLAGS},null,null,null)) {
            return c!=null && c.moveToFirst() && (c.getInt(0)&Document.FLAG_SUPPORTS_RENAME)!=0;
        } catch (RuntimeException ignored) { return false; }
    }

    private void removeOwn(Uri uri) {
        try { DocumentsContract.deleteDocument(resolver,uri); } catch (Exception ignored) {}
    }

    private static boolean plainMp3(File file) throws IOException {
        MediaExtractor extractor=new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            if (extractor.getDrmInitData()!=null) throw new IOException();
            return extractor.getTrackCount()==1 &&
                    "audio/mpeg".equals(extractor.getTrackFormat(0).getString(MediaFormat.KEY_MIME)) &&
                    "mp3".equals(MediaKind.sniff(file));
        } finally { extractor.release(); }
    }

    @Override public boolean write(Row item, ExportBatch job) throws IOException {
        if (!indexed) index(job);
        Uri src=Uri.parse(item.uri);
        if (!"content".equals(src.getScheme())) throw new IOException();
        File input=File.createTempFile("flow-input-",".audio",app.getCacheDir()), output=null;
        try {
            try {
                long length=size(src);
                job.phase("读取",length);
                try (InputStream in=open(src); OutputStream out=new FileOutputStream(input)) {
                    long copied=job.copy(in,out,0,false);
                    if (length>0 && copied!=length) throw new EOFException();
                }
            } catch (SecurityException denied) { throw new IOException(denied); }
            job.check();
            boolean copy="mp3".equals(job.format) && item.mp3 &&
                    (job.kbps==320 || item.kbps>0 && item.kbps<=job.kbps) && plainMp3(input);
            if (!copy) {
                job.phase("转换为 "+job.format.toUpperCase(Locale.ROOT),-1);
                output=AudioTranscoder.convert(input,job.format,job.kbps,item.title,item.artist,item.album,app.getCacheDir(),job.cancelled,job::decoded);
            }
            job.check();
            File audio=copy?input:output;
            if (audio.length()==0) throw new IOException();
            try {
                return publish(item,audio,job);
            } catch (IOException | RuntimeException e) {
                job.check();
                // A disappeared provider may signal FileNotFound, a null cursor, or a binder failure.
                indexed=false;
                index(job);
                throw e;
            }
        } finally {
            input.delete();
            if (output!=null) output.delete();
        }
    }

    private boolean identical(File audio, Uri dest, ExportBatch job) throws IOException {
        long length=size(dest);
        if (length>=0 && length!=audio.length()) return false;
        job.phase("校验",audio.length());
        try (InputStream a=new FileInputStream(audio); InputStream b=open(dest)) {
            return job.compare(a,b,true)==audio.length();
        }
    }

    private boolean publish(Row item, File audio, ExportBatch job) throws IOException {
        String stem=Files.safeName((item.artist.isEmpty()?"":item.artist+" - ")+item.title,60);
        String name=stem+"."+job.format;
        for (int i=2;existing.containsKey(name.toLowerCase(Locale.ROOT));i++) {
            if (identical(audio,existing.get(name.toLowerCase(Locale.ROOT)),job)) return false;
            name=stem+" ("+i+")."+job.format;
        }
        String key=tree+"|"+item.uri+"|"+name;
        String partName=pending.getString(key,"");
        Uri part=partName.matches("shangyin-[a-f0-9-]{36}[.]part")?existing.get(partName):null;
        if (part!=null) {
            try {
                if (transfer(audio,part,true,job)) {
                    finish(part,key,name);
                    return true;
                }
            } catch (IOException e) { job.check(); }
            // A bad prefix or missing append support must never truncate an existing file.
            pending.edit().remove(key).apply();
        }

        partName="shangyin-"+UUID.randomUUID()+".part";
        try { part=DocumentsContract.createDocument(resolver,root,"application/octet-stream",partName); }
        catch (FileNotFoundException | UnsupportedOperationException e) { part=null; }
        if (part!=null && !canRename(part)) { removeOwn(part); part=null; }
        if (part!=null) {
            pending.edit().putString(key,partName).apply();
            if (!transfer(audio,part,false,job)) throw new IOException();
            finish(part,key,name);
        } else {
            Uri direct=DocumentsContract.createDocument(resolver,root,MediaKind.mime(job.format),name);
            if (direct==null) throw new IOException();
            try {
                if (!transfer(audio,direct,false,job)) throw new IOException();
            } catch (IOException | RuntimeException ex) { removeOwn(direct); throw ex; }
            existing.put(name.toLowerCase(Locale.ROOT),direct);
        }
        return true;
    }

    private boolean transfer(File audio, Uri dest, boolean resume, ExportBatch job) throws IOException {
        try (InputStream in=new FileInputStream(audio)) {
            long offset=0;
            if (resume) {
                job.phase("校验断点",audio.length());
                try (InputStream partial=open(dest)) { offset=job.compare(in,partial,false); }
                if (offset<0) return false;
                if (offset==audio.length()) return true;
            }
            job.check();
            job.phase("写入",audio.length()-offset);
            try (OutputStream out=resolver.openOutputStream(dest,resume?"wa":"w")) {
                if (out==null) throw new IOException();
                if (job.copy(in,out,0,true)!=audio.length()-offset) return false;
            }
        }
        return identical(audio,dest,job);
    }

    private void finish(Uri part, String key, String name) throws IOException {
        Uri result=DocumentsContract.renameDocument(resolver,part,name);
        if (result==null) throw new IOException();
        pending.edit().remove(key).apply();
        existing.put(name.toLowerCase(Locale.ROOT),result);
    }
}
