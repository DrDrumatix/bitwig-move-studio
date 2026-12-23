package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Arrays;

/** Resolve the Record tap on release. Route selector chords on their first press. */
final class TrackArm {
    static final int RED=127, TAP_MS=500;
    private final boolean[] captured=new boolean[20];
    private boolean held,used;
    private long started,until;
    boolean shiftedAtPress,sessionAtPress,takeAtPress;
    private SettableEnumValue arrangeLights,mixLights,lights;
    private boolean redPhase=true;
    void update(long now,boolean mix){
        lights=mix?mixLights:arrangeLights;
        redPhase=(now/500)%2==0;
    }
    void bind(Preferences prefs){
        String[] options={"Flash","Steady red","Hold Record"};
        arrangeLights=prefs.getEnumSetting("Arrange arm lights","6  Launcher",options,"Steady red");
        mixLights=prefs.getEnumSetting("Mix arm lights","6  Launcher",options,"Steady red");
        arrangeLights.markInterested();mixLights.markInterested();
    }
    int lamp(Track t,int normal){
        if(ClipWindow.mixerOnly(t))return held?0:normal;
        String mode=lights==null?"Hold Record":lights.get();
        return lamp(normal,mode,held,redPhase,t.arm().get());
    }
    static int lamp(int normal,String mode,boolean held,boolean redPhase,boolean armed){
        if(!held && "Hold Record".equals(mode))return normal;
        if(!armed)return held?124:normal;
        return "Flash".equals(mode) && !redPhase?normal:RED;
    }
    private Track target;
    private String id;
    boolean held(){return held;}
    void reset(){forget();held=used=false;target=null;Arrays.fill(captured,false);}
    void press(long now){
        if(held)return;
        forget();held=true;used=false;started=now;target=null;
    }
    void cancelTap(){if(held)used=true;}
    boolean release(long now){
        if(!held)return false;
        held=false;
        return !used && now-started<TAP_MS;
    }
    static int index(int status,int number){
        if(status==0xb0)return TrackButtons.slot(number);
        int i=number-MixSteps.FIRST;
        return (status==0x90 || status==0x80) && i>=0 && i<16?4+i:-1;
    }
    static int column(int index,boolean mixSession,int half){
        if(index<0)return -1;
        if(mixSession)return index>=4 && index<20 && index%2==0?(index-4)/2:-1;
        return index<4?half+index:-1;
    }
    private Track first;
    private String firstId;
    private int key;
    private long start;
    private boolean released;
    void forget(){first=null;released=false;}
    boolean doubleTap(int status,int number,int value,boolean mixSession,int half,Track[] tracks,boolean enabled,long now){
        int i=index(status,number);
        if(status==0x80 || value==0){
            if(first!=null && i==key)released=true;
            return false;
        }
        if(status!=0x90 && status!=0xb0)return false;
        int col=column(i,mixSession,half);
        if(!enabled || held || col<0 || col>=tracks.length || !tracks[col].exists().get()){
            forget();return false;
        }
        Track t=tracks[col];
        if(ClipWindow.mixerOnly(t)){forget();return false;}
        String channel=t.channelId().get();
        if(t==first && i==key && channel.equals(firstId) && now-start<=350){
            if(!released)return true;
            forget();target=t;id=channel;until=OledNotice.expires(now);
            t.arm().set(true);
            return true;
        }
        first=t;firstId=channel;key=i;start=now;released=false;
        return false;
    }
    boolean intercept(int status,int number,int value,boolean mixSession,int half,Track[] tracks,boolean ready,long now){
        int index=index(status,number);
        if(index<0)return false;
        if(status==0x80 || value==0){
            boolean consumed=captured[index];captured[index]=false;return consumed;
        }
        if(captured[index])return true;
        if(!held)return false;
        captured[index]=true;used=true;
        int col=column(index,mixSession,half);
        if(!ready || col<0 || col>=tracks.length || !tracks[col].exists().get())return true;
        if(ClipWindow.mixerOnly(tracks[col]))return true;
        target=tracks[col];id=target.channelId().get();
        target.arm().toggle();until=OledNotice.expires(now);
        return true;
    }
    SlotSelection.Face face(long now,boolean mixSession){
        if(target!=null && (held || now<until) && target.exists().get() && id.equals(target.channelId().get())){
            return new SlotSelection.Face("T"+(target.position().get()+1),Readout.clean(target.name().get()),
                target.arm().get()?"ARMED":"DISARMED","TRACK ARM");
        }
        if(held && now-started>=180)return new SlotSelection.Face("RECORD","TRACK ARM",
            mixSession?"ODD STEPS":"TRACK BUTTONS","RED = ARMED");
        return null;
    }
    void dismissNotice(){until=0;}
}
