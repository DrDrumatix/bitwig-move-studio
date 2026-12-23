package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Locale;
import java.util.function.Consumer;

/** Shift selects shortcuts. Release Shift to edit with the wheel in either pad mode. */
final class ShiftShortcuts {
    static final int GRID=3,SPLIT=4,LAYOUT=104, APPLY=16, TEMPO=5, METRONOME=6, GROOVE=7, KEY=9, FULL=10, REPEAT=11, NEW=14, DOUBLE=15;
    java.util.function.LongConsumer doubleLoop,quantise;
    NoteRepeat repeat;
    NewTake take;
    final Quantisation quant=new Quantisation();
    private final SettableRangedValue tempo,shuffle,enabled;
    private final SettableBooleanValue metronome;
    private final KeySync key;
    private final PadGrid grid;
    private final Consumer<String> saveLayout;
    private int page;
    private long until;
    private boolean clickDown;

    ShiftShortcuts(Transport timeline,Groove groove,KeySync key,PadGrid grid,Consumer<String> saveLayout){
        this.key=key;this.grid=grid;
        this.saveLayout=saveLayout;
        tempo=timeline.tempo().value();
        shuffle=groove.getShuffleAmount().value();
        enabled=groove.getEnabled().value();
        metronome=timeline.isMetronomeEnabled();
        tempo.markInterested();shuffle.markInterested();enabled.markInterested();
        shuffle.displayedValue().markInterested();metronome.markInterested();
    }
    static boolean available(int step){
        return switch(step){case GRID,SPLIT,APPLY,TEMPO,METRONOME,GROOVE,KEY,FULL,REPEAT,NEW,DOUBLE->true;default->false;};
    }
    boolean grooveOn(){return enabled.get()>=0.5;}
    boolean active(int step){
        return switch(step){
            case SPLIT -> grid.split();
            case GRID -> page==step || quant.armed();
            case TEMPO,KEY -> page==step;
            case GROOVE -> grooveOn();
            case METRONOME -> metronome.get();
            case REPEAT -> repeat!=null && repeat.on();
            case FULL -> grid.fullVelocity();
            default -> false;
        };
    }
    // One snapshot drives both the printed icons and the shifted step LEDs.
    private boolean blocked,trackKeys,newClip,doubleClip,apply;
    void context(boolean blocked,boolean trackKeys,boolean newClip,boolean doubleClip,boolean apply){
        this.blocked=blocked;this.trackKeys=trackKeys;this.newClip=newClip;
        this.doubleClip=doubleClip;this.apply=apply;
    }
    private boolean offered(int step){
        if(blocked || trackKeys && step%2==1)return false;
        return switch(step){
            case SPLIT -> !grid.drums();
            case NEW -> newClip;
            case DOUBLE -> doubleClip;
            case APPLY -> apply && quant.factor()>0;
            default -> available(step);
        };
    }
    int icon(int step,boolean shift){
        if(!offered(step))return 0;
        if(shift)return 120;
        return active(step)?121:0;
    }
    int stepLight(int step,boolean held){
        if(!offered(step))return 0;
        if(held)return 120;
        return active(step)?126:121;
    }
    void icons(PadLights lights,boolean shifted){
        icons(lights,shifted,false);
    }
    void icons(PadLights lights,boolean shifted,boolean muteDown){
        lights.led(Mapping.SHIFT,shifted?120:0);
        for(int i=0;i<MixSteps.COUNT;i++)lights.led(MixSteps.FIRST+i,muteDown?0:icon(i+1,shifted));
    }
    void press(int step,long now){
        if(!available(step))return;
        key.back();
        if(step==NEW){page=0;if(take!=null)take.prepare(now);return;}
        if(step==APPLY){page=0;if(quantise!=null)quantise.accept(now);return;}
        if(step==DOUBLE){page=0;if(doubleLoop!=null)doubleLoop.accept(now);return;}
        page=step;
        switch(step){
            case SPLIT -> grid.split(!grid.split());
            case GRID -> quant.open();
            case KEY -> key.click();
            case METRONOME -> metronome.toggle();
            case REPEAT -> repeat.toggle();
            case FULL -> {grid.toggleFullVelocity();if(repeat!=null)repeat.update();}
        }
        until=OledNotice.expires(now);
    }
    void dismiss(){
        if(page==KEY)key.back();
        page=0;
    }
    void reset(){dismiss();clickDown=false;}
    boolean keyPage(){return page==KEY;}
    boolean handle(int cc,int value,boolean shifted,long now){
        if(cc==Mapping.CLICK && value==0){clickDown=false;return false;}
        if(page==0)return false;
        if(cc==Mapping.BACK){if(value>0)dismiss();return true;}
        if(shifted || (cc!=Mapping.WHEEL && cc!=Mapping.CLICK))return false;
        if(page==SPLIT || page==METRONOME || page==FULL || (page==REPEAT && !repeat.on())){dismiss();return false;}
        if(cc==Mapping.CLICK){
            if(clickDown)return true;
            clickDown=true;
            switch(page){
                case GRID -> quant.click();
                case KEY -> {
                    if(key.focus()==KeySync.Focus.PADS && !grid.drums()){key.back();page=LAYOUT;}
                    else key.clickMenu();
                }
                case LAYOUT -> {page=KEY;key.click();}
                case GROOVE -> enabled.setImmediately(grooveOn()?0:1);
                case TEMPO -> dismiss();
            }
        }else{
            int delta=TransportControls.beats(value);
            if(delta!=0)switch(page){
                case REPEAT -> repeat.turn(delta);
                case LAYOUT -> grid.split(delta>0);
                case GRID -> quant.turn(delta);
                case TEMPO -> tempo.incRaw(delta);
                case GROOVE -> shuffle.inc(delta/100.0);
                case KEY -> {
                    if(key.focus()==KeySync.Focus.PADS){
                        // End stops prevent a fast turn from cycling back to the first option.
                        String next=grid.nextLayout(delta);
                        if(!next.equals(grid.layout())){
                            grid.setLayout(next);
                            saveLayout.accept(next);
                        }
                    }else key.turn(delta,now);
                }
            }
        }
        return true;
    }
    String title(){
        return switch(page){
            case SPLIT -> "SEQUENCER LAYOUT";
            case LAYOUT -> "4/4 SEQUENCER LAYOUT";
            case GRID -> quant.armPage()?"WORKFLOW  CLICK NEXT":"QUANTISE  CLICK NEXT";
            case TEMPO -> "TEMPO     CLICK DONE";
            case GROOVE -> grooveOn()?"GROOVE ON  CLICK OFF":"GROOVE OFF  CLICK ON";
            case REPEAT -> "NOTE REPEAT";
            case FULL -> "FULL VELOCITY";
            case METRONOME -> "METRONOME";
            default -> "";
        };
    }
    private String bpm(){return String.format(Locale.ROOT,"%.2f",tempo.getRaw());}
    private String amount(){return Readout.clean(shuffle.displayedValue().get());}
    private static String status(boolean value){return value?"ON":"OFF";}
    Readout readout(long now){
        if((page==SPLIT || page==METRONOME || page==FULL || (page==REPEAT && !repeat.on())) && now>=until)dismiss();
        return switch(page){
            case REPEAT -> repeat.readout(bpm());
            case LAYOUT -> Readout.from("CLICK ROOT  BACK EXIT",grid.split()?"SPLIT":"PLAY",grid.split()?1:0);
            case SPLIT -> Readout.from(grid.drums()?"DRUM STEPS":"MELODIC   BACK EXIT",grid.drums()?"DRUMS":grid.split()?"SPLIT":"PLAY",grid.split()?1:0);
            case GRID -> quant.display();
            case TEMPO -> Readout.from("BPM",bpm(),tempo.get());
            case GROOVE -> Readout.from("SHUFFLE    BACK EXIT",amount(),shuffle.get());
            case FULL -> Readout.from("NOTE PADS",status(grid.fullVelocity()),grid.fullVelocity()?1:0);
            case METRONOME -> Readout.from("BITWIG",status(metronome.get()),metronome.get()?1:0);
            default -> null;
        };
    }
    String summary(){
        // Tempo and metronome already have permanent indicators on the transport.
        if(repeat!=null && repeat.on())return repeat.status();
        return "Groove "+status(grooveOn())+" Full "+status(grid.fullVelocity())+" Auto "+status(quant.armed());
    }
    void dismissNotice(){if(page==SPLIT || page==METRONOME || page==FULL || (page==REPEAT && !repeat.on()))dismiss();}
}
