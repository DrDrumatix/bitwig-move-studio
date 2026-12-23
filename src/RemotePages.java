package movestudio;

/** Only a hardware gesture writes. Read the visible page on startup and owner changes. */
final class RemotePages {
    private String owner="";
    private int target=-1,count;
    private long deadline,stable,burstUntil;
    private boolean confirmed,pending;

    boolean follow(String key,int size,int index,long now){
        boolean changed=!owner.equals(key) || size!=count;
        if(changed){
            owner=key;count=size;target=-1;confirmed=pending=false;burstUntil=0;
        }
        if(index<0 || index>=count){confirmed=false;return false;}
        if((pending && now<deadline || now<burstUntil) && index!=target){confirmed=false;return false;}
        boolean external=!changed && target>=0 && target!=index;
        if(index!=target || !confirmed){
            target=index;confirmed=true;stable=now+75;
        }
        pending=false;
        return external;
    }
    boolean canMove(int direction){
        return (confirmed || pending) && target>=0 && target+direction>=0 && target+direction<count;
    }
    void move(int direction,long now,java.util.function.IntConsumer write){
        if(!canMove(direction))return;
        if(pending)burstUntil=now+80;
        target+=direction;confirmed=false;pending=true;deadline=now+500;
        write.accept(target);
    }
    int number(){return target+1;}
    boolean aligned(int index){return confirmed && target>=0 && index==target;}
    boolean writable(int index,long now){return aligned(index) && now>=stable;}
}
