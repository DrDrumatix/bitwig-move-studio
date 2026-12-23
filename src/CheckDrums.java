package movestudio;

import java.util.ArrayList;
import java.util.List;

final class CheckDrums {
    private static void switches(){
        var sw=new DrumSwitch();
        var bank=new DrumSwitch.Bank(){
            int m,s,writes,chords;
            public boolean populated(int i){return i!=15;}
            public boolean state(int i,boolean solo){return ((solo?s:m)&(1<<i))!=0;}
            public void toggle(int i,boolean solo){writes++;if(solo)s^=1<<i;else m^=1<<i;}
            public String label(int i){return "Sound "+i;}
        };
        Runnable consume=()->bank.chords++;
        for(boolean solo:new boolean[]{false,true}){
            for(int i=0;i<32;i++){
                int n=68+i;
                sw.modifier(true);
                assert sw.handle(144,n,80,solo,true,bank,consume,10);
                assert sw.handle(144,n,80,solo,true,bank,consume,11);
                assert sw.handle(160,n,0,solo,true,bank,consume,12);
                sw.modifier(false);
                assert sw.handle(160,n,50,solo,true,bank,consume,13);
                assert sw.handle(i%2==0?128:144,n,0,solo,true,bank,consume,14);
                assert !sw.handle(144,n,80,solo,true,bank,consume,15);
            }
        }
        assert bank.writes==30 && bank.chords==64 && bank.m==32767 && bank.s==32767;
        sw.modifier(true);
        assert sw.handle(144,68,100,false,false,bank,consume,20);
        assert bank.writes==30 && sw.face(21)==null;
        assert sw.handle(144,69,100,false,true,bank,consume,22);
        assert bank.writes==31 && sw.face(23)!=null && sw.face(2021)!=null && sw.face(2022)==null;
        assert DrumSwitch.light(false,true)==3 && DrumSwitch.light(true,true)==8;
        System.out.println("PASS: drum sound mutes and solos, empty pads, pressure, repeated input and early release");
    }
    static void run(){
        var focus=new DrumFocus();
        for(int pad=0;pad<32;pad++){
            int n=68+pad;
            assert !focus.swallow(144,n,100,true);
            assert focus.swallow(160,n,0,false);
            assert focus.swallow(144,n,105,true);
            assert focus.swallow(pad%2==0?144:128,n,0,false);
            assert !focus.swallow(144,n,80,false);
        }
        focus.choose(2,"kit/C1",100);focus.validate("kit/C1");
        assert focus.slot()==2 && focus.notice(200);
        focus.dismiss();assert !focus.notice(300) && focus.slot()==2;
        focus.validate("other/C1");assert focus.slot()==-1;
        focus.choose(4,"kit/C1",200);focus.clear();assert focus.slot()==-1;
        System.out.println("PASS: silent selection, duplicate strikes, pressure, Shift released first, bank change and Back");
        switches();
        assert DrumKit.laneColour(126,false,false,false,true)==120;
        assert DrumKit.laneColour(126,true,false,false,true)==86;
        assert DrumKit.laneColour(126,false,false,true,true)==86;
        assert DrumKit.laneColour(126,false,true,true,true)==120;
        System.out.println("PASS: selected drum white, mute and solo exclusion stay dim");
        assert DrumKit.playingColour(126,true,false,false)==86;
        assert DrumKit.playingColour(127,false,false,true)==66;
        assert DrumKit.playingColour(125,false,true,true)==125;
        assert DrumKit.playingColour(17,false,false,false)==17;
        assert DrumKit.playingColour(121,true,true,true)==124;
        System.out.println("PASS: muted and excluded drum lights, palette conversion and retained solo colour");
        assert DrumKit.colour(0,.58f,.26f)==32;
        assert DrumKit.colour(1,.33f,0)==4 && DrumKit.colour(1,.5f,0)==3;
        assert DrumKit.colour(1,0,0)==127 && DrumKit.colour(0,0,1)==125;
        assert DrumKit.colour(.5f,.5f,.5f)==PadGrid.NEUTRAL;
        var events=new ArrayList<String>();
        PadGrid g=new PadGrid((s,n,v)->events.add(s+"/"+n+"/"+v));
        var f=new DrumKit.Selection();
        f.preference("Piano",g);
        f.follow("kit",true,g);
        assert g.drums() && g.available() && g.span().equals("C1 to D#2");
        for(int i=0;i<32;i++){
            int row=i/8,col=i%8;
            assert g.pitch(i)==(col<4?36+4*row+col:-1);
            assert g.lamp(i,3)==0;
            if(col>=4){
                g.accept(144,68+i,84);g.accept(160,68+i,105);g.accept(128,68+i,0);
            }
        }
        assert events.isEmpty() && g.heldCount()==0;
        g.drumLight(0,13);g.drumLight(15,8);
        assert g.lamp(0,3)==13 && g.lamp(27,3)==8 && g.loaded()==2;
        g.accept(144,68,99);assert g.lamp(0,3)==120;
        g.sync(2,0x5ad);g.sync(3,0xab5);
        assert g.pitch(0)==36 && g.lamp(27,3)==8;
        assert g.shift(1,false) && g.drumStart()==52 && g.loaded()==0;
        g.accept(160,68,55);g.accept(128,68,0);
        assert events.equals(List.of("144/36/99","160/36/55","128/36/0"));
        assert !g.shift(1,true);
        while(g.shift(1,false))assert g.pitch(27)<=127;
        assert g.pitch(27)==127;
        while(g.shift(-1,false))assert g.pitch(0)>=0;
        assert g.pitch(0)==0;
        g.home();assert g.pitch(0)==36;
        g.accept(144,68,75);f.follow("synth",false,g);
        assert g.heldCount()==0 && g.layout().equals("Piano") && g.pitch(0)==48;
        f.follow("synth",true,g);assert g.drums();
        assert !f.choose("Chromatic",g);f.follow("synth",true,g);
        assert !g.drums() && g.layout().equals("Chromatic");
        f.follow("otherKit",true,g);assert g.drums();
        f.follow("otherKit",false,g);assert g.layout().equals("Piano");
        assert f.choose("Drums",g);f.follow("midi",false,g);assert g.drums();
        g.sync(-1,0);assert g.pitch(27)==51;
        g.setLayout("Piano");assert g.pitch(0)==-1;
        System.out.println("PASS: Drums C1, left 4x4 only, pressure, bank edges, lights, auto entry, manual override and return");
    }
}
