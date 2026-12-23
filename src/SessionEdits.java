package movestudio;

import com.bitwig.extension.controller.api.*;

/** Hold Copy for one source/destination pair. Never retain a scrolling slot across bank changes. */
final class SessionEdits {
    static final int COPY=60, DELETE=119;
    private boolean copy,delete,blocked;
    private ClipLauncherSlot source;
    private Track sourceTrack;
    private String origin,sourceId;
    private SlotSelection.Face message;
    private long until;
    private final boolean[] down=new boolean[4];

    boolean copyHeld(){return copy;}
    boolean copyOnly(){return copy && !delete && !blocked;}
    boolean deleteHeld(){return delete;}
    boolean deleteOnly(){return delete && !copy && !blocked;}
    boolean held(){return copy || delete;}
    void cancel(){blocked=held();source=null;message=null;java.util.Arrays.fill(down,false);}
    void reset(){copy=delete=false;cancel();java.util.Arrays.fill(down,false);}
    boolean modifier(int cc,int v){
        if(cc!=COPY && cc!=DELETE)return false;
        boolean press=v>0;
        if((cc==COPY?copy:delete)==press)return true;
        if(cc==COPY)copy=press;else delete=press;
        if(press){message=null;blocked|=copy && delete;}
        if(!held())blocked=false;
        if(source!=null)message=null;
        source=null;
        return true;
    }
    SlotSelection.Face face(long now){return now<until?message:null;}
    private void show(String where,String name,String detail,String footer,long now){
        message=new SlotSelection.Face(where,name,detail,footer);
        until=OledNotice.expires(now);
    }
    static boolean busy(ClipLauncherSlot slot){
        return slot.isRecording().get() || slot.isRecordingQueued().get();
    }
    void pad(ClipLauncherSlot slot,String where,Track track,long now){
        if(!held() || blocked)return;
        if(busy(slot)){show(where,"RECORDING","","EDIT BLOCKED",now);return;}
        boolean loaded=slot.hasContent().get();
        String title=Readout.clean(slot.name().get());
        if(title.isBlank())title="UNNAMED CLIP";
        if(delete || source==null){
            if(!loaded){show(where,"EMPTY SLOT","","NO CLIP",now);return;}
            if(delete){
                slot.deleteObject();show(where,title,"CLIP DELETED","UNDO TO RESTORE",now);
            }else{
                source=slot;origin=where;sourceTrack=track;sourceId=track.channelId().get();
                show(where,title,"COPY CLIP","TAP DESTINATION",now);until=Long.MAX_VALUE;
            }
            return;
        }
        ClipLauncherSlot from=source;source=null;blocked=true;
        if(slot==from || !from.hasContent().get() || busy(from) || !sourceId.equals(sourceTrack.channelId().get())){
            show(where,"CANCELLED","","NO CHANGE",now);return;
        }
        String name=Readout.clean(from.name().get());
        slot.replaceInsertionPoint().copySlotsOrScenes(from);
        show(where,name.isBlank()?"UNNAMED CLIP":name,loaded?"CLIP REPLACED":"CLIP COPIED","FROM "+origin,now);
    }
    boolean sceneEdge(int row,boolean press){
        if(down[row]==press)return false;
        down[row]=press;return true;
    }
    void scene(Scene scene,String label,String reason,long now){
        if(!held() || blocked || source!=null || !scene.exists().get())return;
        blocked=true;
        if(reason!=null){show(label,reason,"","EDIT BLOCKED",now);return;}
        if(copy)scene.duplicateObject();else scene.deleteObject();
        show(label,copy?"SCENE COPIED":"SCENE DELETED","ALL TRACKS","UNDO TO RESTORE",now);
    }
    void dismissNotice(){if(until!=Long.MAX_VALUE)until=0;}
}
