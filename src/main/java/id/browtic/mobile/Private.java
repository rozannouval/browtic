package id.browtic.mobile;
import android.webkit.WebView;

public final class Private extends Main {
    private static boolean configured;
    static void initStorage(){
        if(!configured){
            WebView.setDataDirectorySuffix("samaran");
            configured=true;
        }
    }
}