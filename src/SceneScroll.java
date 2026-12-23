package movestudio;

/** Track relative turns while Bitwig acknowledges absolute scene positions. */
final class SceneScroll {
    private int target=-1,edge;
    private long deadline;

    // In Mix, + points up toward earlier scenes. Arrange pages left with −.
    static int pageDirection(int button,boolean vertical){
        if(button==Mapping.PLUS)return vertical?-1:1;
        if(button==Mapping.MINUS)return vertical?1:-1;
        return 0;
    }
    static int pageLight(int button,boolean vertical,int first,int count,int depth){
        return switch(pageDirection(button,vertical)){
            case -1 -> first>0?120:0;
            case 1 -> first+depth<count?120:0;
            default -> 0;
        };
    }
    static int wheelRows(int status,int control,int value,boolean shift,boolean vertical){
        if(!vertical || shift || status!=0xb0 || control!=Mapping.WHEEL || value==64)return 0;
        return VolumeFollow.delta(value);
    }
    static int clamp(int first,int count,int depth){
        return Math.max(0,Math.min(first,count-depth));
    }
    void reset(){target=-1;}
    boolean pending(long now){return target>=0 && now<deadline;}
    int move(int current,int count,int depth,int delta,long now){
        int base=pending(now)?target:current;
        int next=clamp(base+delta,count,depth);
        if(next==base || delta==0)return -1;
        edge=next>base?depth-1:0;
        deadline=now+500;
        target=next;
        return next;
    }
    // Reveal the leading edge only once the bank points at the requested rows.
    int confirm(int current,long now){
        if(!pending(now)){reset();return -1;}
        if(current!=target)return -1;
        reset();
        return edge;
    }
}
