package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;

/** Fail on all slot writes other than selection, including launchRelease. */
final class CheckSlotSelection {
    private String id="previous",name="old";
    private boolean exists=true,content=true;
    private int scene,selected=-1,selects;
    private <T> T mock(Class<T> type,String key){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,_)->{
            return switch(m.getName()){
                case "markInterested" -> null;
                case "exists","hasContent","channelId","track","sceneIndex" -> mock(m.getReturnType(),m.getName());
                case "name" -> mock(m.getReturnType(),key.equals("track")?"trackName":"clipName");
                case "get" -> switch(key){
                    case "exists" -> exists;
                    case "hasContent" -> content;
                    case "clipName" -> name;
                    case "trackName" -> "Drums";
                    case "sceneIndex" -> scene;
                    case "channelId" -> id;
                    default -> throw new AssertionError(key);
                };
                case "select" -> {assert key.equals("slot");selects++;yield null;}
                default -> throw new AssertionError(m);
            };
        }));
    }
    static void run(){new CheckSlotSelection().verify();}
    private void verify(){
        var s=new SlotSelection(mock(LauncherCursorSlot.class,"cursor"),(column,_)->selected=column);
        var slot=mock(ClipLauncherSlot.class,"slot");
        Screen oled=new Screen();
        for(boolean mix:new boolean[]{true,false}){
            for(int p=0;p<32;p++){
                int col=ClipWindow.track(p,mix),row=ClipWindow.scene(p,mix);
                int expected=8+row;
                String where="T"+(9+col)+" S"+(expected+1);
                id="old";
                assert s.edge(144,p,90,true,0)==SlotSelection.Edge.SELECT;
                s.select(p,col,expected,"kit",where,slot,0);
                assert selected==col && s.face(10,"")==null;
                assert s.edge(160,p,80,false,20)==SlotSelection.Edge.IGNORE;
                assert s.edge(144,p,127,false,30)==SlotSelection.Edge.IGNORE;
                id="kit";scene=expected+1;assert s.face(40,"")==null;
                scene=expected;name="Verse A";content=p%2==0;
                var face=s.face(50,"CLIP REC READY");
                assert face.where().equals(where) && face.track().equals("Drums");
                assert face.name().equals(content?"Verse A":"EMPTY SLOT");
                assert face.footer().equals("CLIP REC READY");
                oled.slot(face);
                assert s.edge(p%2==0?144:128,p,0,false,100)==SlotSelection.Edge.RELEASE;
                assert s.face(2099,"")!=null && s.face(2100,"")==null;
                assert s.edge(144,p,127,false,2700)==SlotSelection.Edge.PLAY;
                assert s.edge(128,p,12,true,2800)==SlotSelection.Edge.RELEASE;
            }
        }
        assert selects==64;
        s.edge(144,1,127,true,0);s.select(1,1,scene,"kit","T2 S1",slot,0);
        content=true;name="  ";assert s.face(5,"").name().equals("UNNAMED CLIP");
        name="Long clip name that spans two rows with a longer ending";
        oled.slot(s.face(3200,"SESSION ARRANGE"));
        exists=false;assert s.face(3500,"")==null;
        s.reset();assert s.edge(144,1,68,true,3600)==SlotSelection.Edge.SELECT;
        s.select(1,1,scene,"kit","T2 S1",slot,3600);
        assert s.face(4300,"").name().equals("CHECK SLOT");
        s.dismiss();assert s.face(4301,"")==null;
        System.out.println("PASS: Shift selection on both grids, bank offsets, clip and empty readbacks, stale focus, pressure, release order and OLED");
    }
}
