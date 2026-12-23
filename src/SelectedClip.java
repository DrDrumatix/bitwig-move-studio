package movestudio;

import com.bitwig.extension.controller.api.*;

/** One unmodified Note-mode tap, or a Shift shortcut, on the selected Launcher slot. */
final class SelectedClip {
    private final LauncherCursorSlot slot;
    private final StringValue selected,kind;
    private final EmptySlotCopy copy;
    private record Target(String track,int scene,String name){}
    private Target pending;
    private int button;
    private long pressed,until;
    private SlotSelection.Face message;
    SelectedClip(LauncherCursorSlot slot,CursorTrack cursor,Project project){
        copy=new EmptySlotCopy(cursor,project,slot);
        this.slot=slot;selected=cursor.channelId();kind=cursor.trackType();kind.markInterested();
        selected.markInterested();slot.track().channelId().markInterested();
        slot.exists().markInterested();slot.isSelected().markInterested();slot.name().markInterested();
        slot.sceneIndex().markInterested();slot.hasContent().markInterested();
        slot.isRecording().markInterested();slot.isRecordingQueued().markInterested();
    }
    private Target target(){
        String id=selected.get();
        if(ClipWindow.mixerOnly(kind.get()) || !slot.exists().get() || !slot.isSelected().get() || !slot.hasContent().get() ||
           slot.sceneIndex().get()<0 || id.isBlank() || !id.equals(slot.track().channelId().get()) ||
           SessionEdits.busy(slot))return null;
        return new Target(id,slot.sceneIndex().get(),slot.name().get());
    }
    void advance(long now){
        if(!copy.running())return;
        var result=copy.advance(pending!=null && pending.equals(target()),now);
        if(result!=null){message=result;until=OledNotice.expires(now);}
    }
    void cancel(){copy.cancel();button=0;pending=null;message=null;}
    SlotSelection.Face face(long now){return now<until?message:null;}
    private void reject(long now){
        message=new SlotSelection.Face("LAUNCHER","NO EDIT","SELECT A STOPPED OR","PLAYING CLIP");until=OledNotice.expires(now);
    }
    void tap(int cc,boolean down,boolean enabled,long now){
        if(!enabled){cancel();return;}
        if(down){
            if(button!=0 || copy.running())return;
            button=cc;pressed=now;pending=target();message=null;return;
        }
        if(cc!=button)return;
        button=0;
        if(now-pressed>=500)return;
        if(pending==null || !pending.equals(target())){reject(now);return;}
        perform(cc,pending,now);
    }
    // index -1 identifies the lower keyboard. address is a pitch or a cursor-relative column.
    void clearSplit(Clip clip,String id,int scene,int index,int address,boolean starts,long now){
        Target t=button==SessionEdits.DELETE?pending:null;
        cancel(); // Also consume empty, blocked and stale gestures before Delete comes up.
        boolean key=index==-1;
        if(t==null || !t.equals(target()) || !t.track.equals(id) || t.scene!=scene ||
                !clip.exists().get() || address<0 || address>=128 || index< -1 || index>=16){
            message=new SlotSelection.Face("SPLIT","NO EDIT","CHECK PAD AND CLIP","");
        }else if(key){
            clip.clearStepsAtY(0,address);
            message=new SlotSelection.Face("S"+(scene+1),PadGrid.note(address),"NOTES CLEARED","WHOLE CLIP");
        }else{
            if(starts)clip.clearStepsAtX(0,address);
            message=new SlotSelection.Face("S"+(scene+1),"STEP "+(index+1),
                starts?"CHORD CLEARED":"EMPTY STEP",starts?"UNDO TO RESTORE":"");
        }
        until=OledNotice.expires(now);
    }
    void clearDrum(Clip clip,boolean ready,String id,int scene,int pitch,String name,long now){
        // Disarm the standalone Delete action even for an empty pad or a stale cursor.
        Target t=button==SessionEdits.DELETE?pending:null;
        cancel();
        if(t==null || !t.equals(target()) || !ready || !t.track.equals(id) || t.scene!=scene ||
                pitch<0 || pitch>127 || !clip.exists().get()){
            message=new SlotSelection.Face("DRUMS","NO EDIT","CHECK PAD AND CLIP","");until=OledNotice.expires(now);
            return;
        }
        for(int channel=0;channel<16;channel++)clip.clearStepsAtY(channel,pitch);
        message=new SlotSelection.Face("S"+(scene+1)+"  "+PadGrid.note(pitch),name,"NOTES CLEARED","");until=OledNotice.expires(now);
    }
    boolean editable(){return target()!=null;}
    private static boolean matches(Target t,Clip clip,boolean midi,String id,int scene){
        return t!=null && midi && clip.exists().get() && scene==t.scene && t.track.equals(id);
    }
    boolean quantisable(Clip clip,boolean midi,String id,int scene){
        return matches(target(),clip,midi,id,scene);
    }
    void quantise(Clip clip,boolean midi,String clipTrack,int clipScene,Quantisation settings,long now){
        cancel();
        Target t=target();
        if(!matches(t,clip,midi,clipTrack,clipScene)){
            message=new SlotSelection.Face("LAUNCHER","NO EDIT","SELECT MIDI CLIP","CHECK TRACK AND SLOT");
        }else{
            boolean apply=settings.factor()>0;
            if(apply)clip.quantize(settings.factor(),settings.beats());
            message=new SlotSelection.Face("S"+(t.scene+1),apply?"QUANTISED":"NO EDIT",settings.summary(),
                t.name.isBlank()?"UNNAMED CLIP":Readout.clean(t.name));
        }
        until=OledNotice.expires(now);
    }
    void doubleLoop(long now){
        cancel();
        Target t=target();
        if(t==null){reject(now);return;}
        perform(0,t,now);
    }
    private void perform(int action,Target t,long now){
        String result;
        switch(action){
            case SessionEdits.COPY -> {copy.start(t.scene,Readout.clean(t.name),now);return;}
            case SessionEdits.DELETE -> {slot.deleteObject();result="CLIP DELETED";}
            default -> {slot.duplicateContent();result="LOOP DOUBLED";}
        }
        String name=Readout.clean(t.name);
        message=new SlotSelection.Face("S"+(t.scene+1),name.isBlank()?"UNNAMED CLIP":name,result,"UNDO TO RESTORE");
        until=OledNotice.expires(now);
    }
    void dismissNotice(){until=0;}
}
