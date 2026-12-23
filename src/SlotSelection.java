package movestudio;

import com.bitwig.extension.controller.api.*;

/** A selected slot can be empty. Confirm the same Launcher cursor used for drum edits. */
final class SlotSelection {
    record Face(String where,String name,String track,String footer){}
    enum Edge { IGNORE, SELECT, PLAY, RELEASE }
    private final LauncherCursorSlot focus;
    private final MixSteps.Selector selectTrack;
    private final boolean[] down=new boolean[32];
    private int pad=-1,scene;
    private String id,where;
    private long requested,until;
    private boolean confirmed;

    SlotSelection(LauncherCursorSlot focus,MixSteps.Selector selectTrack){
        this.focus=focus;
        this.selectTrack=selectTrack;
        focus.name().markInterested();
        focus.track().name().markInterested();
        focus.track().channelId().markInterested();
        focus.sceneIndex().markInterested();
        focus.exists().markInterested();
        focus.hasContent().markInterested();
    }
    Edge edge(int status,int i,int velocity,boolean shift,long now){
        if(status!=0x90 && status!=0x80)return Edge.IGNORE;
        boolean press=status==0x90 && velocity!=0;
        if(down[i]==press)return Edge.IGNORE;
        down[i]=press;
        if(!press){
            if(i==pad)until=OledNotice.expires(now);
            return Edge.RELEASE;
        }
        return shift?Edge.SELECT:Edge.PLAY;
    }
    void select(int i,int column,int sceneIndex,String trackId,String location,ClipLauncherSlot slot,long now){
        pad=i;scene=sceneIndex;id=trackId;where=location;
        requested=now;confirmed=false;
        selectTrack.select(column,now);
        slot.select();
    }
    void dismiss(){pad=-1;}
    void reset(){dismiss();java.util.Arrays.fill(down,false);}
    Face face(long now,String footer){
        if(pad<0)return null;
        if(!down[pad] && now>=until){dismiss();return null;}
        boolean match=focus.exists().get() && focus.sceneIndex().get()==scene &&
                id!=null && !id.isBlank() && id.equals(focus.track().channelId().get());
        if(!match){
            if(confirmed){dismiss();return null;}
            if(now-requested<650)return null;
            return new Face(where,"CHECK SLOT","FOCUS UNCONFIRMED",footer);
        }
        confirmed=true;
        String name=focus.hasContent().get()?Readout.clean(focus.name().get()):"EMPTY SLOT";
        if(name.isBlank())name="UNNAMED CLIP";
        return new Face(where,name,Readout.clean(focus.track().name().get()),footer);
    }
}
