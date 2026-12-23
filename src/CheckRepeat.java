package movestudio;
import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;
import java.util.*;

final class CheckRepeat {
    private boolean running;
    private final Map<String,Object> values=new HashMap<>();
    private <T> T mock(Class<T> type,String key){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String name=m.getName();
            return switch(name){
                case "set" -> {values.put(key,a[0]);yield null;}
                case "markInterested" -> null;
                case "get" -> running;
                case "releaseNotes" -> {values.put("release",true);yield null;}
                default -> mock(m.getReturnType(),name);
            };
        }));
    }
    static void verify(ShiftShortcuts sh,PadGrid grid){
        var test=new CheckRepeat();var v=test.values;
        sh.repeat=new NoteRepeat(test.mock(NoteInput.class,"input"),test.mock(Transport.class,"transport"),grid);
        sh.press(11,0);
        assert v.get("octaves").equals(0) && v.get("mode").equals("all") && v.get("isEnabled").equals(true) && v.get("rate").equals(.25);
        assert v.get("isFreeRunning").equals(true) && v.get("usePressureToVelocity").equals(true);
        assert sh.handle(14,1,false,10) && sh.readout(12).value().equals("1/16T");
        assert v.get("rate").equals(1.0/6);
        sh.handle(51,127,false,20);assert sh.icon(11,false)!=0 && sh.readout(21)==null;
        test.running=true;sh.repeat.update();assert v.get("isFreeRunning").equals(false);
        sh.press(10,25);assert v.get("usePressureToVelocity").equals(false);
        sh.press(10,26);assert v.get("usePressureToVelocity").equals(true);
        sh.press(11,30);assert sh.icon(11,false)==0 && v.get("release").equals(true);
        assert sh.readout(32).value().equals("OFF") && !sh.repeat.on();
        sh.dismiss();
        System.out.println("PASS: repeat latch, rates, sync, pressure, full velocity and release");
    }
}
