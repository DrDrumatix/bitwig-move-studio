package movestudio;

import java.util.ArrayList;
import java.util.List;

/** Invariants independent of the scale ordering in a specific Bitwig build. */
final class CheckPads {
    static void run(){
        piano();
        chromatic();
        var events=new ArrayList<String>();
        PadGrid g=new PadGrid((s,n,v)->events.add(s+"/"+n+"/"+v));
        g.accept(144,68,99);assert events.isEmpty();
        g.sync(0,0xab5);
        int[] major={48,50,52,53,55,57,59,60};
        for(int i=0;i<32;i++){
            assert g.pitch(i)==major[i%8]+12*(i/8);
            assert (g.lamp(i,17)==17)==(i%8==0 || i%8==7);
        }
        g.accept(144,68,87);
        assert g.lamp(0,17)==PadGrid.HELD;
        g.shift(1,false);g.sync(2,0x5ad);
        g.accept(160,68,73);g.accept(144,70,75);
        g.accept(128,68,44);g.accept(144,70,0);
        assert events.equals(List.of("144/48/87","160/48/73","144/65/75","128/48/44","128/65/0")):events;
        assert g.heldCount()==0;
        g.home();g.sync(0,0xab5);events.clear();
        g.accept(144,75,99);g.accept(144,76,96);
        g.accept(160,75,77);g.accept(160,76,29);g.accept(128,75,0);
        assert events.equals(List.of("144/60/99","160/60/77","160/60/29")):events;
        g.accept(128,76,0);assert events.get(3).equals("128/60/0");
        events.clear();
        for(int i=0;i<128;i++)if(i<68 || i>99)g.accept(144,i,84);
        g.accept(145,69,110);g.accept(176,85,127);g.accept(160,70,60);
        assert events.isEmpty();
        for(int i=68;i<100;i++)g.accept(144,i,64);
        assert g.heldCount()==32 && events.size()==29;
        g.sync(4,0x5ad);g.silence();g.silence();
        assert g.heldCount()==0 && events.size()==58;
        for(int i=0;i<29;i++)assert events.get(i+29).equals("128/"+(48+12*(i/7)+major[i%7]-48)+"/0");
        Mapping m=new Mapping();KeySync key=new KeySync(new Check.Mock());
        m.handle(key,g,176,55,127,1);m.handle(key,g,176,55,0,2);
        assert g.octave()==1 && g.pitch(0)==64;
        m.handle(key,g,176,54,127,3);assert g.pitch(0)==52;
        m.handle(key,g,176,49,127,4);m.handle(key,g,176,54,127,5);assert g.pitch(0)==50;
        m.handle(key,g,176,55,127,6);assert g.pitch(0)==52;
        g.sync(0,0x295);assert g.pitch(5)==60 && g.pitch(8)==60;
        int total=0;
        for(int mask=3;mask<4096;mask+=2)for(int root=0;root<12;root++){
            g.sync(root,mask);g.home();
            while(g.shift(-1,false))assert g.octave()>=-4;
            check(g,root,mask);
            while(g.shift(1,false))assert g.octave()<=6;
            check(g,root,mask);
            g.home();for(int j=0;j<12;j++){g.shift(1,true);check(g,root,mask);}
            total++;
        }
        System.out.println("PASS: "+total+" root/mask pairs, split releases, overlaps, poly pressure, octave limits and CC routing");
    }
    private static void piano(){
        var events=new ArrayList<String>();
        var g=new PadGrid((s,n,v)->events.add(s+"/"+n+"/"+v));
        g.setLayout("Piano");g.sync(0,0xab5);
        assert g.span().equals("C2 to C4") && g.header().contains("PIANO");
        int[] notes={48,50,52,53,55,57,59,60, -1,49,51,-1,54,56,58,-1,
                     60,62,64,65,67,69,71,72, -1,61,63,-1,66,68,70,-1};
        for(int i=0;i<32;i++){
            assert g.pitch(i)==notes[i];
            if(notes[i]<0){
                assert g.lamp(i,3)==PadGrid.OFF;
                g.accept(144,i+68,80);g.accept(160,i+68,30);g.accept(128,i+68,0);
            }else assert g.lamp(i,3)==(notes[i]%12==0?3:(i%16<8?PadGrid.BRIGHT:PadGrid.SOFT));
        }
        assert events.isEmpty() && g.heldCount()==0;
        String[] settings={"Off","Dim","Soft","Medium"};
        int[] levels={0,124,119,123};
        for(int j=0;j<settings.length;j++){
            g.pianoLight(settings[j]);
            assert g.lamp(9,3)==levels[j] && g.lamp(8,3)==0 && g.lamp(11,3)==0;
            assert g.lamp(0,3)==3 && g.lamp(1,3)==PadGrid.BRIGHT;
            g.setLayout("Chromatic");assert g.lamp(1,3)==PadGrid.DIM;
            g.setLayout("Piano");
        }
        g.pianoLight("Soft");
        g.accept(144,75,70);g.accept(144,84,96);g.accept(128,75,0);
        assert events.equals(List.of("144/60/70")) && g.heldCount()==1;
        g.sync(2,0xab5);g.accept(160,84,85);g.accept(144,84,0);
        assert events.equals(List.of("144/60/70","160/60/85","128/60/0"));
        assert g.lamp(0,3)==PadGrid.SOFT && g.lamp(1,3)==3 && g.lamp(9,3)==PadGrid.BRIGHT;
        for(int root=0;root<12;root++)for(int mask=3;mask<4096;mask+=2){
            g.sync(root,mask);
            for(int i=0;i<32;i++){
                assert g.pitch(i)==notes[i];
                int d=Math.floorMod(notes[i]-root,12);
                int expected=notes[i]<0?0:d==0?3:(mask&(1<<d))!=0?PadGrid.BRIGHT:PadGrid.SOFT;
                assert g.lamp(i,3)==expected;
            }
        }
        g.sync(0,0xab5);
        assert !g.shift(1,true) && !g.canShift(-1,true);
        for(int j=0;j<4;j++)assert g.shift(1,false);
        assert !g.shift(1,false) && g.pitch(23)==120;
        for(int j=0;j<8;j++)assert g.shift(-1,false);
        assert g.pitch(0)==0 && !g.shift(-1,false);
        g.home();assert g.shift(1,false);
        g.setLayout("In-Key");g.shift(-1,false);
        g.setLayout("Chromatic");g.shift(2,false);
        g.accept(144,79,96);g.setLayout("Piano");assert g.octave()==1 && g.pitch(11)==-1;
        assert g.lamp(11,3)==PadGrid.HELD;
        g.accept(128,79,0);assert events.get(events.size()-1).equals("128/71/0");
        assert g.lamp(11,3)==0 && g.heldCount()==0;
        events.clear();
        for(int i=0;i<32;i++)g.accept(144,68+i,92);
        assert g.heldCount()==26 && events.size()==25;
        g.setLayout("In-Key");assert g.octave()==-1;
        g.silence();assert events.size()==50 && g.heldCount()==0;
        g.setLayout("Chromatic");assert g.octave()==2;
        System.out.println("PASS: two fixed piano octaves, all keys and masks, gaps, shared C, lights and register limits");
    }
    private static void chromatic(){
        var events=new ArrayList<String>();
        PadGrid g=new PadGrid((s,n,v)->events.add(s+"/"+n+"/"+v));
        g.setLayout("Chromatic");assert !g.available() && !g.shift(1,false);
        g.sync(0,0xab5);
        assert g.span().equals("C1 to G3");
        assert g.lamp(0,3)==3 && g.lamp(1,3)==PadGrid.DIM && g.lamp(2,3)==PadGrid.BRIGHT;
        g.insideLight("Normal");g.outsideLight("Off");
        assert g.lamp(1,3)==PadGrid.OFF && g.lamp(2,3)==PadGrid.NEUTRAL;
        g.accept(144,69,87);
        g.outsideLight("Dim");assert g.lamp(1,3)==PadGrid.HELD;
        g.outsideLight("Off");assert g.lamp(1,3)==PadGrid.HELD;
        g.accept(144,69,0);
        assert events.equals(List.of("144/37/87","128/37/0")) && g.lamp(1,3)==PadGrid.OFF;
        events.clear();
        g.outsideLight("Dim");
        for(int i=0;i<32;i++){
            assert g.pitch(i)==36+i;
            assert g.lamp(i,3)==switch(i%12){
                case 0->3;
                case 1,3,6,8,10->PadGrid.DIM;
                default->PadGrid.NEUTRAL;
            };
            g.accept(144,68+i,65);assert g.lamp(i,3)==PadGrid.HELD;
        }
        assert g.heldCount()==32 && events.size()==32;
        g.setLayout("In-Key");g.sync(2,0x5ad);
        for(int i=0;i<32;i++){
            g.accept(128,68+i,0);
            assert events.get(i).equals("144/"+(36+i)+"/65");
            assert events.get(i+32).equals("128/"+(36+i)+"/0");
        }
        assert g.heldCount()==0 && g.pitch(0)==50;
        assert g.lamp(1,17)==PadGrid.NEUTRAL;
        g.insideLight("Bright");
        assert g.lamp(0,17)==17 && g.lamp(1,17)==PadGrid.BRIGHT;
        g.insideLight("Normal");
        g.shift(1,false);g.setLayout("Chromatic");
        assert g.pitch(0)==38 && g.lamp(3,17)==PadGrid.NEUTRAL;
        g.sync(2,0xab5);assert g.lamp(3,17)==PadGrid.DIM && g.pitch(3)==41;
        g.shift(-1,false);g.setLayout("In-Key");assert g.pitch(0)==62;
        g.setLayout("Chromatic");assert g.pitch(0)==26;
        for(int mask=3;mask<4096;mask+=2)for(int root=0;root<12;root++){
            g.sync(root,mask);g.home();
            assert g.pitch(0)==36+root;
            g.outsideLight(root%2==0?"Off":"Dim");
            int out=root%2==0?PadGrid.OFF:PadGrid.DIM;
            g.insideLight(root%4<2?"Normal":"Bright");
            int in=root%4<2?PadGrid.NEUTRAL:PadGrid.BRIGHT;
            while(g.shift(-1,false))assert g.pitch(0)>=0;
            for(int j=0;j<12;j++){
                g.shift(1,true);
                for(int i=0;i<32;i++){
                    int n=g.pitch(i),d=Math.floorMod(n-root,12);
                    assert n==g.pitch(0)+i && n>=0 && n<=127;
                    assert g.lamp(i,16)==(d==0?16:(mask&(1<<d))!=0?in:out);
                }
            }
            while(g.shift(1,false))assert g.pitch(31)<=127;
            g.setLayout("In-Key");check(g,root,mask);g.setLayout("Chromatic");
            assert g.pitch(31)<=127;
        }
        System.out.println("PASS: Chromatic 32-note runs, scale lights, 32 held releases and independent octave ranges");
    }
    private static void check(PadGrid g,int root,int mask){
        for(int i=0;i<32;i++){
            int pitch=g.pitch(i);
            assert pitch>=0 && pitch<=127:pitch;
            assert (mask & 1<<Math.floorMod(pitch-root,12))!=0;
            if(i>=8)assert g.pitch(i-8)+12==pitch;
            if(i%8!=0)assert pitch>g.pitch(i-1);
        }
    }
}
