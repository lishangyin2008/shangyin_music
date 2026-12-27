package studio.flow;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Only recognizes ordinary unprotected audio containers. */
final class MediaKind {
    static String sniff(File file)throws IOException{
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            byte[] head=new byte[16];
            in.readFully(head);
            return sniff(head,head.length);
        }
    }
    static String sniff(byte[] data,int n){
        String h=new String(data,0,Math.min(n,data.length),StandardCharsets.ISO_8859_1);
        if(h.startsWith("fLaC"))return "flac";
        if(h.startsWith("RIFF")&&h.startsWith("WAVE",8))return "wav";
        if(h.startsWith("ftyp",4))return "m4a";
        if(h.startsWith("OggS"))return "ogg";
        if(h.startsWith("ID3"))return "mp3";
        if(h.length()>1&&(data[0]&255)==255&&(data[1]&224)==224)return (data[1]&6)==0?"aac":"mp3";
        return "";
    }
    static String mime(String ext){
        switch(ext){case "mp3":return "audio/mpeg";case "m4a":return "audio/mp4";default:return "audio/"+ext;}
    }
}
