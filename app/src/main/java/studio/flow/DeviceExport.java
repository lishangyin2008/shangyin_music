package studio.flow;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;

/** Only resumes partial documents created by this app inside the user-selected directory. */
final class DeviceExport {
    private final ContentResolver resolver;
    private final SharedPreferences pending;
    private final Uri tree,root;
    private final Set<String> names=new HashSet<>();
    private final Map<String,Uri> partials=new HashMap<>();
    private final byte[] block=new byte[65536],compare=new byte[65536];
    DeviceExport(Context app,Uri folder)throws IOException{
        tree=folder;resolver=app.getContentResolver();
        pending=app.getSharedPreferences("otg-progress",Context.MODE_PRIVATE);
        String id=DocumentsContract.getTreeDocumentId(tree);
        root=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        try(Cursor c=resolver.query(children,new String[]{Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext()){
                String name=c.getString(0);
                if(name==null)continue;
                names.add(name.toLowerCase(Locale.ROOT));
                if(name.startsWith("shangyin-")&&name.endsWith(".part"))
                    partials.put(name,DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(1)));
            }
        }
    }
    private long checkPrefix(InputStream src,Uri dest)throws IOException{
        long count=0;
        try(InputStream in=resolver.openInputStream(dest)){
            if(in==null)throw new IOException();
            int n;
            while((n=in.read(block))>0){
                for(int pos=0;pos<n;){
                    int r=src.read(compare,pos,n-pos);
                    if(r<=0)throw new EOFException();pos+=r;
                }
                for(int j=0;j<n;j++)if(compare[j]!=block[j])throw new IOException("源文件已更改");
                count+=n;
            }
        }
        return count;
    }
    private boolean renameSupported(Uri dest){
        try(Cursor c=resolver.query(dest,new String[]{Document.COLUMN_FLAGS},null,null,null)){
            return c!=null&&c.moveToFirst()&&(c.getInt(0)&Document.FLAG_SUPPORTS_RENAME)!=0;
        }catch(Exception ex){return false;}
    }
    private long transfer(Uri src,Uri dest,boolean resume)throws IOException{
        try(InputStream in=resolver.openInputStream(src)){
            if(in==null)throw new IOException();
            long total=resume?checkPrefix(in,dest):0;
            try(OutputStream out=resolver.openOutputStream(dest,total==0?"w":"wa")){
                if(out==null)throw new IOException();
                int n;while((n=in.read(block))>0){out.write(block,0,n);total+=n;}
            }
            if(total<=0)throw new IOException();
            if(resume)try(InputStream verify=resolver.openInputStream(src)){
                if(verify==null||checkPrefix(verify,dest)!=total||verify.read()!=-1)throw new IOException();
            }
            return total;
        }
    }
    private void removeOwn(Uri file){
        if(file!=null)try{DocumentsContract.deleteDocument(resolver,file);}catch(Exception ignored){}
    }
    String write(List<Files.Copy> copies){
        int success=0,skipped=0,failed=0,continued=0;
        for(Files.Copy item:copies){
            String name=item.file.toLowerCase(Locale.ROOT);
            if(names.contains(name)){skipped++;continue;}
            String key=tree+"|"+item.uri+"|"+item.file;
            String partName=pending.getString(key,"");
            Uri part=partials.get(partName);
            boolean resume=part!=null;
            Uri src=Uri.parse(item.uri);
            try{
                if(!resume){
                    partName="shangyin-"+UUID.randomUUID()+".part";
                    try{part=DocumentsContract.createDocument(resolver,root,"application/octet-stream",partName);}
                    catch(FileNotFoundException|UnsupportedOperationException e){part=null;}
                    if(part!=null&&!renameSupported(part)){removeOwn(part);part=null;}
                }
                if(part==null){
                    Uri direct=DocumentsContract.createDocument(resolver,root,"audio/mpeg",item.file);
                    if(direct==null)throw new IOException();
                    try{transfer(src,direct,false);}catch(Exception e){removeOwn(direct);throw e;}
                }else{
                    pending.edit().putString(key,partName).commit();
                    try{transfer(src,part,resume);}
                    catch(IOException e){
                        if(!resume)throw e;
                        // A provider may ignore append mode. Start a new document after a mismatched prefix.
                        Uri fresh=DocumentsContract.createDocument(resolver,root,"audio/mpeg",item.file);
                        if(fresh==null)throw e;
                        try{transfer(src,fresh,false);}catch(Exception err){removeOwn(fresh);throw err;}
                        pending.edit().remove(key).apply();
                        names.add(name);success++;continue;
                    }
                    if(DocumentsContract.renameDocument(resolver,part,item.file)==null)throw new IOException();
                    if(resume)continued++;
                }
                pending.edit().remove(key).apply();
                names.add(name);success++;
            }catch(Exception e){failed++;}
        }
        return "已复制 "+success+" 首，续传 "+continued+"，跳过 "+skipped+"，失败 "+failed;
    }
}
