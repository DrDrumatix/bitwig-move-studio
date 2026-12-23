package movestudio;

import com.bitwig.extension.controller.api.*;

/** Scan forwards on the cursor track, independent of the visible Session bank. */
final class EmptySlotCopy {
    static final int SIZE=32;
    private final ClipLauncherSlotBank bank;
    private final ClipLauncherSlot[] cells=new ClipLauncherSlot[SIZE];
    private final Project project;
    private final LauncherCursorSlot source;
    private final StringValue trackId;
    private String originalTrack;
    private boolean restoring,added;
    private int original,next,count,requested=-1,candidate=-1;
    private boolean running,appending,sent;
    private long deadline,after;
    private String name;
    boolean prepareOnly;
    int destination=-1;

    EmptySlotCopy(CursorTrack track,Project project,LauncherCursorSlot source){
        this.project=project;this.source=source;
        trackId=track.channelId();trackId.markInterested();
        bank=track.clipLauncherSlotBank();
        bank.scrollPosition().markInterested();bank.itemCount().markInterested();
        for(int i=0;i<SIZE;i++){
            var s=cells[i]=(ClipLauncherSlot)bank.getItemAt(i);
            s.name().markInterested();s.sceneIndex().markInterested();s.exists().markInterested();
            s.hasContent().markInterested();s.isRecording().markInterested();s.isRecordingQueued().markInterested();
        }
    }
    void start(int scene,String title,long now){
        destination=-1;
        originalTrack=trackId.get();original=scene;restoring=added=false;
        name=title;next=scene+1;count=bank.itemCount().get();
        requested=candidate=-1;appending=sent=false;running=true;
        deadline=now+3000;after=now;
    }
    boolean running(){return running;}
    void cancel(){running=false;}
    private SlotSelection.Face finish(String text,String footer){
        running=false;
        return new SlotSelection.Face("S"+(next+1),name,text,footer);
    }
    SlotSelection.Face advance(boolean same,long now){
        if(!running)return null;
        if(!originalTrack.equals(trackId.get()) || now>deadline || next>count)return finish(sent?"CHECK COPY":"COPY CANCELLED","CHECK LAUNCHER");
        if(now<after)return null;
        int actual=bank.itemCount().get();
        if(appending){
            if(actual==count)return null;
            if(actual!=count+1)return finish("COPY CANCELLED","SCENES CHANGED");
            // Bitwig focuses the new scene, invalidating the Launcher cursor.
            int start=bank.scrollPosition().get();
            if(original<start || original>=start+SIZE){
                if(requested!=original){
                    requested=original;bank.scrollPosition().set(Math.min(original,Math.max(0,actual-SIZE)));
                    after=now+100;
                }
                return null;
            }
            var from=cells[original-start];
            if(from.sceneIndex().get()!=original || !from.hasContent().get() || SessionEdits.busy(from)
                || !Readout.clean(from.name().get()).equals(name))return finish("COPY CANCELLED","CHECK SOURCE");
            count=actual;appending=false;added=true;requested=-1;
            from.select();restoring=true;after=now+100;return null;
        }
        if(restoring && !same)return null;
        restoring=false;
        if(!same && !sent)return finish("COPY CANCELLED","SOURCE CHANGED");
        if(actual!=count)return finish("COPY CANCELLED","SCENES CHANGED");
        if(next==count){
            if(added)return finish("COPY CANCELLED","SLOT CHANGED");
            appending=true;project.createScene();after=now+180;return null;
        }
        int left=bank.scrollPosition().get();
        if(next<left || next>=left+SIZE){
            if(requested!=next){
                requested=next;bank.scrollPosition().set(Math.max(0,Math.min(next,count-SIZE)));
                after=now+100;
            }
            return null;
        }
        while(next<count && next<left+SIZE){
            var cell=cells[next-left];
            if(!cell.exists().get() || cell.sceneIndex().get()!=next)return null;
            if(sent){
                if(!cell.hasContent().get() || !Readout.clean(cell.name().get()).equals(name))return null;
                cell.select();
                return finish("CLIP COPIED","UNDO TO RESTORE");
            }
            if(!cell.hasContent().get() && !SessionEdits.busy(cell)){
                // Recheck after another host update before using a replacement insertion point.
                if(candidate!=next){candidate=next;after=now+45;return null;}
                if(prepareOnly){
                    destination=next;cell.select();
                    return finish("SELECTING","CHECKING SLOT");
                }
                cell.replaceInsertionPoint().copySlotsOrScenes(source);
                sent=true;after=now+40;return null;
            }
            if(added)return finish("COPY CANCELLED","SLOT OCCUPIED");
            next++;
        }
        deadline=now+3000;
        return null;
    }
}
