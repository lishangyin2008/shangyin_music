package studio.flow;

import java.io.*;
import static studio.flow.FlowTest.check;

final class InteractionTest {
    static void run()throws Exception{
        for(int w:new int[]{350,360,384,412,448}){
            for(int i=0;i<3;i++){
                float finger=22+(w-44)*(i+.5f)/3;
                check(Math.abs(Studio.tabAt(finger,w)-i)<.001f,"finger maps to slot");
            }
            check(Studio.tabAt(-20,w)==0&&Studio.tabAt(w+20,w)==2,"bounds");
        }
        check(Studio.expand(.2f,-91,0),"slow upward pull");
        check(!Studio.expand(.8f,91,0),"slow downward pull");
        check(Studio.expand(.1f,100,-550),"reverse before release");
        check(!Studio.expand(.95f,-100,550),"flick back into dock");
        check(!Studio.expand(.2f,-25,50)&&Studio.expand(.7f,12,20),"short pull settles");
        Library lib=new Library();Studio u=new Studio(lib);
        lib.remember(3);lib.remember(0);
        Preview.screen(u,412,892,1);
        check(u.hits.stream().anyMatch(t->t.key.equals("records")),"home album entry");
        check(u.hits.stream().anyMatch(t->t.key.equals("mix")),"home shuffle retained");
        check(u.hits.stream().filter(t->t.key.startsWith("history:")).count()==2,"home recent");
        check(u.hits.stream().filter(t->t.key.startsWith("tile:")).count()==1,"fill one empty slot");
        u.tabPill=1.65f;u.tabLift=1;u.tabStretch=-12;u.scroll=155;
        Preview.screen(u,412,892,1);
        check(u.at(60,u.mini+20).equals("full"),"no hit through glass");
        check(u.at(65,u.nav+31).equals("tab:0"),"stretch leaves stable targets");
        u.playerOpen=.43f;
        Preview.screen(u,412,892,1);
        check(u.hits.stream().noneMatch(t->t.key.startsWith("tab:")),"no nav during travel");
        u.playerOpen=-1;u.sheet="records";u.sleeves.add(0);
        Preview.screen(u,412,892,1);
        CollectionView c=u.collection;
        check(!c.beginSleeve(u,2),"missing sleeve ignored");
        check(c.beginSleeve(u,0),"pull record");
        c.dragSleeve(64,412);float held=c.drawer.value;
        check(held>.4f&&held<.6f&&!c.stepDrawer(.02f,false)&&c.drawer.value==held,"no drift while held");
        c.releaseSleeve(500,false);
        for(int i=0;i<240;i++)c.stepDrawer(1/120f,false);
        check(c.drawer.value==1&&c.tracks.size()==4,"flick opens");
        c.beginSleeve(u,0);c.dragSleeve(-200,412);c.releaseSleeve(-500,true);c.stepDrawer(.01f,true);
        check(c.drawer.value==1,"cancel restores existing selection");
        c.beginSleeve(u,0);c.dragSleeve(-200,412);c.releaseSleeve(-500,false);c.stepDrawer(.01f,true);
        check(c.tracks.isEmpty()&&c.drawer.value==0,"close frees rows");
        c.beginSleeve(u,0);c.dragSleeve(114,412);c.releaseSleeve(400,true);c.stepDrawer(.01f,true);
        check(c.tracks.isEmpty(),"cancel new sleeve");
        Lyrics.Sheet song=Lyrics.parse("[00:01.00]<00:01.00> A你<00:02.10>世界<00:03.00>!","[00:01.00]line");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        Lyrics.writeCache(out,song);
        Lyrics.Line line=read(bytes).lines.get(0),original=song.lines.get(0);
        check(line.text.equals(original.text)&&line.trans.equals("line"),"cache exact spaces and translation");
        check(line.marks.length==3&&line.marks[1]==2100&&line.offsets[1]==3,"cache word markers");
        for(int ms:new int[]{0,1000,1550,2100,2900,3001,4000})
            check(line.cursor(ms,4000)==original.cursor(ms,4000),"cache cursor");
        bytes.reset();out.writeInt(1);out.writeBoolean(true);out.writeInt(123);out.writeUTF("old");out.writeUTF("");
        check(read(bytes).lines.get(0).text.equals("old"),"legacy cache");
        bytes.reset();out.writeInt(-2);out.writeInt(1);out.writeBoolean(true);out.writeInt(1);out.writeUTF("x");out.writeUTF("");
        out.writeInt(1);out.writeInt(20);out.writeInt(99);
        try{read(bytes);check(false,"reject invalid offset");}catch(IOException expected){check(true,"invalid offset");}
    }
    private static Lyrics.Sheet read(ByteArrayOutputStream bytes)throws IOException{
        return Lyrics.readCache(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }
}
