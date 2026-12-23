package movestudio;

import java.lang.reflect.Proxy;
import com.bitwig.extension.controller.api.*;

final class CheckDub {
    boolean playing=true,armed=true,other,on,audio,arranger,content=true;
    int scene=0,count=2,writes;
    private String kind="Instrument";
    private <T> T mock(Class<T> type,String id,int index){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String n=m.getName();
            return switch(n){
                case "markInterested","setShouldShowClipLauncherFeedback" -> null;
                case "getItemAt" -> id.equals("createTrackBank")?mock(Track.class,"row",(int)a[0]):mock(ClipLauncherSlot.class,"slot",index);
                case "set" -> {assert id.equals("isClipLauncherOverdubEnabled");writes++;on=(boolean)a[0];yield null;}
                case "get" -> switch(id){
                    case "trackType" -> kind;
                    case "itemCount" -> count;
                    case "arm" -> index==0?armed:other;
                    case "isPlaying" -> playing;
                    case "isArrangerRecordEnabled" -> arranger;
                    case "isClipLauncherOverdubEnabled" -> on;
                    case "isSelected","exists","canHoldNoteData" -> true;
                    case "hasContent" -> content;
                    case "canHoldAudioData" -> audio;
                    case "sceneIndex" -> scene;
                    case "position" -> index;
                    case "name","channelId" -> "track"+index;
                    case "isStopQueued","isQueuedForReturnToArrangement" -> false;
                    default -> throw new AssertionError(id);
                };
                default -> {if(!m.getReturnType().isInterface())throw new AssertionError(n);
                    yield mock(m.getReturnType(),n,index);}
            };
        }));
    }
    static void run(){
        CheckDub t=new CheckDub();
        var d=new LauncherDub(t.mock(Transport.class,"transport",0),t.mock(CursorTrack.class,"track",0),
            t.mock(LauncherCursorSlot.class,"slot",0),new Retrigger(t.mock(ControllerHost.class,"host",0)));
        for(String type:new String[]{"Effect","Master"}){
            t.kind=type;d.tap(0,false);assert t.writes==0 && !d.owned();
        }
        t.kind="Instrument";
        System.out.println("PASS: mixer-only tracks refuse overdub even with stale arm and clip feedback");
        d.tap(1,true);
        t.other=true;d.tap(2,false);assert d.face(3).footer().equals("ARM ONE TRACK");t.other=false;
        t.count=65;d.tap(4,false);t.count=2;
        t.playing=false;d.tap(5,false);t.playing=true;
        t.audio=true;d.tap(6,false);t.audio=false;
        t.content=false;d.tap(7,false);t.content=true;
        t.arranger=true;d.tap(8,false);t.arranger=false;
        t.armed=false;d.tap(9,false);t.armed=true;
        assert t.writes==0;
        System.out.println("PASS: overdub rejects ambiguous arms, over-capacity, audio, empty, busy, stopped, unarmed and arranger recording");
        for(int i=0;i<6;i++){
            d.tap(10,false);d.update(20,true);assert t.on && d.owned() && d.face(3000).name().equals("OVERDUB ON");
            switch(i){
                case 0 -> d.tap(30,true);
                case 1 -> t.scene++;
                case 2 -> t.other=true;
                case 3 -> t.playing=false;
                case 4 -> t.on=false;
            }
            d.update(40,i!=5);assert !d.owned() && !t.on;
            t.other=false;t.playing=true;
        }
        assert t.writes==11;
        t.on=true;d.update(50,false);d.close();assert t.on && t.writes==11;
        System.out.println("PASS: overdub release, scene, extra arm, stop, external switch and disconnect");
    }
}
