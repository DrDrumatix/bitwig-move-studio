package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Arrays;

/** Move's step LEDs are MIDI notes. The CCs at the same addresses light separate icons. */
final class MixSteps {
    interface Lane {
        void press(int step,long now);
        default void release(int step,long now){}
        int lamp(int step);
    }
    interface Selector { void select(int column,long now); }
    static final int FIRST=16, COUNT=16, SELECTED=120, STOP=127;
    static final int MUTE_ORANGE=3, SOLO_YELLOW=8;
    static final int MUTE_HOLD_MS=300, DOUBLE_TAP_MS=250;
    private record Tap(String track,boolean solo,long deadline){}
    private Tap pending;
    private final Project project;
    private String clearMessage="";
    private long clearUntil;
    private boolean muteDown,mixerHeld,soloTap;
    private long muteStart;
    private String tapTrack;
    private int muteLamp=-1,sideHeld;
    private boolean arrangeSolo;
    boolean side(int status,int cc,int v,Track[] bank,boolean arrange,boolean allowed,boolean shift){
        if(status!=176)return false;
        int i=TrackButtons.slot(cc);
        if(i<0)return false;
        int bit=1<<i;
        if((sideHeld&bit)!=0){
            if(v==0)sideHeld&=~bit;
            return true;
        }
        if(!arrange || !muteDown || v==0)return false;
        sideHeld|=bit;
        padChord();
        if(allowed && bank[i].exists().get()){
            if(shift)bank[i].solo().toggle(false);
            else bank[i].mute().toggle();
        }
        return true;
    }
    int sideLight(Track track){
        return arrangeSolo?(track.solo().get()?SOLO_YELLOW:0):(track.mute().get()?MUTE_ORANGE:0);
    }
    private final Track[] tracks;
    private final MidiOut out;
    TrackArm arm;
    private final CursorTrack cursor;
    private final Selector selector;
    private final boolean[] held=new boolean[COUNT];
    private final int[] sent=new int[COUNT];

    MixSteps(Track[] tracks,MidiOut out,CursorTrack cursor,Selector selector,Project project){
        this.project=project;
        this.tracks=tracks;
        this.out=out;
        this.cursor=cursor;
        this.selector=selector;
        Arrays.fill(sent,-1);
        // The bank already watches position, colour and launcher state for all eight columns.
        cursor.exists().markInterested();
        cursor.position().markInterested();
        cursor.channelId().markInterested();
        cursor.mute().markInterested();
        cursor.solo().markInterested();
        for(Track t:tracks){
            t.mute().markInterested();
            t.solo().markInterested();
        }
    }

    String selectedLabel(){
        return cursor.exists().get()?"T"+(cursor.position().get()+1)+" "+Readout.clean(cursor.name().get()):"";
    }
    boolean anyStepDown(){
        for(boolean pressed:held)if(pressed)return true;
        return false;
    }
    void selectOrStop(int i,long now){
        Track t=tracks[i/2];
        if(!t.exists().get())return;
        if(i%2==0)selector.select(i/2,now);
        else if(canStop(t))t.stop();
    }
    private String target(){
        return cursor.exists().get()?cursor.channelId().get():"";
    }
    private void single(){
        Tap tap=pending;
        pending=null;
        if(tap==null || tap.track().isEmpty() || !tap.track().equals(target()))return;
        if(tap.solo())cursor.solo().toggle(false);
        else cursor.mute().toggle();
    }
    // The second down must arrive in time. Wait for its release to distinguish
    // a real second tap from a hold or a step chord, even between LED ticks.
    private final boolean[] mixerKeys=new boolean[COUNT];
    void muteButton(boolean down,boolean shift,long now){
        if(down==muteDown)return;
        if(down){
            advanceMute(now);
            muteDown=true;
            muteStart=now;
            tapTrack=target();
            soloTap=shift;
            mixerHeld=false;
            return;
        }
        boolean tap=!mixerHeld && now-muteStart<MUTE_HOLD_MS;
        boolean solo=soloTap || shift;
        muteDown=mixerHeld=soloTap=false;
        if(!tap || !tapTrack.equals(target())){
            single();
            return;
        }
        if(pending!=null && pending.solo()==solo && pending.track().equals(tapTrack)){
            pending=null;
            if(solo)project.unsoloAll();
            else project.unmuteAll();
            clearMessage=solo?"SOLOS CLEARED":"ALL UNMUTED";
            clearUntil=OledNotice.expires(now);
        }else{
            single();
            pending=new Tap(tapTrack,solo,now+DOUBLE_TAP_MS);
        }
    }
    String message(long now){return now<clearUntil?clearMessage:"";}
    void cancelMute(){
        muteDown=mixerHeld=soloTap=false;
        pending=null;
        clearMessage="";
    }
    void padChord(){
        if(muteDown){pending=null;mixerHeld=true;}
    }
    void shiftPressed(){if(muteDown)soloTap=true;}
    boolean muteDown(){return muteDown;}
    void advanceMute(long now){
        if(pending!=null && !pending.track().equals(target()))pending=null;
        if(muteDown && now-muteStart>=MUTE_HOLD_MS){
            single();
            mixerHeld=true;
        }else if(!muteDown && pending!=null && now>=pending.deadline())single();
    }
    boolean mixerHeld(){return mixerHeld;}
    SlotSelection.Face mixerFace(boolean mix,boolean shifted){
        if(!mixerHeld)return null;
        return new SlotSelection.Face(mix?"MIX":"ARRANGE",shifted?"TRACK SOLO":"TRACK MUTE",
                mix?"ODD STEPS":"TRACK BUTTONS",shifted?"YELLOW":"ORANGE");
    }

    static boolean canStop(Track t){
        return !ClipWindow.mixerOnly(t) && t.isLauncherActive().get() && !t.isStopped().get() && !t.isQueuedForStop().get();
    }

    boolean handle(int status,int note,int velocity,boolean enabled){
        return handle(status,note,velocity,enabled,null,0);
    }
    boolean handle(int status,int note,int velocity,boolean enabled,ShiftShortcuts shifted,long now){
        return handle(status,note,velocity,enabled,shifted,now,null);
    }
    boolean handle(int status,int note,int velocity,boolean enabled,ShiftShortcuts shifted,long now,Lane lane){
        int i=note-FIRST;
        if(i<0 || i>=COUNT || (status!=0x90 && status!=0x80))return false;
        boolean down=status==0x90 && velocity!=0;
        boolean press=down && !held[i];
        boolean release=!down && held[i];
        held[i]=down;
        if(mixerKeys[i]){
            if(!down)mixerKeys[i]=false;
            return true;
        }
        if(lane!=null && muteDown){
            if(press){mixerKeys[i]=true;mixerHeld=true;}
            if(i%2!=0 || !press)return true;
        }
        if(press){
            single();
            if(muteDown)mixerHeld=true;
        }
        // Sample the layer on each rising edge. Either release order is safe.
        if(shifted!=null && !muteDown){
            if(release && lane!=null)lane.release(i,now);
            if(press)shifted.press(i+1,now);
            return true;
        }
        if(lane!=null && !muteDown){
            if(press)lane.press(i,now);
            if(release)lane.release(i,now);
            return true;
        }
        if(enabled && press){
            Track t=tracks[i/2];
            if(!mixerHeld || i%2!=0)selectOrStop(i,now);
            else if(t.exists().get()){
                if(shifted!=null)t.solo().toggle(false); // Additive solo.
                else t.mute().toggle();
            }
        }
        return true;
    }

    void update(boolean online,boolean visible){
        update(online,visible,null);
    }
    void update(boolean online,boolean visible,ShiftShortcuts shifted){
        update(online,visible,shifted,null);
    }
    void update(boolean online,boolean visible,ShiftShortcuts shifted,Lane lane){
        update(online,visible,shifted,lane,true);
    }
    void update(boolean online,boolean visible,ShiftShortcuts shifted,Lane lane,boolean phase){
        update(online,visible,shifted,lane,phase,false);
    }
    void update(boolean online,boolean visible,ShiftShortcuts shifted,Lane lane,boolean phase,boolean arrange){
        arrangeSolo=arrange && shifted!=null;
        if(!online){
            sideHeld=0;
            cancelMute();
            muteLamp=-1;
            Arrays.fill(sent,-1);
            Arrays.fill(held,false);Arrays.fill(mixerKeys,false);
            return;
        }
        if(!visible && !arrange)cancelMute();
        boolean active=(visible || arrange) && cursor.exists().get() &&
            (shifted!=null?cursor.solo().get():cursor.mute().get());
        muteLight(muteDown || active?120:0);
        if(shifted!=null && !muteDown){
            for(int i=0;i<COUNT;i++)led(i,shifted.stepLight(i+1,held[i]));
            return;
        }
        if(lane!=null && (arrange || !mixerHeld)){
            for(int i=0;i<COUNT;i++)led(i,lane.lamp(i));
            return;
        }
        int selected=visible && cursor.exists().get()?cursor.position().get():-1;
        for(int col=0;col<tracks.length;col++){
            Track t=tracks[col];
            boolean show=visible && t.exists().get();
            int left=0,right=0;
            if(show){
                if(mixerHeld){
                    if(shifted!=null)left=t.solo().get()?SOLO_YELLOW:0;
                    else left=t.mute().get()?MUTE_ORANGE:0;
                }else{
                    left=selected>=0 && selected==t.position().get()?SELECTED:0;
                    if(arm!=null)left=arm.lamp(t,left);
                }
                if(!ClipWindow.mixerOnly(t) && t.isQueuedForStop().get())right=phase?STOP:0;
                else if(canStop(t))right=STOP;
            }
            led(2*col,left);
            led(2*col+1,lane!=null && muteDown?0:right);
        }
    }
    // Internal cache token. Channel 10 fades from green to dark grey on Move.
    static final int LOOP_HEAD=128;
    private void led(int i,int value){
        if(sent[i]==value)return;
        if(value==LOOP_HEAD){
            out.sendMidi(0x90,FIRST+i,126);
            out.sendMidi(0x99,FIRST+i,PadGrid.DIM);
        }else out.sendMidi(0x90,FIRST+i,value);
        sent[i]=value;
    }
    // CC 88 and pad note 88 must never share a cache or MIDI status.
    private void muteLight(int value){
        if(muteLamp==value)return;
        out.sendMidi(0xb0,Mapping.MUTE,value);
        muteLamp=value;
    }
    void clear(){
        if(muteLamp>0)muteLight(0);
        for(int i=0;i<COUNT;i++)if(sent[i]>0)led(i,0);
    }
    void dismissNotice(){clearUntil=0;}
}
