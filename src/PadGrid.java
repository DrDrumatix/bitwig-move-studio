package movestudio;

import java.util.Arrays;
import java.util.List;

/** Physical 8x4 grid, bottom-left first. One note owner per pad, including across layout changes. */
final class PadGrid {
    static final int FIRST=68, COUNT=32, BASE=48, CHROMATIC_BASE=36;
    static final int OFF=0, NEUTRAL=121, BRIGHT=122, DIM=124, SOFT=119, MEDIUM=123, HELD=120;
    static final String IN_KEY="In-Key", CHROMATIC="Chromatic", PIANO="Piano";
    static final String DRUMS="Drums";
    static final List<String> LAYOUTS=List.of(IN_KEY,CHROMATIC,PIANO,DRUMS);
    // Full four-row windows at the range limits, aligned to Bitwig's C1 bank elsewhere.
    private static final int[] DRUM_STARTS={0,4,20,36,52,68,84,100,112};
    private static final int DRUM_HOME=3;
    private int bank=DRUM_HOME;
    private final int[] drumLights=new int[16];
    private boolean split;
    boolean split(){return split && !drums();}
    void split(boolean on){
        if(!drums() && on!=split){silence();split=on;}
    }
    boolean drums(){return DRUMS.equals(layout);}
    int drumStart(){return DRUM_STARTS[bank];}
    static int drumSlot(int pad){return pad%8<4?4*(pad/8)+pad%8:-1;}
    void drumLight(int slot,int colour){drumLights[slot]=colour;}
    void clearDrums(){Arrays.fill(drumLights,OFF);}
    int loaded(){int count=0;for(int c:drumLights)if(c!=OFF)count++;return count;}
    // Black keys sit above the white key immediately to their right on a keyboard.
    private static final int[] PIANO_OFFSETS={0,2,4,5,7,9,11,12, -1,1,3,-1,6,8,10,-1};
    private final int[] octaves=new int[LAYOUTS.size()];
    private String layout=IN_KEY;
    private int inside=BRIGHT,outside=DIM,pianoOutside=SOFT;
    void insideLight(String name){inside="Normal".equals(name)?NEUTRAL:BRIGHT;}
    void outsideLight(String name){outside="Off".equals(name)?OFF:DIM;}
    void pianoLight(String name){
        pianoOutside=switch(name){case "Off"->OFF;case "Dim"->DIM;case "Medium"->MEDIUM;default->SOFT;};
    }
    interface Sink { void send(int status,int pitch,int value); }
    private final Sink out;
    private int root=-1,mask,octave,degree;
    private final int[] intervals=new int[12];
    private int length;
    private final int[] mapped=new int[COUNT],held=new int[COUNT],pressure=new int[COUNT];
    private final int[] voices=new int[128],sentPressure=new int[128];
    private int down,last=-1,velocity;
    private boolean fullVelocity;
    boolean fullVelocity(){return fullVelocity;}
    void toggleFullVelocity(){fullVelocity=!fullVelocity;}
    PadGrid(Sink out){
        this.out=out;
        Arrays.fill(held,-1);
        Arrays.fill(mapped,-1);
    }
    boolean available(){return drums() || length>0;}
    String layout(){return layout;}
    String nextLayout(int delta){
        int next=LAYOUTS.indexOf(layout)+delta;
        return LAYOUTS.get(Math.max(0,Math.min(LAYOUTS.size()-1,next)));
    }
    void setLayout(String name){
        if(name==null || layout.equals(name) || !LAYOUTS.contains(name))return;
        octaves[LAYOUTS.indexOf(layout)]=octave;
        layout=name;
        octave=octaves[LAYOUTS.indexOf(layout)];
        if(available())align();else Arrays.fill(mapped,-1);
    }
    int pitch(int i){return mapped[i];}
    int octave(){return octave;}
    int degree(){return degree;}
    int heldCount(){return down;}
    String lastHit(){return last<0?"-":note(last)+"  /  MIDI "+last+"  /  vel "+velocity;}
    static String note(int midi){
        return midi<0?"-":BitwigKey.NOTES[midi%12]+(midi/12-2);
    }
    // Piano ends on the eighth white key of the upper pair. The top-right pad is silent.
    private int highestPad(){return drums()?27:PIANO.equals(layout)?23:COUNT-1;}
    String span(){
        return available()?note(mapped[0])+" to "+note(mapped[highestPad()]):"Waiting for key";
    }
    String offset(){
        if(drums())return "DRUMS "+loaded()+"/16";
        return "OCT "+(octave>=0?"+":"")+octave+(degree>0?"  DEG +"+degree:"");
    }
    String header(){
        if(drums())return "DRUMS "+note(drumStart())+"-"+note(drumStart()+15)+" "+loaded()+"/16";
        if(!available())return "WAITING FOR KEY";
        if(PIANO.equals(layout))return "PIANO  "+offset()+"  "+note(mapped[0]);
        if(CHROMATIC.equals(layout))return "CHROM  OCT "+(octave>=0?"+":"")+octave+"  "+note(mapped[0]);
        return offset()+"  "+note(mapped[0]);
    }
    void sync(int newRoot,int newMask){
        if(newRoot==root && newMask==mask)return;
        root=newRoot; mask=newMask; length=0;
        if(root<0 || root>=12 || (mask&1)==0 || (mask&~0xfff)!=0){
            if(!drums())Arrays.fill(mapped,-1);
            return;
        }
        for(int n=0;n<12;n++)if((mask&(1<<n))!=0)intervals[length++]=n;
        if(length<2){length=0;if(!drums())Arrays.fill(mapped,-1);return;}
        if(drums())return;
        align();
    }
    private void align(){
        degree=0;
        while(at(highestPad(),octave,degree)>127)octave--;
        while(at(0,octave,degree)<0)octave++;
        rebuild();
    }
    private int at(int i,int oct,int rotation){
        if(drums()){
            int slot=drumSlot(i);
            return slot<0?-1:drumStart()+slot;
        }
        if(PIANO.equals(layout)){
            int pitch=PIANO_OFFSETS[i%16];
            return pitch<0?-1:BASE+12*(oct+i/16)+pitch;
        }
        if(CHROMATIC.equals(layout))return CHROMATIC_BASE+root+12*oct+intervals[rotation]+i;
        int pos=i%8+rotation;
        return BASE+root+12*(oct+i/8+pos/length)+intervals[pos%length];
    }
    private void rebuild(){
        for(int i=0;i<COUNT;i++)mapped[i]=at(i,octave,degree);
    }
    boolean canShift(int delta,boolean fine){
        if(drums())return !fine && bank+delta>=0 && bank+delta<DRUM_STARTS.length;
        if(!available() || (fine && PIANO.equals(layout)))return false;
        int next=degree+(fine?delta:0);
        int oct=octave+(fine?Math.floorDiv(next,length):delta);
        int deg=Math.floorMod(next,length);
        return at(0,oct,deg)>=0 && at(highestPad(),oct,deg)<=127;
    }
    boolean shift(int delta,boolean fine){
        if(!canShift(delta,fine))return false;
        if(drums()){bank+=delta;clearDrums();rebuild();return true;}
        if(fine){
            int next=degree+delta;
            octave+=Math.floorDiv(next,length);
            degree=Math.floorMod(next,length);
        }else octave+=delta;
        rebuild();
        return true;
    }
    void home(){
        if(drums()){bank=DRUM_HOME;clearDrums();}
        degree=octave=0;
        if(available())align();
    }
    boolean isRoot(int pad){return mapped[pad]>=0 && Math.floorMod(mapped[pad]-root,12)==0;}
    int lamp(int i,int tonic){
        if(held[i]>=0)return HELD;
        if(mapped[i]<0)return OFF;
        if(drums())return drumLights[drumSlot(i)];
        int interval=Math.floorMod(mapped[i]-root,12);
        if(interval==0)return tonic;
        if((mask & (1<<interval))!=0)return inside;
        return PIANO.equals(layout)?pianoOutside:outside;
    }

    // Pin the actual pitch at press time. Remaps affect only subsequent presses.
    // Shared pitches sound once and stop when the last physical owner is lifted.
    void accept(int status,int key,int value){
        int i=key-FIRST;
        if(i<0 || i>=COUNT)return;
        if(status==0x90 && value>0){
            if(held[i]>=0)release(i,0);
            int n=mapped[i];
            if(n<0)return;
            if(fullVelocity)value=127;
            held[i]=n;down++;last=n;velocity=value;
            if(voices[n]++==0)out.send(0x90,n,value);
        }else if(status==0x80 || (status==0x90 && value==0)){
            release(i,value);
        }else if(status==0xa0 && held[i]>=0){
            pressure[i]=value;
            updatePressure(held[i]);
        }
    }
    private void updatePressure(int n){
        int max=0;
        for(int i=0;i<COUNT;i++)if(held[i]==n)max=Math.max(max,pressure[i]);
        if(sentPressure[n]!=max){
            sentPressure[n]=max;
            out.send(0xa0,n,max);
        }
    }
    private void release(int i,int velocity){
        int n=held[i];
        if(n<0)return;
        held[i]=-1;down--;pressure[i]=0;
        if(--voices[n]==0){
            sentPressure[n]=0;
            out.send(0x80,n,velocity);
        }else updatePressure(n);
    }
    void silence(){
        RuntimeException failure=null;
        for(int i=0;i<COUNT;i++){
            try{release(i,0);}catch(RuntimeException ex){if(failure==null)failure=ex;}
        }
        if(failure!=null)throw failure;
    }
}
