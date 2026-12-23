package movestudio;

import com.bitwig.extension.controller.api.Track;

/** Snapshot the bank on modifier down. A selector press consumes the entire gesture. */
final class TrackEdits {
    private int captured,down;
    boolean selectorDown(){return down!=0;}
    void invalidate(){bank=null;}
    private Track[] bank;
    java.util.function.Supplier<String> coverageIssue=()->null;
    private final String[] ids=new String[8];
    private SlotSelection.Face message;
    private long until;
    void dismiss(){message=null;}
    void reset(){bank=null;down=captured=0;dismiss();}
    SlotSelection.Face face(long now){return now<until?message:null;}
    void begin(Track[] tracks,boolean allowed){
        bank=allowed?tracks:null;
        if(allowed)for(int i=0;i<tracks.length;i++)
            ids[i]=tracks[i].exists().get()?tracks[i].channelId().get():null;
    }
    boolean intercept(int s,int n,int v,boolean mix,boolean drumSteps,SessionEdits edits){
        int key=TrackArm.index(s,n);
        if(key>=0){
            if(s==128 || v==0)down&=~(1<<key);
            else if(!drumSteps && TrackArm.column(key,mix,0)>=0)down|=1<<key;
        }
        if(key>=0 && (captured&(1<<key))!=0){
            if(s==128 || v==0)captured&=~(1<<key);
            return true;
        }
        if(!edits.held() || v==0 || (s!=144 && s!=176))return false;
        if(s==176 && (n==SessionEdits.COPY || n==SessionEdits.DELETE))return false;
        if(drumSteps || TrackArm.column(key,mix,0)<0){bank=null;return false;}
        captured|=1<<key;
        return true;
    }
    void apply(Track[] tracks,int col,boolean allowed,boolean busy,SessionEdits edits,long now){
        boolean copy=edits.copyOnly(),single=copy || edits.deleteOnly();
        edits.cancel();
        boolean stable=bank==tracks && col>=0 && col<tracks.length;
        bank=null;
        Track t=stable?tracks[col]:null;
        String reason=!allowed || !single || !stable?"CHECK BANK":busy?java.util.Objects.requireNonNullElse(coverageIssue.get(),"RECORDING"):
            !t.exists().get()?"NO TRACK":ids[col]==null || ids[col].isBlank() ||
            !ids[col].equals(t.channelId().get())?"TRACK CHANGED":t.isGroup().get()?"GROUP TRACK":ClipWindow.mixerOnly(t)?"MIXER ONLY":"";
        until=OledNotice.expires(now);
        if(!reason.isEmpty()){
            message=new SlotSelection.Face("TRACK",reason,"NO EDIT","");return;
        }
        String name=Readout.clean(t.name().get());
        String where="TRACK "+(1+t.position().get());
        if(copy)t.duplicateObject();else t.deleteObject();
        message=new SlotSelection.Face(where,name,copy?"TRACK DUPLICATED":"TRACK DELETED","UNDO TO RESTORE");
    }
}
