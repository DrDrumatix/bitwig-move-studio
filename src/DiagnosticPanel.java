package movestudio;

import java.util.ArrayList;
import com.bitwig.extension.controller.api.*;
import com.bitwig.extension.callback.EnumValueChangedCallback;

/** Per-controller visibility only. Leave the original preference keys and observers intact. */
final class DiagnosticPanel {
    private final ArrayList<Setting> rows=new ArrayList<>();
    void include(Object... values){
        for(Object value:values)if(value instanceof Setting setting)rows.add(setting);
    }
    void bind(SettableEnumValue choice){
        display(false);
        choice.addValueObserver((EnumValueChangedCallback)value->display("Show".equals(value)));
    }
    void display(boolean visible){
        for(Setting row:rows){
            if(visible)row.show();
            else row.hide();
        }
    }
}
