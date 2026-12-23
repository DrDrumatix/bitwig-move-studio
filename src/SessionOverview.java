package movestudio;

import com.bitwig.extension.controller.api.*;

/** One physical pad per Launcher window. The observer banks never draw an outline. */
final class SessionOverview {
    record Block(int track,int scene){}
    static Block block(int pad,boolean mix,int tracks,int scenes){
        return new Block(tracks+ClipWindow.track(pad,mix)*(mix?8:4),
                         scenes+ClipWindow.scene(pad,mix)*(mix?4:8));
    }
    static int lamp(boolean current,boolean loaded,boolean playing,boolean phase){
        return current?120:playing?(phase?126:89):loaded?123:0;
    }
    private static final class MapBank {
        final int width,depth;
        final TrackBank bank;
        final ClipLauncherSlot[][] slots;
        MapBank(ControllerHost host,int width,int depth){
            this.width=width;this.depth=depth;
            bank=host.createTrackBank(width,0,depth);
            bank.setShouldShowClipLauncherFeedback(false);
            bank.scrollPosition().markInterested();
            bank.sceneBank().scrollPosition().markInterested();
            slots=new ClipLauncherSlot[width][depth];
            for(int c=0;c<width;c++){
                var row=((Track)bank.getItemAt(c)).clipLauncherSlotBank();
                for(int r=0;r<depth;r++){
                    var s=slots[c][r]=(ClipLauncherSlot)row.getItemAt(r);
                    s.hasContent().markInterested();s.isPlaying().markInterested();
                }
            }
        }
    }
    private final MapBank mix,arrange;
    private MapBank map;
    private ClipWindow page;
    private int x,y;
    SessionOverview(ControllerHost host){
        mix=new MapBank(host,64,16);arrange=new MapBank(host,16,64);
    }
    boolean open(){return page!=null;}
    void close(){page=null;}
    void enter(ClipWindow w){
        page=w;map=w.vertical?mix:arrange;
        move(w.start()/map.width*map.width,w.firstScene()/map.depth*map.depth);
    }
    private void move(int tracks,int scenes){
        x=tracks;y=scenes;
        if(map.bank.scrollPosition().get()!=x)map.bank.scrollPosition().set(x);
        if(map.bank.sceneBank().scrollPosition().get()!=y)map.bank.sceneBank().scrollPosition().set(y);
    }
    private int tracks(){return page.bank.itemCount().get();}
    private int scenes(){return page.bank.sceneBank().itemCount().get();}
    private boolean valid(int t,int s){return t>=0 && s>=0 && t<tracks() && s<scenes();}
    boolean canBank(int dir){return open() && valid(x+dir*map.width,y);}
    void navigate(int cc){
        int tx=x+(cc==TrackButtons.LEFT?-1:cc==TrackButtons.RIGHT?1:0)*map.width;
        int sy=y+SceneScroll.pageDirection(cc,page.vertical)*map.depth;
        if(valid(tx,sy))move(tx,sy);
    }
    Block target(int pad){
        var b=block(pad,page.vertical,x,y);
        return valid(b.track,b.scene)?b:null;
    }
    SessionView summary(){
        return new SessionView("OVERVIEW",SessionView.bounds(x,map.width,tracks(),y,map.depth,scenes()),
            page.vertical?"MIX  8T X 4S":"ARRANGE  4T X 8S","");
    }
    void show(PadLights lights,boolean playing,long now){
        int left=map.bank.scrollPosition().get(),top=map.bank.sceneBank().scrollPosition().get();
        int first=page.start()/page.width*page.width,scene=page.firstScene()/page.depth*page.depth;
        for(int p=0;p<32;p++){
            Block b=target(p);int value=0;
            if(b!=null){
                boolean content=false,live=false;
                for(int t=b.track;t<Math.min(tracks(),b.track+page.width);t++)
                    for(int s=b.scene;s<Math.min(scenes(),b.scene+page.depth);s++){
                        if(t<left || s<top || t>=left+map.width || s>=top+map.depth)continue;
                        var slot=map.slots[t-left][s-top];
                        content|=slot.hasContent().get();live|=playing && slot.isPlaying().get();
                    }
                value=lamp(b.track==first && b.scene==scene,content,live,(now/360)%2==0);
            }
            lights.led(PadGrid.FIRST+p,value);
        }
        for(int cc=Mapping.MINUS;cc<=Mapping.PLUS;cc++)
            lights.led(cc,valid(x,y+SceneScroll.pageDirection(cc,page.vertical)*map.depth)?120:0);
    }
}
