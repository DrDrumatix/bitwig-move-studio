package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.function.BooleanSupplier;

/** Playback source is independent of the visible panel and the transport position. */
final class ArrangerReturn {
    private final Track track;
    private final Transport transport;
    private final BooleanSupplier recording;
    java.util.function.Supplier<String> coverageIssue=()->null;
    private String id,label,owner;
    private boolean pending,all;
    private SlotSelection.Face notice;
    private long until,deadline;
    ArrangerReturn(Track track,Transport transport,BooleanSupplier recording){
        this.track=track;this.transport=transport;this.recording=recording;
        track.channelId().markInterested();track.name().markInterested();track.position().markInterested();
        track.exists().markInterested();track.isGroup().markInterested();track.trackType().markInterested();
        track.isLauncherActive().markInterested();track.isQueuedForReturnToArrangement().markInterested();
        transport.isLauncherActive().markInterested();
    }
    private boolean valid(){
        return track.exists().get() && !track.channelId().get().isBlank() && !track.isGroup().get() && !ClipWindow.mixerOnly(track);
    }
    int idleLamp(long now,boolean hold){
        if(valid() && track.isQueuedForReturnToArrangement().get())return lamp(now);
        return Navigation.light(lamp(now)!=0,hold);
    }
    private boolean available(boolean allowed){
        return allowed && !recording.getAsBoolean();
    }
    int shiftLamp(long now,boolean allowed){
        if(!available(allowed) || coverageIssue.get()!=null)return 0;
        return idleLamp(now,transport.isLauncherActive().get());
    }
    int lamp(long now){
        if(!valid())return 0;
        if(track.isQueuedForReturnToArrangement().get())return (now/200)%2==0?120:0;
        return track.isLauncherActive().get()?120:0;
    }
    private void show(String name,String hint,long now){
        notice=new SlotSelection.Face(label,name,owner,hint);
        until=OledNotice.expires(now);
    }
    private void identify(){
        id=track.channelId().get();
        label="TRACK "+(track.position().get()+1);
        owner=Readout.clean(track.name().get());
    }
    private boolean launcher(){return all?transport.isLauncherActive().get():track.isLauncherActive().get();}
    private void request(boolean global,long now){
        all=global;
        if(all){label="ARRANGE";owner="ALL TRACKS";}
        if(recording.getAsBoolean()){show("RECORDING","FINISH FIRST",now);return;}
        if(!all && !valid()){show("NO RETURN","SELECT A TRACK",now);return;}
        if(!launcher()){show("ARRANGER","ALREADY ACTIVE",now);return;}
        if(all)transport.returnToArrangement();
        else if(!track.isQueuedForReturnToArrangement().get())track.returnToArrangement();
        pending=true;deadline=now+60000;
        show("RETURNING","TO ARRANGER",now);
    }
    private void poll(long now){
        if(!pending)return;
        if(!all && !id.equals(track.channelId().get())){pending=false;notice=null;return;}
        if(!launcher()){pending=false;show("ARRANGER","PLAYBACK SOURCE",now);}
        else if(now>=deadline){pending=false;show("LAUNCHER","CHECK BITWIG",now);}
        else if(!all && track.isQueuedForReturnToArrangement().get())show("QUEUED","TO ARRANGER",now);
    }
    void dismiss(){pending=false;notice=null;}
    SlotSelection.Face face(long now){return now<until?notice:null;}
    private boolean down,waiting;
    private long started;
    void press(long now,boolean allowed){
        if(down)return;
        dismiss();identify();down=true;started=now;waiting=available(allowed);
        String limit=coverageIssue.get();
        if(limit!=null){waiting=false;show(limit,"NO RETURN",now);return;}
        if(!waiting){show(allowed?"RECORDING":"BUSY","FINISH FIRST",now);return;}
        show(valid()?(track.isLauncherActive().get()?"LAUNCHER":"ARRANGER"):"TRACK","HOLD 1S FOR ALL",now);
    }
    private void resolve(long now,boolean released,boolean allowed){
        if(!waiting)return;
        if(!allowed || !id.equals(track.channelId().get()) || recording.getAsBoolean()){
            waiting=false;show("CANCELLED","CHECK TRACK",now);return;
        }
        boolean global=now-started>=1000;
        if(!global && !released)return;
        waiting=false;request(global,now);
    }
    boolean held(){return down;}
    void release(long now,boolean back,boolean allowed){
        resolve(now,true,allowed);
        if(back)down=false;
    }
    void update(long now,boolean online,boolean allowed){
        if(!online){down=waiting=false;dismiss();return;}
        resolve(now,false,allowed);poll(now);
    }
}
