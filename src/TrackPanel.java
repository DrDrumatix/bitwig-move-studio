package movestudio;

import com.bitwig.extension.controller.api.*;

/** Bitwig API 26 inserts project, ancestor and track controls before the real devices. */
final class TrackPanel {
    private final DeviceBank inclusive,devices;
    private final Device[] panels=new Device[16];
    TrackPanel(CursorTrack track,DeviceBank devices){
        this.devices=devices;
        inclusive=track.createDeviceBank(panels.length);
        inclusive.setSkipDisabledItems(false);
        inclusive.setShouldIncludeTrackControlsDevices(true);
        inclusive.itemCount().markInterested();
        for(int i=0;i<panels.length;i++){
            panels[i]=inclusive.getDevice(i);
            panels[i].exists().markInterested();
        }
    }
    void open(){
        int index=inclusive.itemCount().get()-devices.itemCount().get()-1;
        if(index>=0 && index<panels.length && panels[index].exists().get())
            panels[index].isRemoteControlsSectionVisible().set(true);
    }
}
