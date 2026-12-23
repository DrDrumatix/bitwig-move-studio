package movestudio;

import com.bitwig.extension.controller.api.*;

/** API 26. Scale raw values are masks, whereas writes use discrete option indices. */
final class BitwigKey implements KeySync.Project {
    static final String[] NOTES={"C","C#","D","D#","E","F","F#","G","G#","A","A#","B"};
    private final SettableRangedValue root,scale;
    private final StringArrayValue names;
    private final IntegerValue count;
    private final StringValue label;
    private int note=-1, option=-1, size=0, mask;
    BitwigKey(Transport transport){
        root=transport.rootKey().value();
        scale=transport.scale().value();
        names=scale.discreteValueNames();
        count=scale.discreteValueCount();
        label=scale.displayedValue();
        root.markInterested();scale.markInterested();names.markInterested();
        count.markInterested();label.markInterested();
    }
    static int option(double normalized,int steps){
        if(steps<2 || !Double.isFinite(normalized) || normalized<0 || normalized>1)return -1;
        return (int)Math.round(normalized*(steps-1));
    }
    static String scaleText(int mask,int option,String[] labels,String display){
        if(option>=0 && labels!=null && option<labels.length && labels[option]!=null &&
                !labels[option].isBlank())return labels[option];
        if(display!=null && !display.isBlank())return display;
        return switch(mask){
            case 0xab5 -> "Major";
            case 0x5ad -> "Minor";
            case 0x6ad -> "Dorian";
            case 0x5ab -> "Phrygian";
            case 0xad5 -> "Lydian";
            case 0x6b5 -> "Mixolydian";
            case 0x56b -> "Locrian";
            case 0xfff -> "Chromatic";
            default -> option>=0 ? "Scale "+(option+1):"-";
        };
    }
    public KeySync.View read(){
        double pitch=root.getRaw();
        note=pitch>=0 && pitch<12 && pitch==Math.rint(pitch)?(int)pitch:-1;
        mask=(int)scale.getRaw();
        String[] labels=names.get();
        size=count.get();
        if(size<2 && labels!=null)size=labels.length;
        option=option(scale.get(),size);
        return new KeySync.View(note<0?"-":NOTES[note],scaleText(mask,option,labels,label.get()));
    }
    public int index(KeySync.Focus f){return f==KeySync.Focus.ROOT?note:option;}
    public int size(KeySync.Focus f){return f==KeySync.Focus.ROOT?12:size;}
    public void write(KeySync.Focus f,int value,int resolution){
        if(f==KeySync.Focus.ROOT)root.set(value,12);
        else if(f==KeySync.Focus.SCALE)scale.set(value,resolution);
    }
    int rootPitch(){return note;}
    int pitchMask(){return mask;}
    String details(){return "Scale "+(option+1)+" of "+size+"   /   mask "+mask;}
}
