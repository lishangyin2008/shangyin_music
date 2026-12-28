import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Compare high-level regions, avoiding dynamic system bars, per-frame timestamps and theme values. */
class CheckGlass {
    static BufferedImage frame(String path,String name)throws Exception{
        return ImageIO.read(new File(path,name+".png"));
    }
    static int sample(BufferedImage frame,int x,int y){
        double scale=frame.getHeight()/892.0;
        return frame.getRGB((int)(frame.getWidth()/2.0+scale*(x-206)),(int)(scale*y));
    }
    static double distance(BufferedImage a,BufferedImage b){
        long sum=0,n=0;
        for(int y=100;y<615;y+=3)for(int x=34;x<374;x+=3){
            int rgb=sample(a,x,y),other=sample(b,x,y);
            for(int shift=0;shift<24;shift+=8){
                sum+=Math.abs(((rgb>>shift)&255)-((other>>shift)&255));n++;
            }
        }
        return (double)sum/n;
    }
    public static void main(String[] args)throws Exception{
        BufferedImage home=frame(args[0],"home");
        if(args.length==2){
            // Wait for the blue sky and warm clouds of the built-in first card.
            int blue=0,pink=0;
            for(int y=124;y<345;y+=4)for(int x=42;x<330;x+=4){
                int color=sample(home,x,y);
                int r=(color>>16)&255,g=(color>>8)&255,b=color&255;
                if(b>130&&b>r+60)blue++;
                if(r>175&&r>g+20&&b>90)pink++;
            }
            System.out.printf("Home artwork pixels %d %d%n",blue,pink);
            if(blue<90||pink<90)System.exit(1);
            return;
        }
        BufferedImage library=frame(args[0],"library");
        double nav=distance(home,library),open=distance(library,frame(args[0],"player"));
        double close=distance(library,frame(args[0],"closed")),back=distance(home,frame(args[0],"returned"));
        System.out.printf("Page differences %.1f %.1f %.1f %.1f%n",nav,open,close,back);
        double reference=distance(library,frame(args[0],"tapped"));
        System.out.printf("Drag vs tap difference %.1f%n",reference);
        if(nav<18||open<18||close>10||back>10||reference>10)throw new AssertionError("Inspect the swipe sequence");
        double tappedOpen=distance(home,frame(args[0],"tappedPlayer"));
        double tappedClose=distance(home,frame(args[0],"tappedHome"));
        System.out.printf("Mini-player tap and return %.1f %.1f%n",tappedOpen,tappedClose);
        if(tappedOpen<18||tappedClose>10)throw new AssertionError("Mini-player tap or return failed");
        System.out.println("PASS API 35 AGSL and four gesture transitions");
    }
}
