package movestudio;

/** Transient feedback only. Never used for gestures or host operations. */
final class OledNotice {
    private OledNotice(){}
    static SlotSelection.Face priority(SlotSelection.Face capture,SlotSelection.Face control,
                                       SlotSelection.Face take,SlotSelection.Face edit){
        if(capture!=null)return capture;
        if(control!=null)return control;
        return take!=null?take:edit;
    }
    static long expires(long now){return now+2000;}
    static boolean interrupt(int status,int number,int value){
        return value>0 && (status==144 || status==176 && number!=Mapping.SHIFT);
    }
}
