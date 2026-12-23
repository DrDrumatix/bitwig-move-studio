package movestudio;
final class CheckCapture {
    static void run(){
        for(int spacing:new int[]{80,150,500}){
            var history=new CaptureHistory();
            var pads=new PadGrid((s,n,v)->history.midi(s,n,v,false,0));
            pads.setLayout(PadGrid.DRUMS);
            history.time("808",0,110,4);pads.accept(144,68,90);
            history.time("808",110,110,4);pads.accept(128,68,0);
            history.time("808",8110,110,4);pads.accept(144,70,87);
            history.time("808",8160,110,4);pads.accept(144,70,0);
            history.time("808",8110+spacing,110,4);pads.accept(144,70,109);
            history.time("808",8160+spacing,110,4);pads.accept(128,70,0);
            var notes=history.snapshot().notes();
            assert notes.size()==2 && notes.stream().allMatch(hit->hit.key()==38);
            assert notes.getFirst().velocity()==87 && notes.getLast().velocity()==109;
            assert notes.getFirst().x()<notes.getLast().x();
        }
        System.out.println("PASS: 808 kick reset and repeated CH at 80, 150 and 500 ms");
        var h=new CaptureHistory();
        h.time("kit",0,120,4);assert h.snapshot()==null;
        h.midi(144,36,73,false,0);h.midi(144,40,127,false,0);
        h.time("kit",250,120,4);h.midi(128,36,0,false,0);
        h.time("kit",300,120,4);h.midi(144,40,0,false,0);
        h.time("kit",430,120,4);h.midi(144,38,50,false,0);
        h.time("kit",590,120,4);h.midi(128,38,0,false,0);
        var p=h.snapshot();assert p.bars()==1 && p.notes().size()==3;
        assert p.notes().get(0).velocity()==73 && p.notes().get(0).duration()==0.5;
        assert p.notes().get(1).velocity()==127 && p.notes().get(1).x()==0;
        var n=p.notes().getLast();
        assert Math.abs((n.x()+n.offset())*p.beats()/CaptureHistory.CELLS-0.86)<1e-6;
        assert Math.abs(n.duration()-0.32)<1e-6;
        h.time("kit",5100,120,4);h.midi(144,45,80,false,0);
        h.time("kit",5600,120,4);assert h.snapshot().notes().size()==1;
        h.midi(128,45,0,false,0);h.time("synth",5800,120,4);assert !h.any();
        h.midi(144,60,81,true,12.5);h.time("synth",6100,120,4);h.midi(128,60,0,true,13.1);
        assert h.snapshot().notes().getFirst().x()==32;
        h.clear();assert !h.any();
        for(int i=0;i<40;i++){
            h.time("synth",7000+i*500,120,4);h.midi(144,45,100,false,0);
            h.time("synth",7100+i*500,120,4);h.midi(128,45,0,false,0);
        }
        assert h.snapshot().bars()==8 && h.snapshot().notes().size()==32;
        h.time("synth",28000,120,3);assert !h.any();
        System.out.println("PASS: Capture chords, velocity, unquantised timing, held note, phrase reset, track, grid and eight bars");
    }
}
