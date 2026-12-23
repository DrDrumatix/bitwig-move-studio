package movestudio;

import com.bitwig.extension.controller.api.*;

/** Bitwig owns note merging. Only take responsibility for a pass started from Move. */
final class LauncherDub {
    private final Transport transport;
    private final CursorTrack track;
    private final LauncherCursorSlot slot;
    private final Retrigger project;
    private final SettableBooleanValue enabled;
    private boolean owned,confirmed;
    private int scene;
    private String id,where,name;
    private long deadline,until;
    private SlotSelection.Face message;
    LauncherDub(Transport transport,CursorTrack track,LauncherCursorSlot slot,Retrigger project){
        this.transport=transport;this.track=track;track.trackType().markInterested();this.slot=slot;this.project=project;
        enabled=transport.isClipLauncherOverdubEnabled();enabled.markInterested();
        slot.isPlaying().markInterested();slot.isStopQueued().markInterested();
        track.canHoldAudioData().markInterested();track.canHoldNoteData().markInterested();
        track.isQueuedForReturnToArrangement().markInterested();
    }
    boolean owned(){return owned;}
    boolean active(){return owned || enabled.get();}
    private String problem(){
        if(transport.isArrangerRecordEnabled().get())return "ARRANGER REC ON";
        if(ClipWindow.mixerOnly(track))return "MIXER ONLY";
        if(!track.canHoldNoteData().get() || track.canHoldAudioData().get())return "MIDI TRACK ONLY";
        if(!track.arm().get())return "ARM TRACK FIRST";
        if(!slot.exists().get() || !slot.isSelected().get() || !slot.hasContent().get() ||
           scene<0 || id.isBlank() || !id.equals(slot.track().channelId().get()))return "SELECT CLIP";
        if(!transport.isPlaying().get() || !slot.isPlaying().get() || slot.isStopQueued().get()
           || track.isQueuedForReturnToArrangement().get())return "PLAY CLIP FIRST";
        return project.armCheck(id);
    }
    private void show(String text,String footer,long now){
        message=new SlotSelection.Face(where,text,name,footer);
        until=OledNotice.expires(now);
    }
    void tap(long now,boolean blocked){
        if(owned){finish(now,"PASS ENDED");return;}
        if(enabled.get()){
            enabled.set(false);where="LAUNCHER";name="ALL TRACKS";
            show("OVERDUB OFF","BITWIG",now);return;
        }
        scene=slot.sceneIndex().get();id=track.channelId().get();
        where="T"+(track.position().get()+1)+" S"+(scene+1);
        name=Readout.clean(track.name().get());
        String reason=project.coverageIssue();
        if(reason==null)reason=blocked?"FINISH RECORDING":problem();
        if(reason!=null){show("NO OVERDUB",reason,now);return;}
        owned=true;confirmed=false;deadline=now+900;
        enabled.set(true);
        show("STARTING","LAUNCHER",now);
    }
    private void finish(long now,String reason){
        close();show("OVERDUB OFF",reason,now);
    }
    void close(){if(owned)enabled.set(false);owned=false;}
    void update(long now,boolean online){
        if(!owned)return;
        if(!online){finish(now,"DISCONNECTED");return;}
        if(scene!=slot.sceneIndex().get() || !id.equals(track.channelId().get())){
            finish(now,"TARGET CHANGED");return;
        }
        String reason=project.coverageIssue();
        if(reason==null)reason=problem();
        if(reason!=null){finish(now,reason);return;}
        if(enabled.get()){
            if(!confirmed){confirmed=true;show("OVERDUB ON",Readout.clean(slot.name().get()),now);}
        }else if(confirmed){owned=false;show("OVERDUB OFF","BITWIG",now);}
        else if(now>=deadline)finish(now,"CHECK BITWIG");
    }
    void dismiss(){until=0;}
    SlotSelection.Face face(long now){
        if(now<until)return message;
        if(owned && confirmed)return new SlotSelection.Face(where,"OVERDUB ON",name,"SHIFT + RECORD");
        return null;
    }
}
