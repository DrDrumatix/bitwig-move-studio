package movestudio;

import com.bitwig.extension.controller.api.*;
import java.lang.reflect.Proxy;

final class CheckLauncher {
    static void run(){
        var sent=new java.util.ArrayList<String>();
        var port=(MidiOut)Proxy.newProxyInstance(MidiOut.class.getClassLoader(),new Class<?>[]{MidiOut.class},
            (_,method,args)->{assert method.getName().equals("sendMidi");sent.add(java.util.Arrays.toString(args));return null;});
        var color=(ColorValue)Proxy.newProxyInstance(ColorValue.class.getClassLoader(),new Class<?>[]{ColorValue.class},
            (_,_,_)->null);
        var lights=new PadLights(port,color);
        lights.led(68,4);lights.led(68,PadLights.pulse(4));lights.led(68,PadLights.pulse(4));
        lights.led(68,4);lights.led(68,4);
        assert sent.equals(java.util.List.of("[144, 68, 4]","[144, 68, 122]","[153, 68, 72]","[144, 68, 4]")):sent;
        System.out.println("PASS: native colour pulse starts once and Stop restores the steady base");
        for(int t=0;t<4000;t++){
            for(boolean selected:new boolean[]{false,true}){
                for(boolean run:new boolean[]{false,true}){
                    int idle=ClipWindow.sessionLight(true,false,false,false,false,false,false,selected,run,4,t);
                    int active=ClipWindow.sessionLight(true,true,false,false,false,false,false,selected,run,4,t);
                    assert idle==4;
                    assert active==(run?PadLights.pulse(4):4);
                    assert ClipWindow.sessionLight(false,false,false,false,false,false,false,selected,run,4,t)==(selected?123:0);
                    assert ClipWindow.sessionLight(false,false,false,false,false,false,true,selected,run,4,t)==66;
                }
            }
            boolean phase=(t/220)%2==0;
            assert ClipWindow.sessionLight(true,true,false,false,true,false,false,true,true,4,t)==127;
            assert ClipWindow.sessionLight(false,false,false,false,false,true,true,true,false,4,t)==(phase?127:0);
            assert ClipWindow.sessionLight(true,true,true,false,false,false,false,true,true,4,t)==(phase?126:4);
            assert ClipWindow.sessionLight(true,true,false,true,false,false,false,true,true,4,t)==(phase?120:0);
        }
        System.out.println("PASS: selected, empty, playing and stopped slot lights stay stable for four seconds");
        System.out.println("PASS: record readiness, queued recording, launch, stop and recording override clip playback");
        Mapping controls=new Mapping();
        controls.handle(null,null,0xb0,49,127,0);
        assert controls.noteSession(127,0)==Mapping.ModePress.VIEW;
        controls.handle(null,null,0xb0,49,0,1);
        assert !controls.heldMode(600);
        assert controls.noteSession(0,610)==Mapping.ModePress.NONE;
        assert controls.noteSession(127,700)==Mapping.ModePress.NONE;
        assert controls.noteSession(0,1199)==Mapping.ModePress.PADS;
        controls.noteSession(127,1200);
        assert controls.heldMode(1700) && !controls.heldMode(1800);
        assert controls.noteSession(0,1900)==Mapping.ModePress.NONE;
        controls.noteSession(127,2000);
        assert controls.noteSession(0,2500)==Mapping.ModePress.OVERVIEW;
        for(int p=0;p<32;p++){
            var m=SessionOverview.block(p,true,64,16);
            var a=SessionOverview.block(p,false,16,64);
            assert m.track()==64+p%8*8 && m.scene()==16+(3-p/8)*4;
            assert a.track()==16+(3-p/8)*4 && a.scene()==64+p%8*8;
        }
        assert SessionOverview.lamp(true,false,false,false)==120;
        assert SessionOverview.lamp(false,false,false,false)==0;
        assert SessionOverview.lamp(false,true,true,true)==126;
        assert SessionOverview.lamp(false,true,false,true)==123;
        System.out.println("PASS: overview hold, tap, Shift isolation, both orientations, offsets and feedback");
        assert Launcher.otherView("ARRANGE").equals("MIX");
        assert Launcher.otherView("MIX").equals("ARRANGE");
        assert Launcher.otherView("ARR").equals("MIX");
        System.out.println("PASS: Note/Session and Shift + Note/Session, both release orders and layout directions");
        assert SceneScroll.wheelRows(176,14,1,false,true)==1;
        assert SceneScroll.wheelRows(176,14,127,false,true)==-1;
        assert SceneScroll.wheelRows(176,14,3,false,true)==3;
        assert SceneScroll.wheelRows(176,14,126,false,true)==-2;
        assert SceneScroll.wheelRows(176,14,1,true,true)==0;
        assert SceneScroll.wheelRows(176,14,1,false,false)==0;
        assert SceneScroll.wheelRows(176,14,64,false,true)==0;
        assert SceneScroll.wheelRows(176,14,0,false,true)==0;
        assert SceneScroll.wheelRows(144,14,1,false,true)==0;
        assert SceneScroll.wheelRows(176,3,127,false,true)==0;
        SceneScroll pages=new SceneScroll();
        assert pages.move(0,8,4,4*SceneScroll.pageDirection(Mapping.MINUS,true),0)==4;
        assert pages.move(4,8,4,4*SceneScroll.pageDirection(Mapping.PLUS,true),10)==0;
        assert SceneScroll.pageDirection(Mapping.WHEEL,true)==0;
        assert SceneScroll.pageDirection(Mapping.PLUS,false)==1;
        assert SceneScroll.pageDirection(Mapping.MINUS,false)==-1;
        for(int first=0;first<=4;first++){
            assert SceneScroll.pageLight(Mapping.PLUS,true,first,8,4)==(first>0?120:0);
            assert SceneScroll.pageLight(Mapping.MINUS,true,first,8,4)==(first<4?120:0);
        }
        assert SceneScroll.pageLight(Mapping.MINUS,false,0,16,8)==0;
        assert SceneScroll.pageLight(Mapping.PLUS,false,0,16,8)==120;
        assert SceneScroll.pageLight(Mapping.MINUS,true,0,4,4)==0;
        assert SceneScroll.pageLight(Mapping.PLUS,true,0,4,4)==0;
        System.out.println("PASS: Mix + up, - down, page LEDs and unchanged Arrange direction");
        SceneScroll scroll=new SceneScroll();
        assert scroll.move(0,8,4,-1,0)==-1;
        assert scroll.move(0,8,4,1,10)==1;
        assert scroll.move(0,8,4,1,11)==2;
        assert scroll.move(0,8,4,1,12)==3;
        assert scroll.confirm(1,13)==-1 && scroll.pending(14);
        assert scroll.confirm(3,15)==3 && !scroll.pending(16);
        assert scroll.move(3,8,4,1,17)==4;
        assert scroll.move(3,8,4,1,18)==-1;
        assert scroll.move(3,8,4,-1,19)==3;
        assert scroll.confirm(3,20)==0;
        assert scroll.move(3,8,4,-4,21)==0;
        assert scroll.confirm(0,22)==0;
        assert scroll.move(0,3,4,1,24)==-1;
        assert scroll.move(0,10,4,4,25)==4;
        assert scroll.move(0,10,4,4,26)==6;
        assert scroll.move(1,10,4,1,900)==2;
        scroll.reset();assert !scroll.pending(901);
        System.out.println("PASS: one row per click, delayed feedback, reversals, full pages, boundaries, Shift and mode isolation");
        for(boolean vertical:new boolean[]{false,true}){
            boolean[] seen=new boolean[32];
            int tracks=vertical?8:4;
            for(int p=0;p<32;p++){
                int track=ClipWindow.track(p,vertical),scene=ClipWindow.scene(p,vertical);
                assert track>=0 && track<tracks && scene>=0 && scene<32/tracks;
                int slot=track+(scene*tracks);
                assert !seen[slot];seen[slot]=true;
            }
            assert ClipWindow.track(24,vertical)==0 && ClipWindow.scene(24,vertical)==0;
            assert ClipWindow.track(7,vertical)==tracks-1 && ClipWindow.scene(7,vertical)==32/tracks-1;
        }
        assert ClipWindow.track(9,false)==2 && ClipWindow.scene(9,false)==1;
        assert ClipWindow.track(18,true)==2 && ClipWindow.scene(18,true)==1;
        for(int row=0;row<4;row++)for(int col=0;col<8;col++){
            int pad=SceneRows.pad(TrackButtons.slot(43-row),col);
            assert ClipWindow.track(pad,true)==col && ClipWindow.scene(pad,true)==row;
        }
        assert SceneRows.light(false,true,true,true,true)==0;
        assert SceneRows.light(true,true,false,false,false)==120;
        assert SceneRows.light(true,false,true,false,false)==0;
        assert SceneRows.light(true,false,true,false,true)==126;
        assert SceneRows.light(true,false,false,true,false)==126;
        assert SceneRows.light(true,false,false,false,false)==119;
        assert SceneRows.light(true,false,false,false,true)==119;
        System.out.println("PASS: scene row empty, stopped 119, held white, queued and playing green");
        assert TrackButtons.knobColour(1,0,0,true,"Full colour")==1 && TrackButtons.knobColour(1,0,0,false,"Dim")==66;
        assert TrackButtons.knobColour(0,1,0,true,"Full colour")==11 && TrackButtons.knobColour(0,1,0,false,"Dim")==86;
        assert TrackButtons.knobColour(0,0,1,true,"Full colour")==18 && TrackButtons.knobColour(0,0,1,false,"Dim")==100;
        assert TrackButtons.knobColour(1,1,1,true,"Full colour")==120 && TrackButtons.knobColour(0,0,0,false,"Dim")==124;
        assert TrackButtons.knobColour(1,0,0,false,"Medium")==65;
        assert TrackButtons.knobColour(1,0,0,false,"Bright")==1;
        assert TrackButtons.knobColour(1,0,0,true,"Light tint")==36;
        assert TrackButtons.knobColour(0,0,1,true,"Light tint")==50;
        assert TrackButtons.knobColour(0,0,1,true,"White")==120;
        System.out.println("PASS: 4 scene rows, 8 columns, scene lights and selected-track colour pairs");
        assert ClipWindow.clipLight(false,false,false,false,false,false,65,true)==0;
        assert ClipWindow.clipLight(true,false,false,false,false,false,65,false)==65;
        assert ClipWindow.clipLight(true,true,false,false,false,false,65,false)==PadLights.pulse(65);
        assert ClipWindow.clipLight(true,true,false,true,false,false,65,true)==120;
        assert ClipWindow.clipLight(true,true,false,false,true,false,65,true)==127;
        assert ClipWindow.clipLight(true,false,true,false,false,false,65,true)==126;
        assert Launcher.intent(true,false,true,true,true,false)==Launcher.Intent.LAUNCH;
        assert Launcher.intent(false,false,true,true,false,false)==Launcher.Intent.RECORD;
        assert Launcher.intent(false,false,true,false,false,false)==Launcher.Intent.UNARMED;
        assert Launcher.intent(false,false,false,true,true,false)==Launcher.Intent.STOP;
        assert Launcher.intent(false,false,false,true,false,false)==Launcher.Intent.IDLE;
        assert Launcher.intent(false,true,true,true,false,false)==Launcher.Intent.WAIT;
        assert Launcher.intent(false,false,true,true,false,true)==Launcher.Intent.ARRANGER;
        assert Launcher.intent(true,false,false,true,false,true)==Launcher.Intent.ARRANGER;
        Screen test=new Screen();test.session(new SessionView("ARRANGE","T1-4 S1-8","CLIP REC READY",""));
        test.session(new SessionView("MIX","T1-8 S2-5","WHEEL ROW  +/- PAGE","T1 S2"));
        System.out.println("PASS: both 32-pad layouts, orientation, clip colours and transport states");
    }
}
