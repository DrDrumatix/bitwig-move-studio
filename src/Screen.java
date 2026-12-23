package movestudio;

import java.util.Arrays;
import java.util.Locale;

/** A monochrome, page-addressed 128 x 64 canvas. No AWT or native libraries. */
final class Screen {
    static final int W = 128, H = 64;
    static final byte[] HEADER = {(byte)255,(byte)204,(byte)170,(byte)136,0,0,0,0,0,0,0,0,0,0,0,0};
    final byte[] data = new byte[W * H / 8];
    static final String CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789#-+./:> ?%(),&=<'!*[]|";
    // Five columns per letter, bit zero at the top of the glyph.
    private static final String[] FONT = {
        "7e1111117e","7f49494936","3e41414122","7f4141221c","7f49494941","7f09090901",
        "3e41415172","7f0808087f","00417f4100","2040413f01","7f08142241","7f40404040",
        "7f020c027f","7f0408107f","3e4141413e","7f09090906","3e4151215e","7f09192946",
        "2649494932","01017f0101","3f4040403f","1f2040201f","3f4038403f","6314081463",
        "0304780403","6151494543","3e5149453e","00427f4000","4261514946","2141454b31",
        "1814127f10","2745454539","3c4a494930","0171090503","3649494936","064949291e",
        "147f147f14","0808080808","08083e0808","0060600000","2010080402","0036360000",
        "0041221408","0000000000","0201510906",
        "6313086463","001c224100","0041221c00","0050300000","3649552250","1414141414",
        "0814224100","0000030000","00005f0000","14083e0814","007f414100","0041417f00","00007f0000"
    };
    void pixel(int x,int y,boolean lit) {
        if(x<0||x>=W||y<0||y>=H) return;
        int i=x+W*(y>>3), mask=1<<(y&7);
        if(lit) data[i]|=mask; else data[i]&=~mask;
    }
    void fill(int x,int y,int width,int height,boolean lit) {
        for(int a=x;a<x+width;a++) for(int b=y;b<y+height;b++) pixel(a,b,lit);
    }
    void text(int x,int y,String s,int zoom,boolean on) {
        s=s.toUpperCase(Locale.ROOT).replace('♯','#').replace('♭','B');
        for(int i=0;i<s.length();i++,x+=zoom*6) {
            int index=CHARS.indexOf(s.charAt(i));
            String glyph=FONT[index<0?CHARS.indexOf('?'):index];
            for(int col=0;col<5;col++) {
                int bits=Integer.parseInt(glyph.substring(col*2,col*2+2),16);
                for(int row=0;row<7;row++) if((bits&(1<<row))!=0)
                    fill(x+col*zoom,y+row*zoom,zoom,zoom,on);
            }
        }
    }
    void center(int y,String s,int zoom) {text((W-(s.length()*6-1)*zoom)/2,y,s,zoom,true);}
    void header(String raw){
        Arrays.fill(data,(byte)0);
        String label=OledText.line(raw);
        fill(0,0,W,13,true);
        text((W-label.length()*6+1)/2,3,label,1,false);
    }
    void row(int y,String label,String value,boolean selected) {
        fill(1,y,126,17,selected);
        text(5,y+5,label,1,!selected);
        value=Readout.fit(OledText.clean(value),14);
        int z=value.length()<=7?2:1;
        text(123-(value.length()*6-1)*z,y+(z==2?1:5),value,z,!selected);
    }
    void draw(KeySync.View view, KeySync.Focus focus,String header) {
        header(header);
        row(15,"ROOT",view.root(),focus==KeySync.Focus.ROOT);
        row(34,"SCALE",view.scale(),focus==KeySync.Focus.SCALE);
        center(55,switch(focus){
            case FOLLOW -> "CLICK TO EDIT";
            case ROOT -> "CLICK > SCALE   BACK";
            case SCALE, PADS -> "CLICK > ROOT    BACK";
        },1);
    }
    void drums(DrumSteps.Face face){
        header(face.title());
        String name=OledText.line(face.drum());
        center(name.length()<=10?16:19,name,name.length()<=10?2:1);
        center(34,OledText.line(face.info()),1);
        for(int i=0;i<face.valid();i++){
            int x=4+7*i+3*(i/4);
            fill(x,47,5,9,true);
            if((face.steps()&(1<<i))==0)fill(x+1,48,3,7,false);
            if(i==face.head())fill(x,59,5,4,true);
        }
    }
    void keyMenu(KeySync.View view,KeySync.Focus focus,String layout){
        Arrays.fill(data,(byte)0);
        row(0,"ROOT",view.root(),focus==KeySync.Focus.ROOT);
        row(18,"SCALE",view.scale(),focus==KeySync.Focus.SCALE);
        row(36,"PADS",layout,focus==KeySync.Focus.PADS);
        center(56,keyHint(focus,layout),1);
    }
    static String keyHint(KeySync.Focus focus,String layout){
        boolean drums=PadGrid.DRUMS.equals(layout);
        int page=switch(focus){case SCALE->2;case PADS->3;default->1;};
        String next=page==3 && !drums?"LAYOUT":page==3?"ROOT":"NEXT";
        return page+(drums?"/3":"/4")+" CLICK "+next+" BACK";
    }
    void slot(SlotSelection.Face slot){
        header(OledText.context(slot.where()));
        var name=OledText.headline(slot.name());
        String detail=OledText.line(slot.track()),hint=OledText.line(slot.footer());
        int zoom=name.zoom();
        boolean two=!name.second().isEmpty();
        int height=two?15*zoom:7*zoom;
        int end=detail.isEmpty()?(hint.isEmpty()?64:51):45;
        int top=13+(end-13-height)/2;
        center(top,name.first(),zoom);
        if(two)center(top+8*zoom,name.second(),zoom);
        if(!detail.isEmpty())center(45,detail,1);
        if(!hint.isEmpty()){
            fill(4,54,W-8,1,true);
            center(56,hint,1);
        }
    }
    void session(SessionView page){
        header(page.header());
        center(18,page.mode(),2);
        center(39,OledText.line(page.range()),1);
        fill(4,51,W-8,1,true);
        center(55,OledText.line(page.hint()),1);
    }
    void history(String action){
        header("SELECT CLIP".equals(action)?"LOOP":"BITWIG");
        var words=OledText.headline(action);
        if(!words.second().isEmpty()){
            center(23,words.first(),words.zoom());center(39,words.second(),words.zoom());
        }else{
            int zoom=words.first().length()<=6?3:words.zoom();
            center((77-7*zoom)/2,words.first(),zoom);
        }
    }
    void parameter(Readout item){parameter(item,null);}
    void parameter(Readout item,String label){
        header(label==null?"VOL  LAST CLICKED":label);
        if(item==null){
            center(24,"CLICK A PARAMETER",1);
            center(40,"IN BITWIG",1);
            return;
        }
        center(17,OledText.line(item.name()),1);
        String value=OledText.line(item.value());
        int zoom=value.length()<=10?2:1;
        center(zoom==2?31:34,value,zoom);
        fill(3,53,122,9,true);
        fill(4,54,120,7,false);
        fill(5,55,Math.clamp(item.bars(),0,118),5,true);
    }
}
