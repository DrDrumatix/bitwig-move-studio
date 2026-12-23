package movestudio;

import java.text.Normalizer;
import java.util.Locale;

/** A 5 x 7 glyph plus spacing fits 21 times on the 128 pixel display. */
final class OledText {
    static final int COLUMNS=21;
    private OledText(){}
    static String clean(String raw){
        if(raw==null || raw.isEmpty())return "";
        String s=Readout.clean(raw.replace('×','X').replace('–','-').replace('—','-')
            .replace('→','>').replace('←','<').replace('’','\'').replace("…","...")
            .replace(' ',' ').replace("±","+/-").replace("ß","SS")).toUpperCase(Locale.ROOT);
        s=s.replace('“','\'').replace('”','\'').replace('"','\'').replace('‘','\'')
            .replace('{','[').replace('}',']').replace('\\','/').replace(';',':')
            .replace("•","-").replace("♫","NOTE").replace("ø","O").replace("Ø","O")
            .replace("Æ","AE").replace("Œ","OE").replace("Ł","L");
        if(!s.chars().allMatch(c->c<128))s=Normalizer.normalize(s,Normalizer.Form.NFKD);
        StringBuilder out=new StringBuilder();
        boolean missing=false;
        for(int i=0;i<s.length();){
            int c=s.codePointAt(i);i+=Character.charCount(c);
            if(Character.getType(c)==Character.NON_SPACING_MARK || Character.getType(c)==Character.FORMAT)continue;
            if(Screen.CHARS.indexOf(c)>=0){out.append((char)c);missing=false;}
            else if(!missing){out.append('?');missing=true;}
        }
        return out.toString();
    }
    static String line(String raw){return Readout.fit(clean(raw),COLUMNS);}
    static String context(String where){
        String s=clean(where);
        if(s.matches("T[0-9]+ S[0-9]+"))s="SLOT "+s;
        else if(s.matches("T[0-9]+"))s="TRACK "+s.substring(1);
        else if(s.matches("S[0-9]+( .*)?"))s="SCENE "+s.substring(1);
        return Readout.fit(s,COLUMNS);
    }
    record Lines(String first,String second,int zoom){}
    static Lines headline(String raw){
        String s=clean(raw);
        if(s.length()<=10)return new Lines(s,"",2);
        int split=boundary(s,10);
        if(split>0)return new Lines(s.substring(0,split),s.substring(split+1),2);
        if(s.length()<=COLUMNS)return new Lines(s,"",1);
        split=boundary(s,COLUMNS);
        if(split>0)return new Lines(s.substring(0,split),s.substring(split+1),1);
        if(s.length()<=2*COLUMNS)return new Lines(s.substring(0,COLUMNS),s.substring(COLUMNS).stripLeading(),1);
        // Preserve both ends of a long identifier, including a take number.
        return new Lines(s.substring(0,19).stripTrailing()+"..",s.substring(Math.max(19,s.length()-21)).stripLeading(),1);
    }
    private static int boundary(String s,int max){
        int best=-1;
        for(int i=Math.max(1,s.length()-max-1);i<=max && i<s.length()-1;i++){
            if(s.charAt(i)==' ' && (best<0 || Math.abs(2*i+1-s.length())<Math.abs(2*best+1-s.length())))best=i;
        }
        return best;
    }
}
