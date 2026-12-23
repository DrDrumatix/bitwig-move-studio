package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Arrays;

/** Track selection always follows Bitwig. Keep CC lights separate from pad notes 68–99. */
final class TrackButtons {
    static final int SIZE=4,TOP=43,LEFT=62,RIGHT=63;
    private final CursorTrack cursor;
    private final Launcher launcher;
    private ClipWindow window;
    private final MidiOut out;
    private final SettableStringValue info;
    private final SettableEnumValue trackLights;
    private final int[] leds={-1,-1,-1,-1};
    private final int[] knobLeds=new int[8];
    // Move indexed colours, in the order of Bitwig's two rows of four indicators.
    private static final int[] TRIANGLES={127,3,7,11,44,20,23,1};
    static int remoteLight(int index,int assigned,boolean vertical,boolean session){
        if(vertical || session || (assigned & (1<<index))==0)return 0;
        return TRIANGLES[index];
    }
    private int previous=-1,wanted=-1;
    private long deadline;
    private String last="";
    TrackButtons(ControllerHost host,CursorTrack cursor,Preferences prefs,Launcher launcher){
        this.launcher=launcher;
        Arrays.fill(knobLeds,-1);
        this.cursor=cursor;
        out=host.getMidiOutPort(0);
        info=Controller.field(prefs,"5  Track remotes","Track buttons");
        String lights="6  Launcher";
        trackLights=prefs.getEnumSetting("Track lights",lights,new String[]{"Dim","Medium","Bright"},"Medium");
        trackLights.markInterested();
    }
    static boolean isArrow(int cc){return cc==LEFT || cc==RIGHT;}
    static int slot(int cc){return cc<=TOP && cc>TOP-SIZE?TOP-cc:-1;}
    static int group(int pos){return Math.max(0,pos)/SIZE*SIZE;}
    static int adjacent(int start,int direction,int count){
        int next=start+SIZE*direction;
        return next>=0 && next<count?next:start;
    }
    // Move palette pairs 1..26 and their dark variants 66,68,...116.
    // https://github.com/charlesvestal/schwung/blob/main/src/shared/constants.mjs
    static int colour(float r,float g,float b,boolean selected){
        if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<.04f)return selected?120:124;
        int bright=PadLights.palette(r,g,b);
        return selected?120:MoveColours.dim(bright);
    }
    // Bitwig includes solos outside this bank and routing exceptions in isMutedBySolo.
    static int trackColour(float r,float g,float b,String normal,boolean muted,boolean solo,boolean excluded,boolean selected){
        if(selected)return 120;
        if(muted || excluded)return PadGrid.DIM;
        int match=MoveColours.match(r,g,b);
        if(match!=0){
            if(!"Dim".equals(normal))return match;
            // Track-only calibration. Grey is reserved for mute on these two swatches.
            return switch(match){case 70->70;case 73->74;default->MoveColours.dim(match);};
        }
        return knobColour(r,g,b,false,normal);
    }
    static int sideColour(int normal,String level){
        // The separate Mix strip does not share its colour with the arm indicator.
        return normal==127 && "Bright".equals(level)?65:MoveColours.idle(normal);
    }
    private int trackColour(Track t,boolean selected){
        ColorValue c=t.color();
        return trackColour(c.red(),c.green(),c.blue(),trackLights.get(),t.mute().get(),t.solo().get(),
                t.isMutedBySolo().get(),selected);
    }
    // Indexed colours, not a linear brightness scale. Match each hue to a lighter tint.
    static int knobColour(float r,float g,float b,boolean selected,String level){
        float hi=Math.max(r,Math.max(g,b)),range=hi-Math.min(r,Math.min(g,b));
        if(selected && level.equals("White"))return 120;
        if(range<.04f)return selected?120:level.equals("Dim")?124:level.equals("Bright")?118:119;
        float hue=(hi==r?(g-b)/range:hi==g?2+(b-r)/range:4+(r-g)/range)*60;
        if(hue<0)hue+=360;
        int bright=hue<10 || hue>=350?1:hue<20?2:hue<38?3:hue<68?8:hue<91?9:
            hue<137?11:hue<161?12:hue<175?14:hue<191?15:hue<216?16:hue<232?17:
            hue<250?18:hue<270?19:hue<288?20:hue<315?21:hue<334?23:24;
        if(!selected)return switch(level){
            case "Dim" -> 64+2*bright;
            case "Medium" -> 63+2*bright;
            default -> bright;
        };
        if(!level.equals("Light tint"))return bright;
        return switch(bright){
            case 1 -> 36;
            case 2,3 -> 37;
            case 8 -> 40;
            case 9 -> 42;
            case 11 -> 43;
            case 12 -> 44;
            case 14,15 -> 46;
            case 16 -> 47;
            case 17 -> 48;
            case 18 -> 50;
            case 19,20 -> 51;
            default -> 52;
        };
    }
    String selectedId(){return cursor.channelId().get();}
    int bank(int cc,long now){
        ClipWindow w=launcher.page();
        int start=w.start();
        if(wanted>=0 || !w.canNavigate(now))return -1;
        int next=cc==LEFT?Math.max(0,start-w.width):start+w.width;
        if(next==start || next>=w.bank.itemCount().get())return -1;
        launcher.scrollTracks(next,now);
        return next;
    }
    boolean handle(int cc,int value,long now,Runnable release){
        int slot=slot(cc);
        boolean page=isArrow(cc);
        if(slot<0 && !page)return false;
        ClipWindow w=launcher.page();
        if(slot>=0 && w.vertical){
            launcher.scene(slot,value,now);
            return true;
        }
        if(value==0 || wanted>=0)return true;
        if(page)bank(cc,now);
        else{
            select(slot,now,release);
        }
        return true;
    }
    void select(int index,long now,Runnable release){
        ClipWindow w=launcher.page();
        if(index<0 || index>=w.width || !launcher.settled(now))return;
        Track t=w.tracks[index];
        if(t.exists().get() && t.position().get()!=wanted && t.position().get()!=cursor.position().get()){
            release.run();
            wanted=t.position().get();deadline=now+700;
            t.selectInEditor();
        }
    }
    boolean switching(long now){
        if(now>=deadline || cursor.position().get()==wanted)wanted=-1;
        return wanted>=0;
    }
    void update(boolean online,long now,int assigned){
        switching(now);
        int pos=cursor.exists().get()?cursor.position().get():-1;
        ClipWindow w=launcher.page();
        int start=w.start();
        if(w!=window || pos!=previous){
            boolean follow=w!=window || pos<start || pos>=start+w.width;
            previous=pos;window=w;
            int target=pos/w.width*w.width;
            if(follow && pos>=0 && pos<w.bank.itemCount().get() && target!=start)launcher.scrollTracks(target,now);
        }
        if(!online){Arrays.fill(leds,-1);Arrays.fill(knobLeds,-1);return;}
        for(int i=0;i<knobLeds.length;i++){
            int value=remoteLight(i,wanted<0?assigned:0,w.vertical,launcher.session());
            if(w.vertical && w.tracks[i].exists().get())value=trackColour(w.tracks[i],false);
            knobLed(i,value);
        }
        StringBuilder line=new StringBuilder();
        for(int i=0;i<SIZE;i++){
            if(i>0)line.append(" | ");
            if(w.vertical){
                line.append(Readout.fit(launcher.rowLabel(i),15));
                led(i,launcher.rowLamp(i,now));
                continue;
            }
            Track t=w.tracks[i];
            int value=0;
            if(t.exists().get()){
                boolean selected=pos>=0 && pos==t.position().get();
                value=launcher.arrangeMixer()?launcher.sideLight(t):launcher.arm.lamp(t,sideColour(trackColour(t,selected),trackLights.get()));
                line.append(selected?"*":"").append(1+start+i).append(" ").append(Readout.fit(t.name().get(),13));
            }else line.append("-");
            led(i,value);
        }
        String text=line.toString();
        if(!text.equals(last)){info.set(Readout.fit(text,79));last=text;}
    }
    private void led(int i,int value){
        if(leds[i]!=value){out.sendMidi(0xb0,TOP-i,value);leds[i]=value;}
    }
    private void knobLed(int i,int value){
        if(knobLeds[i]!=value){out.sendMidi(0xb0,TrackRemotes.FIRST_CC+i,value);knobLeds[i]=value;}
    }
    void clear(){
        for(int i=0;i<SIZE;i++)if(leds[i]>0)led(i,0);
        for(int i=0;i<knobLeds.length;i++)if(knobLeds[i]>0)knobLed(i,0);
    }
    void diagnostics(DiagnosticPanel panel){panel.include(info);}
}
