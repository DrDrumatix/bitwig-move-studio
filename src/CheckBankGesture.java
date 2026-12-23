package movestudio;

import static movestudio.BankGesture.Action.*;

final class CheckBankGesture {
    static void run(){
        var g=new BankGesture();
        for(int n:new int[]{0,1,2,3,4,5,6,7,8,56}){
            g.press(63,0,"id",0,true,true);
            assert !g.interrupt(144,n,127) && !g.interrupt(128,n,64);
            assert !g.interrupt(176,63,127) && !g.interrupt(176,71,1) && !g.interrupt(176,79,127);
            assert g.advance(400,false,true,"id",0,true,true)==BANK;
            assert g.advance(10000,false,true,"id",0,true,true)==NONE;
            g.reset();
        }
        System.out.println("PASS: encoder touches, fader turns, duplicate downs and missing release never repeat the bank");
        for(int[] event:new int[][]{{176,49},{176,14},{176,88},{176,62},{176,51},{176,60},{176,119},{144,16},{144,68},{144,92}}){
            g.press(63,0,"id",0,true,true);
            assert g.interrupt(event[0],event[1],127);
            assert g.advance(500,true,true,"id",0,true,true)==NONE;
        }
        System.out.println("PASS: modifiers, opposite arrow, copy, delete, step and pad cancel pending navigation");
        for(boolean drums:new boolean[]{true,false})for(boolean mix:new boolean[]{true,false})
        for(int cc:new int[]{TrackButtons.LEFT,TrackButtons.RIGHT}){
            g.press(cc,100,"id",0,mix,drums);
            assert g.owns(cc) && g.advance(499,false,true,"id",0,mix,drums)==NONE;
            assert g.advance(499,true,true,"id",0,mix,drums)==BAR && !g.owns(cc);
            g.press(cc,100,"id",0,mix,drums);
            assert g.advance(500,false,true,"id",0,mix,drums)==BANK;
            assert g.advance(1300,false,true,"id",0,mix,drums)==NONE && g.owns(cc);
            assert g.advance(1400,true,true,"id",0,mix,drums)==NONE;
            g.press(cc,100,"id",0,mix,drums);
            assert g.advance(501,true,true,"id",0,mix,drums)==BANK && !g.owns(cc);
        }
        System.out.println("PASS: stopped Drums and Split arrows, 399 ms tap, 400 ms hold, late tick and no repeat");
        for(int i=0;i<7;i++){
            g.press(63,0,"id",0,true,true);
            if(i==0)g.cancel();
            if(i==1)g.reset();
            assert g.advance(100,false,i!=2,i==3?"new":"id",i==4?8:0,i!=5,i!=6)==NONE;
            assert g.advance(500,true,true,"id",0,true,true)==NONE;
        }
        System.out.println("PASS: cancellation on interrupt, reconnect, invalid route, track, bank, view or layout change");
    }
}
