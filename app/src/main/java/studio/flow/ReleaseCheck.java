package studio.flow;
import android.content.Context;
import android.content.pm.*;
import android.net.Uri;
import java.io.*;
import java.util.Arrays;

/** Read-only check of a user-selected APK. No install permission, tokens or network. */
final class ReleaseCheck {
    static String inspect(Context app,Uri uri){
        File tmp=null;
        try{
            tmp=File.createTempFile("check-",".apk",app.getCacheDir());
            try(InputStream in=app.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[32768];int n,total=0;
                while((n=in.read(b))>0){
                    if((total+=n)>134217728)return "安装包超过 128 MB";
                    out.write(b,0,n);
                }
            }
            PackageManager pm=app.getPackageManager();
            int flag=PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo current=pm.getPackageInfo(app.getPackageName(),flag);
            PackageInfo next=pm.getPackageArchiveInfo(tmp.getPath(),flag);
            if(next==null||!app.getPackageName().equals(next.packageName))return "请选择商隐音乐 APK";
            if(next.signingInfo==null||!Arrays.equals(current.signingInfo.getApkContentsSigners(),next.signingInfo.getApkContentsSigners()))
                return "签名不一致，请勿安装";
            return "签名一致 · "+next.versionName+(next.getLongVersionCode()>current.getLongVersionCode()?" 可更新":" 非新版");
        }catch(Exception ex){return "请检查文件是否完整";}
        finally{if(tmp!=null)tmp.delete();}
    }
}
