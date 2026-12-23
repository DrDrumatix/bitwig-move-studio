package movestudio;

import com.bitwig.extension.controller.api.*;
import java.util.Locale;
import java.util.function.Consumer;

/** Use the display separately from MIDI. Only enter Control Live after the
 * physical device has answered both identity and mode requests. */
final class LivePort {
    private static final String PREFIX="F000211D0101";
    private final ControllerHost host;
    private final MidiOut output;
    private final Consumer<String> report;
    private boolean running,restore;
    private int session,playValue;
    private enum Phase { OFF, IDENTITY, MODE, SWITCH, READY }
    private Phase phase=Phase.OFF;

    LivePort(ControllerHost host,Consumer<String> report){
        this.host=host;
        this.report=report;
        output=host.getMidiOutPort(0);
        host.getMidiInPort(0).setSysexCallback(this::message);
    }
    private void later(int time,Runnable r){
        int token=session;
        host.scheduleTask(()->{if(running && token==session)r.run();},time);
    }
    void connect(){
        if(phase==Phase.READY){keepAwake();return;}
        if(phase!=Phase.OFF)return;
        session++;
        running=true;
        phase=Phase.IDENTITY;
        report.accept("Checking both Live Ports");
        output.sendSysex("F07E7F0601F7");
        later(600,()->{if(phase==Phase.IDENTITY)output.sendSysex("F07E7F0601F7");});
        later(2400,()->{
            if(phase!=Phase.READY){
                close();
                report.accept("No reply | check Live Ports");
            }
        });
    }
    private void message(String raw){
        String v=raw.replaceAll("[^0-9a-fA-F]","").toUpperCase(Locale.ROOT);
        if(phase==Phase.IDENTITY && v.matches("F07E..060200211D5832.*F7")){
            phase=Phase.MODE;
            output.sendSysex(PREFIX+"47F7");
        }else if(phase==Phase.MODE && v.equals(PREFIX+"4701F7")){
            restore=true;
            phase=Phase.SWITCH;
            output.sendSysex(PREFIX+"4600F7");
            later(300,()->{if(phase==Phase.SWITCH)output.sendSysex(PREFIX+"47F7");});
        }else if((phase==Phase.MODE || phase==Phase.SWITCH) && v.equals(PREFIX+"4700F7")){
            phase=Phase.READY;
            output.sendSysex(PREFIX+"087F7FF7");
            output.sendSysex(PREFIX+"1E01F7");
            report.accept("Control Live");
            keepAwake();
        }else if(phase==Phase.READY && v.equals(PREFIX+"4701F7")){
            phase=Phase.OFF; restore=false; running=false;session++;
            report.accept("Standalone | reconnect MIDI");
        }
    }
    boolean ready(){return phase==Phase.READY;}
    void playLight(int value){playValue=value;keepAwake();}
    void keepAwake(){if(phase==Phase.READY)output.sendMidi(176,TransportControls.PLAY,playValue);}
    void close(){
        session++;
        running=false;
        boolean resetMode=restore;
        restore=false;
        phase=Phase.OFF;
        if(resetMode)output.sendSysex(PREFIX+"4601F7");
    }
}
