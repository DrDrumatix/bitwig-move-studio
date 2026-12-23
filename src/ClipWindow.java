package movestudio;

import com.bitwig.extension.controller.api.*;

/** One Bitwig bank with clip coordinates matching Move's physical 8 by 4 grid. */
final class ClipWindow {
    final boolean vertical;
    final int width,depth;
    final TrackBank bank;
    final Track[] tracks;
    final ClipLauncherSlot[] cells=new ClipLauncherSlot[32];
    ClipWindow(ControllerHost host,boolean vertical){
        this.vertical=vertical;
        width=vertical?8:4;depth=32/width;
        bank=host.createTrackBank(width,0,depth);
        bank.setShouldShowClipLauncherFeedback(!vertical);
        bank.scrollPosition().markInterested();bank.itemCount().markInterested();
        bank.sceneBank().scrollPosition().markInterested();bank.sceneBank().itemCount().markInterested();
        tracks=new Track[width];
        for(int i=0;i<width;i++){
            Track t=tracks[i]=(Track)bank.getItemAt(i);
            t.trackType().markInterested();t.isGroup().markInterested();t.exists().markInterested();t.position().markInterested();t.channelId().markInterested();
            t.name().markInterested();t.color().markInterested();
            t.isMutedBySolo().markInterested();t.isLauncherActive().markInterested();t.isStopped().markInterested();
            t.isQueuedForStop().markInterested();t.arm().markInterested();
        }
        for(int i=0;i<32;i++){
            Track t=tracks[track(i,vertical)];
            ClipLauncherSlot s=cells[i]=(ClipLauncherSlot)t.clipLauncherSlotBank().getItemAt(scene(i,vertical));
            s.sceneIndex().markInterested();s.exists().markInterested();s.isSelected().markInterested();s.hasContent().markInterested();s.name().markInterested();
            s.color().markInterested();s.isPlaying().markInterested();s.isRecording().markInterested();
            s.isPlaybackQueued().markInterested();s.isRecordingQueued().markInterested();s.isStopQueued().markInterested();
        }
    }
    // Move indexes pads from bottom left. Bitwig orders both axes from top left.
    static int track(int pad,boolean vertical){return vertical?pad%8:3-pad/8;}
    static int scene(int pad,boolean vertical){return vertical?3-pad/8:pad%8;}
    // A delayed Bitwig callback must never route a fast selector to the old page.
    // A timeout permits a fresh navigation request, never a write to the previous page.
    private int trackGoal=-1,sceneGoal=-1;
    private long trackDeadline,sceneDeadline;
    void requestBank(int first,long now){
        trackGoal=first;trackDeadline=now+1000;
        bank.scrollPosition().set(first);
    }
    void requestScenes(int first,long now){
        sceneGoal=first;sceneDeadline=now+1000;
        bank.sceneBank().scrollPosition().set(first);
    }
    boolean timedOut(long now){
        return trackGoal>=0 && now>=trackDeadline || sceneGoal>=0 && now>=sceneDeadline;
    }
    boolean canNavigate(long now){return bankConfirmed() || timedOut(now);}
    boolean bankConfirmed(){
        if(!bankAligned())return false;
        trackGoal=sceneGoal=-1;
        return true;
    }
    boolean bankAligned(){
        int t=start(),s=firstScene();
        if(trackGoal>=0 && t!=trackGoal || sceneGoal>=0 && s!=sceneGoal)return false;
        if(trackGoal<0 && sceneGoal<0)return true;
        int count=bank.itemCount().get(),scenes=bank.sceneBank().itemCount().get();
        if(count<=t || scenes<=s)return false;
        for(int i=0;i<Math.min(width,count-t);i++){
            if(!tracks[i].exists().get() || tracks[i].position().get()!=t+i)return false;
        }
        for(int i=0;i<cells.length;i++){
            int col=track(i,vertical),row=scene(i,vertical);
            if(t+col<count && s+row<scenes && !mixerOnly(tracks[col]) && !tracks[col].isGroup().get()
                && (!cells[i].exists().get() || cells[i].sceneIndex().get()!=s+row))return false;
        }
        return true;
    }
    boolean addressed(int pad){
        int col=track(pad,vertical);
        return tracks[col].position().get()==start()+col && cells[pad].exists().get()
            && cells[pad].sceneIndex().get()==firstScene()+scene(pad,vertical);
    }
    int start(){return Math.max(0,bank.scrollPosition().get());}
    int firstScene(){return Math.max(0,bank.sceneBank().scrollPosition().get());}
    static boolean mixerOnly(Track track){return mixerOnly(track.trackType().get());}
    static boolean mixerOnly(String type){return "Effect".equals(type) || "Master".equals(type);}
    String selectedAddress(){
        // Use live Bitwig selection, never the last pad press. Avoid guessing on multi-select.
        int selected=-1;
        for(int i=0;i<cells.length;i++){
            if(!cells[i].isSelected().get() || !valid(i) || !addressed(i))continue;
            if(selected>=0)return "";
            selected=i;
        }
        return selected<0?"":"T"+(1+start()+track(selected,vertical))+" S"+(1+firstScene()+scene(selected,vertical));
    }
    boolean valid(int pad){
        Track t=tracks[track(pad,vertical)];return t.exists().get() && !mixerOnly(t) &&
            firstScene()+scene(pad,vertical)<bank.sceneBank().itemCount().get();
    }
    static int clipLight(boolean content,boolean playing,boolean queued,boolean stopping,
                         boolean recording,boolean armed,int colour,boolean phase){
        if(recording)return 127;
        if(armed)return phase?127:0;
        if(!content)return 0;
        if(stopping)return phase?120:0;
        if(queued)return phase?126:MoveColours.idle(colour);
        if(playing)return PadLights.pulse(colour);
        return MoveColours.idle(colour);
    }
    static int idleColour(float r,float g,float b){
        int matched=MoveColours.match(r,g,b);
        if(matched!=0)return matched;
        if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<0.04f)return 122;
        return 63+2*PadLights.palette(r,g,b);
    }
    static int sessionLight(boolean content,boolean active,boolean queued,boolean stopping,
                            boolean recording,boolean recordQueued,boolean ready,boolean selected,
                            boolean running,int colour,long now){
        if(!content && !recording && !recordQueued && !queued && !stopping){
            if(ready)return 66;
            return selected?PadGrid.MEDIUM:0;
        }
        return clipLight(content,active && running,queued,stopping,recording,recordQueued,colour,(now/220)%2==0);
    }
    int lamp(int pad,long now,boolean record,boolean running){
        if(!valid(pad))return 0;
        ClipLauncherSlot s=cells[pad];ColorValue c=s.color();
        boolean ready=record && tracks[track(pad,vertical)].arm().get();
        return sessionLight(s.hasContent().get(),s.isPlaying().get(),s.isPlaybackQueued().get(),
            s.isStopQueued().get(),s.isRecording().get(),s.isRecordingQueued().get(),ready,
            s.isSelected().get(),running,idleColour(c.red(),c.green(),c.blue()),now);
    }
}
