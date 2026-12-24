package movestudio;

import java.util.UUID;
import com.bitwig.extension.api.PlatformType;
import com.bitwig.extension.controller.*;
import com.bitwig.extension.controller.api.*;

/** Entry point and hardware matching for the Bitwig extension. */
public final class MoveStudio extends ControllerExtensionDefinition {
    public String getHardwareVendor(){return "Ableton";}
    public String getHardwareModel(){return "Bitwig Move Studio";}
    public String getName(){return "Bitwig Move Studio";}
    public String getAuthor(){return "Bitwig Move Studio";}
    static final String VERSION="0.99.0";
    public String getVersion(){return VERSION;}
    public UUID getId(){return UUID.fromString("d09b67ac-131c-44be-b7ae-954b09771640");}
    public int getRequiredAPIVersion(){return 26;}
    public boolean isUsingBetaAPI(){return true;}
    public int getNumMidiInPorts(){return 1;}
    public int getNumMidiOutPorts(){return 1;}
    public void listAutoDetectionMidiPortNames(AutoDetectionMidiPortNamesList list,PlatformType platform){
        list.add(new String[]{"Ableton Move Live Port"},new String[]{"Ableton Move Live Port"});
    }
    public void listHardwareDevices(HardwareDeviceMatcherList list){
        list.add(new UsbDeviceMatcher("Move Display","idVendor == 0x2982 && idProduct == 0x1958",
            new UsbInterfaceMatcher("bInterfaceNumber == 0x00",
                new UsbEndpointMatcher(UsbTransferType.BULK,(byte)1))));
    }
    public ControllerExtension createInstance(ControllerHost host){return new Controller(this,host);}

}
