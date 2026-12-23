package movestudio;

import java.util.ArrayList;
import java.util.List;

final class CheckPages {
    static void run(){
        RemotePages pages=new RemotePages();
        var sent=new ArrayList<Integer>();
        pages.follow("A",0,-1,0);
        pages.move(1,1,sent::add);
        assert sent.isEmpty() && !pages.writable(-1,500);
        pages.follow("A",3,0,5);
        pages.move(-1,7,sent::add);
        assert sent.isEmpty() && pages.writable(0,90);
        pages.move(1,100,sent::add);
        pages.move(1,107,sent::add);
        pages.move(1,108,sent::add);
        assert sent.equals(List.of(1,2)) && pages.number()==3;
        pages.follow("A",3,1,110);
        assert !pages.writable(1,400);
        pages.follow("A",3,2,450);
        assert !pages.writable(2,451) && pages.writable(2,525);
        System.out.println("PASS: rapid page requests, delayed acknowledgements, empty page bank and bounds");
        pages.move(-1,530,sent::add);
        pages.move(1,531,sent::add);
        pages.follow("A",3,2,532);
        pages.follow("A",3,1,550);
        assert !pages.writable(1,700) && !pages.writable(2,700);
        pages.follow("A",3,2,780);
        assert pages.writable(2,860);
        pages.follow("B",3,2,861);
        assert sent.equals(List.of(1,2,1,2)) && !pages.writable(2,870) && pages.writable(2,980);
        assert pages.follow("B",3,0,990);
        assert pages.writable(0,1070);
        pages.follow("B",1,0,1100);
        assert !pages.canMove(1) && !pages.canMove(-1);
        var linked=new RemotePages();
        assert !linked.follow("Track",5,3,10) && linked.number()==4;
        assert linked.follow("Track",5,1,200) && !linked.writable(1,220);
        assert linked.writable(1,300);
        linked.move(1,310,sent::add);
        assert !linked.follow("Track",5,1,340) && !linked.writable(1,360);
        assert !linked.follow("Track",5,2,390) && linked.writable(2,470);
        assert linked.follow("Track",5,4,490) && linked.number()==5;
        linked.move(-1,520,sent::add);
        assert linked.follow("Track",5,4,1040) && linked.number()==5;
        assert sent.equals(List.of(1,2,1,2,2,3));
        System.out.println("PASS: UI startup page, mouse updates, Move confirmation, no writeback, stale request expiry");
        System.out.println("PASS: reversed requests, owner changes, page count changes and stale page rejection");
    }
}
