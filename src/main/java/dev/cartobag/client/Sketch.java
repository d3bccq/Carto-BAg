package dev.cartobag.client;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Per-bag vector layer, local to the same world as the terrain cache. */
final class Sketch {
    static final int[] COLORS={0xffff5041,0xffffda44,0xff42eaff,0xfffff5de,0xff231d28};
    private static final int LEGACY=0x43425001, MAGIC=0x43425002, MAX=32768;
    private record Point(double x,double z) {}
    private enum Scope { PENDING, LOCAL, PRINT }
    private static final class Stroke {
        final int color;
        final ArrayList<Point> points;
        Scope scope;
        Stroke(int color,ArrayList<Point> points,Scope scope){
            this.color=color;this.points=points;this.scope=scope;
        }
    }
    private record Edit(Stroke stroke,int index,boolean erased) {}
    private final List<Stroke> strokes=new ArrayList<>();
    private final Deque<Edit> history=new ArrayDeque<>();
    private final Path file;
    private int count;
    private boolean dirty;
    private Stroke current;

    Sketch(Path file) throws IOException {
        this.file=file;
        if(Files.notExists(file))return;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            int version=in.readInt();
            if(version!=MAGIC && version!=LEGACY)throw new IOException("Bad sketch header");
            int n=in.readInt();
            if(n<0 || n>MAX)throw new IOException("Invalid stroke count");
            for(int i=0;i<n;i++){
                int color=in.readUnsignedByte(),size=in.readInt();
                // All old sketches were private. Only explicit opt-ins are printed.
                int flag=version==LEGACY?0:in.readUnsignedByte();
                if(flag>1)throw new IOException("Invalid stroke scope");
                if(color>=COLORS.length || size<1 || size>MAX-count)throw new IOException("Invalid stroke");
                var points=new ArrayList<Point>(size);
                for(int j=0;j<size;j++){
                    double x=in.readDouble(),z=in.readDouble();
                    if(!(Math.abs(x)<=31000000 && Math.abs(z)<=31000000))throw new IOException("Invalid point");
                    points.add(new Point(x,z));
                }
                strokes.add(new Stroke(color,points,flag==1?Scope.PRINT:Scope.LOCAL));
                count+=size;
            }
            if(in.read()!=-1)throw new IOException("Trailing sketch data");
        }
    }

    void save() throws IOException {
        if(!dirty)return;
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"sketch-",".tmp");
        try{
            try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))){
                out.writeInt(MAGIC);
                out.writeInt(strokes.size());
                for(var s:strokes){
                    out.writeByte(s.color);
                    out.writeInt(s.points.size());
                    out.writeBoolean(s.scope==Scope.PRINT);
                    for(var p:s.points){out.writeDouble(p.x);out.writeDouble(p.z);}
                }
            }
            try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            dirty=false;
        }finally{Files.deleteIfExists(tmp);}
    }

    boolean pending(){
        for(var s:strokes)if(s.scope==Scope.PENDING)return true;
        return false;
    }
    void finish(boolean print){
        end();
        for(var s:strokes)if(s.scope==Scope.PENDING)s.scope=print?Scope.PRINT:Scope.LOCAL;
        // An erased pending stroke could still be in undo history. Restoring it
        // is a new edit and will prompt again, never silently publish it.
    }
    void end(){current=null;}

    // Snapshot only approved strokes for the square selected at the time of the click.
    byte[] overlay(int left,int top,int factor,byte[] palette){
        var ink=new byte[128*128];
        boolean any=false;
        for(var s:strokes){
            if(s.scope!=Scope.PRINT)continue;
            var a=s.points.getFirst();
            for(var b:s.points){
                any|=line(ink,(a.x-left)/factor,(a.z-top)/factor,
                        (b.x-left)/factor,(b.z-top)/factor,palette[s.color]);
                a=b;
            }
        }
        return any?ink:null;
    }

    // Walk only the dominant axis inside this 128-pixel tile, even if both
    // endpoints lie outside. Use half-open world bounds at shared map edges.
    private static boolean line(byte[] ink,double x,double y,double u,double v,byte color){
        if(Math.max(x,u)<0 || Math.min(x,u)>=128 || Math.max(y,v)<0 || Math.min(y,v)>=128)return false;
        boolean flip=Math.abs(v-y)>Math.abs(u-x);
        double a=flip?y:x,b=flip?x:y,c=flip?v:u,d=flip?u:v;
        if(a>c){double tmp=a;a=c;c=tmp;tmp=b;b=d;d=tmp;}
        int start=Math.max(0,(int)Math.floor(a)),stop=Math.min(127,(int)Math.floor(c));
        boolean any=false;
        for(int i=start;i<=stop;i++){
            double t=c==a?0:Math.clamp((i+0.5-a)/(c-a),0,1);
            int j=(int)Math.floor(b+t*(d-b));
            if(j<0 || j>=128)continue;
            ink[flip?j+i*128:i+j*128]=color;
            any=true;
        }
        return any;
    }
    private void remember(Edit edit){
        if(history.size()>=128)history.removeFirst();
        history.addLast(edit);
        dirty=true;
    }
    void undo(){
        end();
        var edit=history.pollLast();
        if(edit==null)return;
        if(edit.erased){
            strokes.add(edit.index,edit.stroke);
            count+=edit.stroke.points.size();
        }else{
            strokes.remove(edit.index);
            count-=edit.stroke.points.size();
        }
        dirty=true;
    }

    boolean add(double x,double z,double scale,int color){
        if(current!=null){
            var last=current.points.getLast();
            if(Math.hypot(x-last.x,z-last.z)*scale<1.25)return true;
        }
        if(count>=MAX)return false;
        if(current==null){
            current=new Stroke(color,new ArrayList<>(),Scope.PENDING);
            remember(new Edit(current,strokes.size(),false));
            strokes.add(current);
        }
        current.points.add(new Point(x,z));
        count++;
        return true;
    }

    // Test the segments, not just the captured mouse positions.
    void erase(double x,double z,double scale){
        double best=5/scale;
        int hit=-1;
        for(int i=strokes.size()-1;i>=0;i--){
            var points=strokes.get(i).points;
            Point a=points.getFirst();
            for(Point b:points){
                double dx=b.x-a.x,dz=b.z-a.z,len2=dx*dx+dz*dz;
                double t=len2==0?0:Math.clamp(((x-a.x)*dx+(z-a.z)*dz)/len2,0,1);
                double d=Math.hypot(x-a.x-t*dx,z-a.z-t*dz);
                if(d<best){best=d;hit=i;}
                a=b;
            }
        }
        if(hit>=0){
            var removed=strokes.remove(hit);
            count-=removed.points.size();
            remember(new Edit(removed,hit,true));
        }
    }

    void draw(GuiGraphicsExtractor g,double left,double top,double scale,int w,int h){
        var pose=g.pose();
        for(var s:strokes){
            var start=s.points.getFirst();
            double x=(start.x-left)*scale,y=(start.z-top)*scale;
            for(int i=s.points.size()==1?0:1;i<s.points.size();i++){
                var p=s.points.get(i);
                double u=(p.x-left)*scale,v=(p.z-top)*scale;
                if(Math.max(x,u)>=-2 && Math.min(x,u)<=w+2 && Math.max(y,v)>=-2 && Math.min(y,v)<=h+2){
                    pose.pushMatrix();
                    pose.translate((float)x,(float)y).rotate((float)Math.atan2(v-y,u-x));
                    g.fill(-1,-1,1+(int)Math.round(Math.hypot(u-x,v-y)),1,COLORS[s.color]);
                    pose.popMatrix();
                }
                x=u;y=v;
            }
        }
    }
}
