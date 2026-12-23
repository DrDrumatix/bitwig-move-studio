package movestudio;
final class CheckRouting {
    static void run(){
        var grid=new PadGrid((_,_,_)->{});
        for(String layout:PadGrid.LAYOUTS){
            grid.setLayout(layout);
            assert !Mapping.editPad(grid,false,68);
            assert Mapping.editPad(grid,true,68)==grid.drums();
        }
        grid.setLayout(PadGrid.PIANO);grid.split(true);
        assert Mapping.editPad(grid,true,68) && !Mapping.editPad(grid,false,68) && Mapping.editPad(grid,false,84);
        System.out.println("PASS: unsupported note edit combinations stay silent, split copy and lane deletion preserved");
        for(boolean shift:new boolean[]{false,true}){
            var state=new Mapping();
            state.handle(null,grid,176,49,shift?127:0,0);
            assert state.shifted()==shift;
            assert state.heldControl(true,false,176,79,1) && state.heldControl(true,false,176,14,127);
            assert !state.heldControl(false,false,176,14,1) && !state.heldControl(true,true,176,14,1);
            assert !state.heldControl(true,false,176,62,1);
        }
        System.out.println("PASS: held drum owns Volume and wheel with or without Shift, leaves arrows alone");
        var wheel=new WheelGesture();
        for(boolean muteFirst:new boolean[]{true,false}){
            wheel.duplicate(176,Mapping.MUTE,127,false);
            assert wheel.muted() && !wheel.duplicate(176,Mapping.CLICK,127,false);
            assert !wheel.duplicate(144,Mapping.CLICK,100,false);
            assert wheel.duplicate(176,Mapping.CLICK,127,false);
            wheel.duplicate(176,muteFirst?Mapping.MUTE:Mapping.CLICK,0,false);
            wheel.duplicate(176,muteFirst?Mapping.CLICK:Mapping.MUTE,0,false);
            assert !wheel.muted();
        }
        wheel.duplicate(176,Mapping.MUTE,127,true);assert !wheel.muted();
        wheel.duplicate(176,Mapping.MUTE,127,false);wheel.reset();assert !wheel.muted();
        System.out.println("PASS: wheel edge ownership, MIDI note collision, release orders and reset");
        var a=new SlotSelection.Face("","","","");
        var b=new SlotSelection.Face("","","","");
        assert OledNotice.priority(a,b,b,b)==a && OledNotice.priority(null,b,a,a)==b;
        assert OledNotice.priority(null,null,a,b)==a && OledNotice.priority(null,null,null,b)==b;
        assert OledNotice.priority(null,null,null,null)==null;
        System.out.println("PASS: OLED capture, device, take and clip notice priority");
    }
}
