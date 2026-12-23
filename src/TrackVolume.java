package movestudio;

import com.bitwig.extension.controller.api.*;

/** Temporary Volume destination. Never writes to the locked last-clicked parameter. */
final class TrackVolume {
    private int key=-1;
    private Track track;
    private String id;
    private boolean showing;
    void reset(){key=-1;track=null;showing=false;}
    void invalidate(){track=null;showing=false;}
    boolean release(int status,int number,int value){
        if(key<0 || (status!=0x80 && value!=0) || TrackArm.index(status,number)!=key)return false;
        boolean restore=showing;
        reset();
        return restore;
    }
    void press(int status,int number,int value,boolean mix,int half,Track[] tracks,boolean settled){
        int i=TrackArm.index(status,number);
        int col=TrackArm.column(i,mix,half);
        if(status==0x80 || value==0 || col<0)return;
        key=i;invalidate();
        if(settled && col<tracks.length && tracks[col].exists().get()){
            track=tracks[col];id=track.channelId().get();
        }
    }
    boolean valid(){
        if(track!=null && (!track.exists().get() || !id.equals(track.channelId().get())))invalidate();
        return track!=null;
    }
    boolean handle(int status,int n,int v,boolean shifted,FineAdjust fine){
        if(key<0 || !(VolumeFollow.touch(status,n,v) || (status==0xb0 && n==79)))return false;
        if(valid()){
            showing=true;
            if(status==0xb0 && v!=0)fine.apply(track.volume().value(),0,VolumeFollow.increment(v,0),shifted,"Track volume");
        }
        return true;
    }
    boolean visible(){return showing && valid();}
    String title(){return "TRACK "+(track.position().get()+1)+" VOL";}
    Readout readout(){
        var p=track.volume().value();
        return Readout.from(track.name().get(),p.displayedValue().get(),p.get());
    }
}
