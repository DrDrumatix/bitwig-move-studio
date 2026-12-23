package movestudio;

import com.bitwig.extension.controller.api.*;

/** Target the actual playing slot, never the previous clip or an entire scene. */
final class Retrigger {
    private final Track[] tracks=new Track[64];
    private final ClipLauncherSlot[][] slots=new ClipLauncherSlot[tracks.length][64];
    private final TrackBank bank;
    Retrigger(ControllerHost host){
        bank=host.createTrackBank(tracks.length,0,slots[0].length,true);
        bank.setShouldShowClipLauncherFeedback(false);
        bank.itemCount().markInterested();bank.sceneBank().itemCount().markInterested();
        for(int i=0;i<tracks.length;i++){
            Track t=tracks[i]=(Track)bank.getItemAt(i);
            t.exists().markInterested();t.isGroup().markInterested();
            t.arm().markInterested();t.channelId().markInterested();
            t.isLauncherActive().markInterested();t.isStopped().markInterested();
            t.isQueuedForStop().markInterested();t.isQueuedForReturnToArrangement().markInterested();
            var row=t.clipLauncherSlotBank();
            for(int j=0;j<slots[i].length;j++){
                var cell=slots[i][j]=(ClipLauncherSlot)row.getItemAt(j);
                cell.isPlaying().markInterested();cell.isRecording().markInterested();
                cell.isRecordingQueued().markInterested();cell.isPlaybackQueued().markInterested();
            }
        }
    }
    static boolean eligible(Track t){
        return t.exists().get() && !t.isGroup().get() && t.isLauncherActive().get() &&
            !t.isStopped().get() && !t.isQueuedForStop().get() && !t.isQueuedForReturnToArrangement().get();
    }
    static boolean fire(ClipLauncherSlot cell){
        if(!cell.isPlaying().get() || SessionEdits.busy(cell) || cell.isPlaybackQueued().get())return false;
        cell.launchWithOptions("none","from_start");
        return true;
    }
    int trackCount(){return Math.min(tracks.length,bank.itemCount().get());}
    int scenes(){return Math.min(slots[0].length,bank.sceneBank().itemCount().get());}
    String armCheck(String id){
        int count=bank.itemCount().get();
        if(count>tracks.length)return "BANK LIMIT";
        boolean found=false;
        for(int i=0;i<count;i++){
            Track t=tracks[i];
            if(!t.exists().get())return "CHECK TRACKS";
            if(!t.arm().get())continue;
            if(found || !id.equals(t.channelId().get()))return "ARM ONE TRACK";
            found=true;
        }
        return found?null:"CHECK ARM";
    }
    // Whole-scene edits can reach outside the eight Mix columns.
    String sceneBlock(int scene){
        int count=bank.itemCount().get();
        if(count>tracks.length || scene>=slots[0].length)return "BANK LIMIT";
        if(count<=0 || scene<0 || scene>=scenes())return "CHECK SCENE";
        for(int i=0;i<count;i++){
            if(!tracks[i].exists().get())return "CHECK TRACKS";
            if(SessionEdits.busy(slots[i][scene]))return "RECORDING";
        }
        return null;
    }
    // Global operations must never interpret an incomplete scan as idle.
    String coverageIssue(){
        int count=bank.itemCount().get(),depth=bank.sceneBank().itemCount().get();
        if(count>tracks.length || depth>slots[0].length)return "BANK LIMIT";
        if(count<0 || depth<0)return "CHECK BANK";
        for(int i=0;i<count;i++)if(!tracks[i].exists().get())return "CHECK TRACKS";
        return null;
    }
    boolean busy(){
        if(coverageIssue()!=null)return true;
        int depth=scenes();
        for(int i=0,n=trackCount();i<n;i++)
            for(int j=0;j<depth;j++)if(SessionEdits.busy(slots[i][j]))return true;
        return false;
    }
    boolean relaunch(){
        if(coverageIssue()!=null)return false;
        boolean fired=false;
        int depth=scenes();
        for(int i=0,n=trackCount();i<n;i++){
            if(!eligible(tracks[i]))continue;
            for(int j=0;j<depth;j++)if(fire(slots[i][j])){fired=true;break;}
        }
        return fired;
    }
}
