package movestudio;

final class CheckVolume {
    static final class TestHost implements VolumeSelection.Host {
        String candidate="",target="";
        boolean same;
        int pins,changes;
        public String candidate(){return candidate;}
        public String target(){return target;}
        public boolean locked(){return !target.isEmpty();}
        public boolean same(){return same;}
        public void pin(){pins++;}
        public void retarget(){changes++;}
        public void clear(){target="";}
    }
    private static void checkSelection(){
        TestHost host=new TestHost();
        VolumeSelection v=new VolumeSelection(host);
        v.poll(1,true,true);
        host.candidate="Drive";v.poll(30,false,true);
        assert !v.ready() && host.pins==1;
        host.target="Drive";host.candidate="";v.poll(60,false,false);
        assert v.ready();
        host.candidate="Out";v.poll(90,false,false);
        assert host.changes==0 && v.ready();
        v.poll(110,true,true);v.poll(130,false,true);
        assert host.changes==1 && !v.ready();
        host.target="Out";host.same=true;v.poll(150,false,true);
        assert v.ready();
        v.poll(180,true,false);
        assert host.changes==1 && v.ready();
        host.same=false;v.poll(200,true,true);
        assert host.changes==2 && !v.ready();
        host.same=true;v.poll(250,false,true);assert v.ready();
        host.candidate="";host.same=false;v.poll(300,true,true);
        host.candidate="Cutoff";v.poll(315,false,false);
        assert v.ready() && host.changes==2;
        v.poll(400,true,true);
        assert !v.ready() && host.changes==3;
        v.poll(790,false,false);
        assert !v.ready() && !host.locked();
        v.poll(820,true,false);host.target="Cutoff";v.poll(850,false,false);
        assert v.ready() && host.pins==2;
        v.clear();assert !v.ready();
        System.out.println("PASS: delayed selection, Drive to Out, repeated clicks, same-name controls, hover, blocked edits and lock timeout");
    }
    static void run(){
        checkSelection();
        assert VolumeFollow.delta(1)==1 && VolumeFollow.delta(127)==-1;
        assert VolumeFollow.increment(0,0)==0;
        assert VolumeFollow.increment(1,0)==-VolumeFollow.increment(127,0);
        assert VolumeFollow.increment(126,3)==-0.5;
        assert VolumeFollow.increment(1,2)==1;
        assert VolumeFollow.touch(144,8,127) && VolumeFollow.touch(144,56,127);
        assert !VolumeFollow.touch(144,8,0) && !VolumeFollow.touch(128,8,127);
        assert !VolumeFollow.touch(144,9,127) && !VolumeFollow.touch(144,68,127);
        Screen s=new Screen();
        s.parameter(null);
        for(String name:new String[]{"Resonance","Cutoff Frequency","Super long parameter name for this test"}){
            for(String v:new String[]{"23.4 %","294 Hz","−∞ dB","-21.5 dB","π",""}){
                Readout item=Readout.from(name,v,0.5);
                assert item.bars()==59 && Readout.fit(name,21).length()<=21;
                s.parameter(item);
            }
        }
        System.out.println("PASS: Volume encoder deltas, touch filters, parameter/value rendering");
    }
}
