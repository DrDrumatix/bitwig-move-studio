package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;

final class CheckDevices {
    int count=3,pos,requested,selected=-1;
    boolean pinned,same=true;
    boolean enabled=true,expanded=true;
    String owner="A";
    <T> T mock(Class<T> type,String id){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            return switch(m.getName()){
                case "isPinned","createEqualsValue","createCursorDevice","channelId","createDeviceBank","getDevice","itemCount","scrollPosition",
                     "exists","name","isEnabled","isExpanded" -> mock(m.getReturnType(),m.getName());
                case "get" -> switch(id){
                    case "channelId" -> owner;
                    case "isPinned" -> pinned;
                    case "createEqualsValue" -> same;
                    case "itemCount" -> count;
                    case "scrollPosition" -> pos;
                    case "exists" -> pos<count;
                    case "isExpanded" -> expanded;
                    case "isEnabled" -> enabled;
                    case "name" -> "FX"+pos;
                    default -> throw new AssertionError(id);
                };
                case "markInterested","setShouldIncludeTrackControlsDevices","setSkipDisabledItems" -> null;
                case "selectDevice" -> null;
                case "set" -> {if(id.equals("isPinned"))pinned=(boolean)a[0];else requested=(int)a[0];yield null;}
                case "selectInEditor" -> {selected=pos;yield null;}
                case "toggle" -> {
                    if(id.equals("isExpanded"))expanded=!expanded;
                    else if(id.equals("isEnabled"))enabled=!enabled;
                    else throw new AssertionError(id);
                    yield null;
                }
                default -> throw new AssertionError(m.getName());
            };
        }));
    }
    static void run(){new CheckDevices().check();}
    void check(){
        var n=new DeviceNavigation(mock(CursorTrack.class,"track"));
        n.click(true,1);assert enabled && !n.active();
        n.turn(1,2);n.update(3);assert n.ready() && selected==0;
        n.turn(1,4);n.turn(1,5);n.click(true,6);assert !n.ready() && enabled && requested==2;
        pos=2;n.update(7);assert selected==2 && n.face(8,"Main").where().equals("DEVICE 3/3");
        n.click(true,10);assert !enabled && expanded && n.face(11,"Main").track().contains("BYPASSED");
        n.click(false,12);assert !enabled && !expanded;
        n.click(true,14);assert enabled && n.face(2014,"Main")==null && n.active();
        same=false;n.click(true,2015);assert enabled && !n.active();
        n.turn(-1,2016);n.update(2017);n.click(false,2018);assert !expanded && !n.ready();
        same=true;n.update(2019);assert n.ready();
        System.out.println("PASS: same-name device replacement and delayed identity confirmation");
        n.turn(1,2020);assert requested==2;
        n.turn(-10,2030);assert requested==0;
        owner="B";n.click(true,2040);assert !n.active() && enabled;
        n.turn(-1,2050);assert requested==2;
        count=0;n.turn(1,2060);assert !n.active() && n.face(2060,"").name().equals("NO DEVICES");
        count=3;n.turn(1,2100);pos=requested;n.click(true,3000);
        assert enabled && !n.active();
        n.turn(1,3010);n.update(3020);assert n.ready();
        pinned=false;n.click(true,3030);assert enabled && !n.active();
        System.out.println("PASS: late device response or lost pin cannot toggle bypass");
        System.out.println("PASS: device selection, delayed scroll, bypass, fold, bounds, track change and empty chain");
    }
}
