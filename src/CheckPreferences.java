package movestudio;

import java.lang.reflect.Proxy;
import com.bitwig.extension.controller.api.*;
import com.bitwig.extension.callback.EnumValueChangedCallback;

final class CheckPreferences {
    static void run(){
        int[] count={0};
        EnumValueChangedCallback[] listener={null};
        var proxy=Proxy.newProxyInstance(Setting.class.getClassLoader(),
            new Class<?>[]{Setting.class,SettableEnumValue.class},(_,method,args)->{
                switch(method.getName()){
                    case "hide" -> count[0]--;
                    case "show" -> count[0]++;
                    case "addValueObserver" -> listener[0]=(EnumValueChangedCallback)args[0];
                    default -> throw new AssertionError(method.getName());
                }
                return null;
            });
        var panel=new DiagnosticPanel();
        panel.include(proxy,new Object());
        panel.bind((SettableEnumValue)proxy);
        assert count[0]==-1;
        listener[0].valueChanged("Show");
        assert count[0]==0;
        new DiagnosticPanel().display(false);
        assert count[0]==0;
        listener[0].valueChanged("Hide");
        assert count[0]==-1;
        System.out.println("PASS Diagnostics default, restore, isolation and hide without preference writes");
    }
}
