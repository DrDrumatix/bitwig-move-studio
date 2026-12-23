package movestudio;

import com.bitwig.extension.controller.api.Clip;

/** Edit the selected Launcher clip in absolute bars. No note or slot mutations. */
final class ClipLoop implements MixSteps.Lane {
    record Target(String track,int scene){}
    interface Binding {
        Target target();
        Clip clip();
        double barSize();
        double playingBeat();
        int tint();
        void selectBar(double beat);
    }
    private final Binding binding;
    private final Clip clip;
    private Target target;
    private int playingBar=-1;
    private int base,selected,anchor=-1,last=-1,held;
    private long tapped,settle,warning;
    private double start,length,bar;
    private static final double EPS=1e-6;
    ClipLoop(Binding binding){this.binding=binding;clip=binding.clip();}
    boolean active(){return target!=null;}
    void close(){target=null;anchor=last=-1;held=0;settle=0;warning=0;}
    boolean open(long now){
        close();
        target=binding.target();
        if(target==null){warning=OledNotice.expires(now);return false;}
        sync(now);
        selected=first();base=selected/16*16;
        return active();
    }
    String notice(long now){return now<warning?"SELECT CLIP":null;}
    private int first(){return Math.max(0,(int)Math.floor(start/bar+EPS));}
    private int end(){return (int)Math.ceil((start+length)/bar-EPS);}
    boolean sync(long now){
        if(!active())return false;
        if(!target.equals(binding.target())){close();return false;}
        bar=binding.barSize();
        boolean enabled=clip.isLoopEnabled().get();
        double a=enabled?clip.getLoopStart().get():clip.getPlayStart().get();
        double l=enabled?clip.getLoopLength().get():clip.getPlayStop().get()-a;
        if(now>=settle || (Math.abs(a-start)<EPS && Math.abs(l-length)<EPS)){
            if(!Double.isFinite(a+l) || bar<=0 || l<=0){close();return false;}
            start=a;length=l;settle=0;
        }
        double beat=binding.playingBeat();
        playingBar=beat>=start-EPS && beat<start+length-EPS?(int)Math.floor(beat/bar+EPS):-1;
        return true;
    }
    private void set(double a,double l,boolean range,long now){
        if(!clip.isLoopEnabled().get())clip.isLoopEnabled().set(true);
        if(range)clip.getLoopStart().set(a);
        clip.getLoopLength().set(l);
        if(range || clip.getPlayStart().get()>=a+l-EPS)clip.getPlayStart().set(a);
        start=a;length=l;settle=now+180;
        if(selected<first() || selected>=end())selected=first();
        binding.selectBar(Math.max(start,selected*bar));
    }
    void turn(int delta,boolean fine,long now){
        if(delta==0 || !sync(now))return;
        last=-1;
        double next=Math.max(0.25,length+delta*(fine?0.25:bar));
        if(Math.abs(next-length)>EPS)set(start,next,false,now);
    }
    public void press(int i,long now){
        if(!sync(now) || i<0 || i>=16 || (held&(1<<i))!=0)return;
        held|=1<<i;
        int n=base+i;
        if(anchor>=0){
            selected=Math.min(anchor,n);
            set(selected*bar,(Math.abs(n-anchor)+1)*bar,true,now);
            last=-1;
        }else if(last==n && now-tapped<=320){
            selected=n;set(n*bar,bar,true,now);last=-1;
        }else{
            if(n>=first() && n<end()){
                selected=n;binding.selectBar(Math.max(start,n*bar));
            }
            last=n;tapped=now;
        }
        if(anchor<0)anchor=n;
    }
    public void release(int i,long now){
        held&=~(1<<i);
        if(held==0 || anchor==base+i)anchor=-1;
    }
    boolean canArrow(int dir,boolean shifted){
        if(!active() || held!=0)return false;
        // Shift can reach unused pages to set a new range beyond the existing loop.
        return shifted ? dir>0 || base>0 : dir<0 ? selected>first() : selected+1<end();
    }
    void arrow(int dir,boolean shifted,long now){
        if(!sync(now) || held!=0)return;
        last=-1;
        if(shifted)base=Math.max(0,base+16*dir);
        else{
            selected=Math.clamp(selected+dir,first(),end()-1);
            base=selected/16*16;binding.selectBar(Math.max(start,selected*bar));
        }
    }
    public int lamp(int i){
        int n=base+i;
        if(n==anchor)return 120;
        if(n<first() || n>=end())return PadGrid.DIM;
        if(n==playingBar)return MixSteps.LOOP_HEAD;
        return n==selected?120:binding.tint();
    }
    DrumSteps.Face face(){
        int mask=0;
        for(int i=0;i<16;i++)if(base+i>=first() && base+i<end())mask|=1<<i;
        int whole=(int)Math.floor(length/bar+EPS);
        double parts=(length-whole*bar)*4;
        String fraction=Math.abs(parts-Math.round(parts))<EPS?Long.toString(Math.round(parts)):
            String.format(java.util.Locale.ROOT,"%.2f",parts);
        String value=parts<EPS?whole+(whole==1?" BAR":" BARS"):(whole==0?"":whole+"B +")+fraction+"/16";
        String title="LOOP  S"+(target.scene+1)+"  "+(base+1)+"-"+(base+16);
        String info="START "+(first()+1)+(playingBar<0?"   BAR "+(selected+1):"   PLAY "+(playingBar+1));
        return new DrumSteps.Face(title,value,info,mask,(playingBar<0?selected:playingBar)-base,16);
    }
    void dismissNotice(){warning=0;}
}
