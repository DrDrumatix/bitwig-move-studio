package movestudio;
import com.bitwig.extension.controller.api.*;
import com.bitwig.extension.callback.EnumValueChangedCallback;
import java.util.Arrays;

/** Three local preferences plus live Bitwig Automation Write. One beat is a quarter note. */
final class Quantisation {
    static final String[] GRIDS={"1/4","1/4T","1/8","1/8T","1/16","1/16T","1/32","1/32T"};
    static final double[] BEATS={1,2.0/3,0.5,1.0/3,0.25,1.0/6,0.125,1.0/12};
    private int grid=4,percent=100;
    private int field,steps=4;
    private SettableEnumValue resolution,amount,sequencer;
    // Bitwig 6 shares this transport property across the Launcher and Arranger.
    // Never restore a saved arm state on project changes or extension startup.
    private SettableBooleanValue automation;
    void bindAutomation(SettableBooleanValue value){
        automation=value;
        automation.markInterested();
    }
    boolean armed(){return automation!=null && automation.get();}
    boolean armPage(){return field==3;}
    void bind(Preferences prefs){
        String[] levels=new String[21];
        for(int i=0;i<levels.length;i++)levels[i]=(i*5)+"%";
        resolution=prefs.getEnumSetting("Grid","8  Quantisation",GRIDS,GRIDS[grid]);
        amount=prefs.getEnumSetting("Strength","8  Quantisation",levels,"100%");
        sequencer=prefs.getEnumSetting("Step resolution","8  Quantisation",GRIDS,GRIDS[4]);
        sequencer.addValueObserver((EnumValueChangedCallback)v->{
            int i=Arrays.asList(GRIDS).indexOf(v);if(i>=0)steps=i;
        });
        resolution.addValueObserver((EnumValueChangedCallback)v->{
            int i=Arrays.asList(GRIDS).indexOf(v);if(i>=0)grid=i;
        });
        amount.addValueObserver((EnumValueChangedCallback)v->{
            int i=Arrays.asList(levels).indexOf(v);if(i>=0)percent=i*5;
        });
    }
    void open(){field=0;}
    void click(){field=(field+1)%4;}
    void turn(int delta){
        if(armPage()){
            // Absolute directions avoid toggling twice on a fast turn.
            if(delta!=0 && automation!=null)automation.set(delta>0);
        }else if(field==2){
            steps=Math.clamp(steps+delta,0,GRIDS.length-1);
            if(sequencer!=null)sequencer.set(GRIDS[steps]);
        }else if(field==1){
            percent=Math.clamp(percent+delta*5,0,100);
            if(amount!=null)amount.set(percent+"%");
        }else{
            grid=Math.clamp(grid+delta,0,GRIDS.length-1);
            if(resolution!=null)resolution.set(GRIDS[grid]);
        }
    }
    double stepBeats(){return BEATS[steps];}
    String stepLabel(){return GRIDS[steps];}
    double beats(){return BEATS[grid];}
    double factor(){return percent/100.0;}
    String summary(){return GRIDS[grid]+"  "+percent+"%";}
    Readout display(){
        if(armPage()){
            boolean on=armed();
            return Readout.from("AUTOMATION ARM",on?"ON":"OFF",on?1:0);
        }
        if(field==2)return Readout.from("STEP RESOLUTION",stepLabel(),steps/(GRIDS.length-1.0));
        return field==1?Readout.from("STRENGTH   GRID "+GRIDS[grid],percent+"%",factor()):
            Readout.from("GRID   STRENGTH "+percent+"%",GRIDS[grid],grid/(GRIDS.length-1.0));
    }
}
