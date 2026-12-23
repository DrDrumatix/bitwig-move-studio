package movestudio;
import static movestudio.StepGrid.*;

import static movestudio.DrumSteps.*;

final class CheckDrumSteps {
    static void run(){
        assert bar(4,4)==4 && bar(7,8)==3.5 && bar(0,0)==4;
        var q=new Quantisation();
        assert q.stepBeats()==0.25;
        q.open();q.turn(-4);q.click();q.turn(-10);q.click();
        assert q.display().name().equals("STEP RESOLUTION");
        q.turn(-99);
        for(int total:new int[]{4,6,8,12,16,24,32,48}){
            assert q.beats()==1 && q.factor()==0.5;
            var pages=new Pages(0,8,4,q.stepBeats());
            assert pages.end()==total*2;
            for(int i=0;i<total*2;i++){
                int page=pages.pageFor(i);
                assert page==i/total*total+i%total/16*16;
                assert pages.count(page)==Math.min(16,total-page%total);
            }
            q.turn(1);
        }
        q.click();assert q.armPage();q.click();q.turn(4);q.click();q.turn(10);
        assert q.stepLabel().equals("1/32T") && q.beats()==.25 && q.factor()==1;
        var odd=new Pages(0,14,3.5,1.0/3);
        assert odd.boundary(1)==11 && odd.boundary(2)==21 && odd.boundary(3)==32;
        var offset=new Pages(2,22,4,.25);
        assert offset.pageFor(77)==72 && offset.pageFor(8)==8;
        assert new Pages(0,5,5,.25).count(16)==4 && new Pages(0,5.75,4,.25).count(16)==7;
        assert new Pages(0,6,3,.25).count(12)==12 && new Pages(0,4,4,.25).count(16)==0;
        System.out.println("PASS: independent menu values and all eight sequencer resolutions");
        Pending p=new Pending("A",2,50,4,true);
        p.toggle(new Hit(0,36,52));p.toggle(new Hit(4,36,71));p.toggle(new Hit(4,38,127));
        p.toggle(new Hit(4,36,101));
        assert p.hits.size()==2 && p.hits.get(0).velocity()==52 && p.hits.get(1).pitch()==38;
        assert p.matches("A",2,1549) && !p.matches("B",2,100) && !p.matches("A",1,100) && !p.matches("A",2,1550);
        for(int i=0;i<16;i++){
            assert light(i,1<<i,-1,16,66)==120 && light(i,1<<i,i,16,66)==126;
            assert light(i,0,-1,16,66)==66 && light(i,0,i,i,66)==0;
        }
        Screen s=new Screen();
        s.drums(new Face("DRUMS","C1 KICK","S1  BAR 1  V52",1,15,16));
        assert (s.data[6*128+6]&1)==1 && (s.data[6*128+13]&1)==0 && (s.data[7*128+118]&8)!=0;
        System.out.println("PASS: drum steps, pending velocities, cancellation, meter, bar follow, LED and OLED playhead");
    }
}
