package movestudio;

import java.lang.reflect.Proxy;
import com.bitwig.extension.controller.api.*;

/** Exercise the real capture state machine with independently delayed clip and note data. */
final class CheckCaptureWrites {
    private boolean selected=true,content,aligned;
    private int creates,writes,confirmed,position=2;
    private String owner="A";
    private String kind="Instrument";
    private <T> T mock(Class<T> type,String id){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(_,m,a)->{
            String n=m.getName();
            return switch(n){
                case "get" -> switch(id){
                    case "trackType" -> kind;
                    case "exists","arm","canHoldNoteData" -> true;
                    case "isSelected" -> selected;
                    case "isRecording","isRecordingQueued","isPlaying","isArrangerRecordEnabled" -> false;
                    case "hasContent" -> content;
                    case "channelId","name" -> owner;
                    case "position" -> position;
                    case "sceneIndex" -> 4;
                    case "writerScene" -> aligned?4:3;
                    case "numerator","denominator" -> 4;
                    case "playPosition" -> 0.0;
                    default -> throw new AssertionError(id);
                };
                case "getRaw" -> 120.0;
                case "getItemAt" -> mock(ClipLauncherSlot.class,"cell");
                case "setStepSize","markInterested","scrollToKey","scrollToStep","addNoteStepObserver" -> null;
                case "getStep" -> (int)a[2]<60+confirmed?mock(NoteStep.class,"note"):null;
                case "state" -> NoteStep$State.NoteOn;
                case "createEmptyClip" -> {creates++;yield null;}
                case "setStep" -> {assert selected && content && aligned;writes++;yield null;}
                default -> {
                    if(!m.getReturnType().isInterface())throw new AssertionError(n);
                    yield mock(m.getReturnType(),id.equals("clipLauncherSlot") && n.equals("sceneIndex")?"writerScene":n);
                }
            };
        }));
    }
    private MidiCapture start(){
        var c=new MidiCapture(mock(ControllerHost.class,"host"),mock(CursorTrack.class,"track"),
            mock(LauncherCursorSlot.class,"slot"),mock(Transport.class,"transport"),()->false);
        for(int k=60;k<=61;k++)c.midi(144,k,90,0);
        for(int k=60;k<=61;k++)c.midi(128,k,0,100);
        c.button(true,200);c.button(false,210);
        return c;
    }
    static void run(){
        for(String type:new String[]{"Effect","Master"}){
            var x=new CheckCaptureWrites();x.kind=type;var blocked=x.start();
            assert !blocked.busy() && x.writes+x.creates==0;
        }
        System.out.println("PASS: mixer-only tracks cannot start MIDI Capture");
        var f=new CheckCaptureWrites();var c=f.start();
        f.selected=false;c.update(220);f.selected=true;c.update(300);
        assert f.creates==0 && !c.busy() && c.face(300).name().equals("CANCELLED");
        f=new CheckCaptureWrites();c=f.start();c.update(300);f.content=true;c.update(500);
        assert f.creates==1 && f.writes==0 && c.busy();
        f.position=6;f.owner="B";c.update(600);
        assert !c.busy() && c.face(600).where().equals("T3 S5") && c.face(600).name().equals("CHECK SLOT");
        System.out.println("PASS: capture cancellation before creation and original destination on cursor loss");
        f=new CheckCaptureWrites();c=f.start();c.update(300);f.content=true;f.aligned=true;
        c.update(500);f.confirmed=1;c.update(700);assert c.busy();c.update(2600);c.update(2800);
        assert f.creates==1 && f.writes==2 && !c.busy() && c.face(2800).name().equals("CHECK NOTES") && c.light()!=0;
        System.out.println("PASS: incomplete capture confirmation preserves history without duplicate writes");
        f=new CheckCaptureWrites();c=f.start();c.update(300);f.content=true;c.update(500);
        f.aligned=true;c.update(2200);f.confirmed=2;c.update(2600);
        assert f.writes==2 && c.light()==0 && c.face(2600).name().equals("CAPTURED");
        f=new CheckCaptureWrites();c=f.start();c.update(300);f.content=true;f.aligned=true;
        f.confirmed=1;c.update(500);
        assert f.writes==0 && !c.busy() && c.face(500).name().equals("OCCUPIED");
        System.out.println("PASS: occupied capture destination rejects entire chord before first write");
        System.out.println("PASS: delayed clip alignment gets an independent verification window");
    }
}
