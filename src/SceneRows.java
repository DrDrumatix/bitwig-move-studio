package movestudio;

import com.bitwig.extension.controller.api.*;

/** The four Mix row buttons address the same scene bank as the pads. */
final class SceneRows {
    private final ClipWindow mix;
    private final Scene[] rows=new Scene[4];
    private final boolean[] held=new boolean[4];
    SceneRows(ClipWindow mix){
        this.mix=mix;
        for(int i=0;i<rows.length;i++){
            Scene s=rows[i]=mix.bank.sceneBank().getScene(i);
            s.exists().markInterested();s.name().markInterested();s.clipCount().markInterested();
        }
    }
    boolean loaded(int row){
        return rows[row].exists().get() && rows[row].clipCount().get()>0;
    }
    void reveal(int row){
        if(rows[row].exists().get())rows[row].showInEditor();
    }
    boolean press(int row){
        if(held[row] || !loaded(row))return false;
        held[row]=true;
        rows[row].launch();
        return true;
    }
    void release(int row){
        if(held[row]){rows[row].launchRelease();held[row]=false;}
    }
    void releaseAll(){for(int row=0;row<rows.length;row++)release(row);}
    String label(int row){
        String name=rows[row].name().get();
        String id="S"+(mix.firstScene()+row+1);
        return name.isBlank()?id:id+" "+name;
    }
    static int pad(int row,int column){return (3-row)*8+column;}
    static int light(boolean loaded,boolean held,boolean queued,boolean playing,boolean phase){
        if(!loaded)return 0;
        if(held)return 120;
        if(queued)return phase?126:0;
        return playing?126:PadGrid.SOFT;
    }
    int lamp(int row,boolean phase,boolean running){
        if(!loaded(row))return 0;
        boolean queued=false,playing=false;
        for(int col=0;col<mix.width;col++){
            ClipLauncherSlot slot=mix.cells[pad(row,col)];
            if(!mix.tracks[col].exists().get())continue;
            queued|=slot.isPlaybackQueued().get();
            playing|=slot.isPlaying().get();
        }
        return light(true,held[row],queued,running && playing,phase);
    }
}
