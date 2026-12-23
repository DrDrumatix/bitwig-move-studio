package movestudio;

import java.util.Arrays;
import com.bitwig.extension.controller.api.ColorValue;
import com.bitwig.extension.controller.api.MidiOut;

/** A small set of saturated Move palette entries keeps roots distinct from grey pads. */
final class PadLights {
    DrumSteps sequence;
    private final MidiOut port;
    private final ColorValue color;
    private final int[] previous=new int[128];
    private boolean connected;
    PadLights(MidiOut port,ColorValue color){
        this.port=port; this.color=color;
        color.markInterested();Arrays.fill(previous,-1);
    }
    static int palette(float r,float g,float b){
        int matched=MoveColours.match(r,g,b);
        if(matched!=0)return matched;
        float hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b)),d=hi-lo;
        if(d<0.04)return 16;
        float hue=(r==hi?(g-b)/d:g==hi?2+(b-r)/d:4+(r-g)/d)*60;
        if(hue<0)hue+=360;
        if(hue<12 || hue>=350)return 1;
        if(hue<36)return 3;
        if(hue<68)return 8;
        if(hue<100)return 10;
        if(hue<137)return 13;
        if(hue<177)return 15;
        if(hue<210)return 16;
        if(hue<230)return 17;
        if(hue<250)return 18;
        if(hue<288)return 23;
        return 26;
    }
    // The high bit distinguishes a hardware pulse from a steady palette entry
    // in the cache. Only the low seven bits go to the Move as a colour.
    private static final int PULSE=128;
    static int pulse(int colour){
        int shade=colour>=65 && colour<=116?colour+(colour&1):MoveColours.dim(colour);
        return PULSE|shade;
    }
    void led(int address,int value){
        if(previous[address]==value)return;
        if((value&PULSE)!=0){
            // Move interpolates between white on channel 1 and the shade on channel 10.
            port.sendMidi(0x90,address,PadGrid.BRIGHT);
            port.sendMidi(0x99,address,value&127);
        }else port.sendMidi(address<PadGrid.FIRST?0xb0:0x90,address,value);
        previous[address]=value;
    }
    void show(PadGrid pads,boolean online,boolean fine){
        if(!online){
            if(connected)Arrays.fill(previous,-1);
            connected=false;return;
        }
        connected=true;
        int tonic=palette(color.red(),color.green(),color.blue());
        for(int i=0;i<PadGrid.COUNT;i++)led(PadGrid.FIRST+i,pads.split() && sequence!=null?sequence.melodicLamp(i,tonic):pads.lamp(i,tonic));
        led(Mapping.MINUS,pitchLamp(pads,-1,fine));
        led(Mapping.PLUS,pitchLamp(pads,1,fine));
    }
    private int pitchLamp(PadGrid pads,int dir,boolean fine){
        if(pads.split() && sequence!=null && sequence.melody.step>=0){
            if(sequence.canTranspose(dir,false))return 120;
            return Navigation.light(false,sequence.canTranspose(dir,true));
        }
        return Navigation.light(pads.canShift(dir,fine),false);
    }
    void session(ClipWindow page,long now,boolean record,boolean running){
        connected=true;
        for(int p=0;p<32;p++)led(PadGrid.FIRST+p,page.lamp(p,now,record,running));
        int first=page.firstScene(),count=page.bank.sceneBank().itemCount().get();
        led(Mapping.MINUS,SceneScroll.pageLight(Mapping.MINUS,page.vertical,first,count,page.depth));
        led(Mapping.PLUS,SceneScroll.pageLight(Mapping.PLUS,page.vertical,first,count,page.depth));
    }
    void clear(){
        if(!connected)return;
        for(int i=0;i<PadGrid.COUNT;i++)led(PadGrid.FIRST+i,0);
        led(Mapping.MINUS,0);led(Mapping.PLUS,0);
        led(TrackButtons.LEFT,0);led(TrackButtons.RIGHT,0);
        led(Mapping.BACK,0);led(50,0);led(Mapping.SHIFT,0);
        for(int i=0;i<MixSteps.COUNT;i++)led(MixSteps.FIRST+i,0);
    }
}
