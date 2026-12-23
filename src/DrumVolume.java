package movestudio;

import com.bitwig.extension.controller.api.SettableRangedValue;
import java.util.Arrays;

/** Physical holds, independent of pressure and repeated note events. */
final class DrumVolume {
    interface Bank {
        String identity(int slot);
        SettableRangedValue level(int slot);
        String label(int slot);
    }
    private final int[] order=new int[16];
    private final String[] owners=new String[16];
    private int size;
    private boolean showing;
    void reset(){size=0;showing=false;Arrays.fill(owners,null);}
    private void remove(int slot){
        for(int i=0;i<size;i++)if(order[i]==slot){
            System.arraycopy(order,i+1,order,i,size-i-1);
            size--;owners[slot]=null;return;
        }
    }
    void press(int pad,Bank kit){
        int slot=PadGrid.drumSlot(pad);
        if(slot<0)return;
        remove(slot);
        owners[slot]=kit.identity(slot);
        order[size++]=slot;
    }
    boolean release(int status,int number,int value){
        int pad=number-PadGrid.FIRST;
        if(pad<0 || pad>=32 || !(status==128 || status==144 && value==0))return false;
        remove(PadGrid.drumSlot(pad));
        if(size!=0 || !showing)return false;
        showing=false;return true;
    }
    private int current(Bank kit){
        if(size==0)return -1;
        int i=order[size-1];
        if(owners[i]==null || !owners[i].equals(kit.identity(i))){
            owners[i]=null;return -1;
        }
        return i;
    }
    boolean handle(int status,int n,int v,boolean shifted,boolean ready,Bank kit,FineAdjust fine){
        if(size==0 || !(VolumeFollow.touch(status,n,v) || status==176 && n==79))return false;
        showing=true;
        int i=current(kit);
        if(ready && i>=0 && status==176 && v!=0)
            fine.apply(kit.level(i),0,VolumeFollow.increment(v,0),shifted,"Drum volume");
        return true;
    }
    Readout readout(Bank kit){
        if(!showing)return null;
        int i=current(kit);
        if(i<0)return new Readout("NO DRUM","-",0);
        var level=kit.level(i);
        return Readout.from(kit.label(i),level.displayedValue().get(),level.get());
    }
}
