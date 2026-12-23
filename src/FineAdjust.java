package movestudio;

import com.bitwig.extension.controller.api.*;

/** Applies Shift at the point of each turn. The main wheel never enters this path. */
final class FineAdjust {
    private final SettableEnumValue speed;
    private final SettableStringValue monitor;
    private String latest="",shown="";
    FineAdjust(Preferences prefs){
        String group="5  Track remotes";
        speed=prefs.getEnumSetting("Fine speed",group,new String[]{"1/4","1/8","1/10","1/16","1/32"},"1/10");
        speed.markInterested();
        monitor=Controller.field(prefs,group,"Last turn");
    }
    static int divisor(String setting){
        return switch(setting){
            case "1/4" -> 4;
            case "1/8" -> 8;
            case "1/16" -> 16;
            case "1/32" -> 32;
            default -> 10;
        };
    }
    static boolean discrete(int steps){return steps>=2 && steps<=128;}
    static double scale(double normal,int steps,boolean shift,String setting){
        return !shift || discrete(steps)?normal:normal/divisor(setting);
    }
    void apply(SettableRangedValue target,int steps,double normal,boolean shift,String source){
        if(normal==0)return;
        String setting=speed.get();
        double change=scale(normal,steps,shift,setting);
        target.inc(change);
        String mode=discrete(steps)?"Menu":shift?"Fine "+setting:"Normal";
        latest=source+" "+mode+" "+(change>0?"+":"-");
    }
    void update(){
        if(!shown.equals(latest)){monitor.set(latest);shown=latest;}
    }
    static String title(String label,boolean shift,boolean continuous){
        if(!shift || !continuous)return label;
        return label==null?"FINE  LAST CLICKED":"FINE "+Readout.fit(label,15);
    }
    void diagnostics(DiagnosticPanel panel){panel.include(monitor);}
}
