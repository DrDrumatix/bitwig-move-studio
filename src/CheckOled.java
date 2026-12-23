package movestudio;

import java.util.Arrays;
import java.util.Base64;

final class CheckOled {
    static void run(){
        var actual=new Screen();
        actual.parameter(new Readout("Old target","100%",118));
        actual.parameter(null);
        var expected=new Screen();
        expected.header("VOL  LAST CLICKED");
        expected.center(24,"CLICK A PARAMETER",1);
        expected.center(40,"IN BITWIG",1);
        assert Arrays.equals(actual.data,expected.data);
        System.out.println("PASS: clearing Volume target shows the full Bitwig parameter prompt and clears the old meter");
        for(String label:new String[]{"LAUNCHER","MIX 1-8","SPLIT","TRACK 1","DEVICE 1/3","DRUMS","RECORD","ARRANGE"})
            assert OledText.context(label).equals(label);
        assert OledText.context("T2 S3").equals("SLOT T2 S3");
        assert OledText.context("S5 BD").equals("SCENE 5 BD");
        assert OledText.context("T12").equals("TRACK 12");
        assert OledText.clean("Café → −∞ dB").equals("CAFE > -INF DB");
        assert OledText.clean("C♯_×_2 🎵").equals("C# X 2 ?");
        System.out.println("PASS: OLED contexts, track and scene addresses, accents and compact fallback for unsupported text");
        assert OledText.clean("Øresund • 音色🎵🎵 04").equals("ORESUND - ? 04");
        assert OledText.clean("L’été → {ＡＢ}").equals("L'ETE > [AB]");
        assert OledText.clean("Hi???").equals("HI???");
        assert OledText.clean("🎧🎵💿").equals("?");
        System.out.println("PASS: OLED glyph substitutions and collapsed unsupported runs");
        assert Screen.keyHint(KeySync.Focus.PADS,"Piano").equals("3/4 CLICK LAYOUT BACK");
        assert Screen.keyHint(KeySync.Focus.PADS,"Drums").equals("3/3 CLICK ROOT BACK");
        for(var layout:PadGrid.LAYOUTS)for(var focus:KeySync.Focus.values())
            assert Screen.keyHint(focus,layout).length()<=21;
        assert SessionView.bounds(0,8,3,4,4,5).equals("T1-3 S5");
        assert SessionView.bounds(0,8,0,0,4,0).equals("T- S-");
        assert SessionView.bounds(0,4,3,16,8,3).equals("T1-3 S-");
        var test=new Screen();
        test.session(new SessionView("MIX","T1-8 S1-4","CLIP REC READY","T1 S1"));
        byte[] before=test.data.clone();
        test.session(new SessionView("MIX","T1-8 S1-4","CLIP REC READY","T2 S3"));
        assert !Arrays.equals(before,test.data);
        for(int i=256;i<before.length;i++)assert before[i]==test.data[i];
        System.out.println("PASS: key page counts, single and empty bounds, slot header keeps record hint");
        var line=OledText.headline("TRACK DUPLICATED");
        assert line.first().equals("TRACK") && line.second().equals("DUPLICATED") && line.zoom()==2;
        for(int i=1;i<160;i++){
            for(String name:new String[]{"X".repeat(i),"KICK ".repeat(i)+"TAKE 04"}){
                var rows=OledText.headline(name);
                assert rows.first().length()*6*rows.zoom()<=128 && rows.second().length()*6*rows.zoom()<=128;
                assert OledText.line(name).length()<=21;
            }
        }
        System.out.println("PASS: OLED word wrapping and bounds across 318 short and long names");
        var s=new Screen();
        s.slot(new SlotSelection.Face("T2 S3","EMPTY SLOT","Inst 2","SESSION MIX"));
        byte[] first=s.data.clone();
        s.parameter(new Readout("Test","0",999),"VERY LONG OWNER AND PARAMETER HEADER");
        s.history("SELECT CLIP");
        s.slot(new SlotSelection.Face("T2 S3","EMPTY SLOT","Inst 2","SESSION MIX"));
        assert Arrays.equals(s.data,first);
        s.slot(new SlotSelection.Face("MIX","X","Y","Z".repeat(66)));
        assert Arrays.equals(s.data,render("Z".repeat(10)+".."+"Z".repeat(9)));
        System.out.println("PASS: switching OLED views restores the same frame and preserves both footer ends");
    }
    private static byte[] render(String hint){
        var s=new Screen();
        s.slot(new SlotSelection.Face("MIX","X","Y",hint));
        return s.data;
    }
    private static void dump(Screen s){System.out.println(Base64.getEncoder().encodeToString(s.data));}
    public static void main(String[] args){
        if(args.length==1 && args[0].equals("prompts")){
            var preview=new Screen();
            preview.slot(new SlotSelection.Face("ARRANGE","TRACK MUTE","TRACK BUTTONS","ORANGE"));dump(preview);
            preview.slot(new SlotSelection.Face("ARRANGE","TRACK SOLO","TRACK BUTTONS","YELLOW"));dump(preview);
            preview.parameter(null);dump(preview);
            return;
        }
        var s=new Screen();
        s.slot(new SlotSelection.Face("T2 S3","EMPTY SLOT","Inst 2","SESSION MIX"));dump(s);
        s.slot(new SlotSelection.Face("RECORD","TRACK ARM","TRACK BUTTONS","RED = ARMED"));dump(s);
        s.slot(new SlotSelection.Face("LAUNCHER","NO OVERDUB","808 Original (Bass-08)","PLAY CLIP FIRST"));dump(s);
        s.slot(new SlotSelection.Face("TRACK 1","Polymer","TRACK DUPLICATED","UNDO TO RESTORE"));dump(s);
        s.slot(new SlotSelection.Face("T1 S6","A Longer Name for the Verse 04","Drum Machine","SESSION ARRANGE"));dump(s);
        s.parameter(Readout.from("Cutoff Frequency","294 Hz",.41),"K1  Polymer");dump(s);
        s.session(new SessionView("MIX","T1-8 S1-4","WHEEL ROW  +/- PAGE","T2 S3"));dump(s);
        s.drums(new DrumSteps.Face("DRUMS S1 BAR 1/2","BD","C1  STEP 1",273,4,16));dump(s);
        s.history("UNDO");dump(s);
        s.slot(new SlotSelection.Face("TRACK 2","Inst 2","ARMED","TRACK ARM"));dump(s);
        s.slot(new SlotSelection.Face("T1 S1","ARM MIDI TRACK","PLAY MOVE PADS","808 Original"));dump(s);
        s.history("SELECT CLIP");dump(s);
    }
}
