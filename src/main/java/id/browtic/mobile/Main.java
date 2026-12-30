package id.browtic.mobile;

import android.accounts.AccountManager;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import org.json.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class Main extends AppCompatActivity {
    static JSONObject obj(Object... args) {
        JSONObject j=new JSONObject();
        try {for(int i=0;i<args.length;i+=2)j.put((String)args[i],args[i+1]);}
        catch(JSONException e){throw new IllegalArgumentException(e);}
        return j;
    }
    static JSONObject parse(String raw){try{return new JSONObject(raw);}catch(Exception e){return new JSONObject();}}
    static JSONArray array(String raw){try{return new JSONArray(raw);}catch(Exception e){return new JSONArray();}}
    static String text(InputStream stream)throws IOException{
        try(BufferedReader r=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
            StringBuilder b=new StringBuilder(); String line;
            while((line=r.readLine())!=null){b.append(line).append('\n');if(b.length()>2_000_000)throw new IOException();}
            return b.toString();
        }
    }
    String asset(String name){try{return text(getAssets().open(name));}catch(Exception e){return "";}}
    static String quote(String x){return JSONObject.quote(x).replace("\u2028","\\u2028").replace("\u2029","\\u2029");}
    static String trim(String x,int n){return x.substring(0,Math.min(n,x.length()));}
    static boolean https(String raw){
        try {URI u=new URI(raw);return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getRawUserInfo()==null&&!raw.contains("\\");}
        catch(Exception e){return false;}
    }
    static String origin(String raw){return "https://"+Uri.parse(raw).getAuthority();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    boolean incognito,ready,panel,dark;
    SharedPreferences store;
    JSONObject prefs;
    JSONArray history,bookmarks;
    String account;
    FrameLayout root,content;
    WebView shell;
    LinearProgressIndicator progress;
    final List<Tab> tabs=new ArrayList<>();
    int nextId;
    Tab current;
    Agent agent;
    boolean flag(String k){return prefs.optBoolean(k);}
    void pref(String k,Object v){
        try{prefs.put(k,v);}catch(Exception ignored){}
        if(!incognito)store.edit().putString("prefs",prefs.toString()).apply();
    }
    String scope(){return "local:"+account+":";}
    void profile(String name){
        account=name;
        if(!incognito)store.edit().putString("profile",name).apply();
        history=array(incognito?"[]":store.getString(scope()+"history","[]"));
        bookmarks=array(incognito?"[]":store.getString(scope()+"bookmarks","[]"));
    }
    void saveLists(){
        if(!incognito)store.edit().putString(scope()+"history",history.toString()).putString(scope()+"bookmarks",bookmarks.toString()).apply();
    }
    static JSONArray prepend(JSONArray data,JSONObject first,int max){
        JSONArray out=new JSONArray().put(first);
        for(int i=0;i<data.length()&&out.length()<max;i++){
            JSONObject item=data.optJSONObject(i);
            if(!first.optString("url").equals(item.optString("url")))out.put(item);
        }
        return out;
    }
    void color(){
        String theme=prefs.optString("theme");
        dark=incognito||theme.equals("Gelap")||theme.equals("Sistem")&&(getResources().getConfiguration().uiMode&48)==32;
        root.setBackgroundColor(Color.parseColor(incognito?"#11131b":dark?"#16092a":"#faf7ff"));
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);color();paint();}
    protected void onCreate(Bundle state){
        incognito=this instanceof Private;
        if(incognito)Private.initStorage();
        super.onCreate(state);
        store=getSharedPreferences("settings",MODE_PRIVATE);
        prefs=obj("theme","Sistem","engine","Google","zoom",100,"history",true,"restore",false,"js",true,"safe",true,"fill",true,
            "watch",true,"limit",10,"steps",3,"write",false,"auto",false,"notify",false);
        JSONObject saved=parse(store.getString("prefs","{}"));
        for(Iterator<String> it=saved.keys();it.hasNext();){String k=it.next();try{prefs.put(k,saved.opt(k));}catch(Exception ignored){}}
        profile(incognito?"":store.getString("profile",""));
        root=new FrameLayout(this);setContentView(root);color();
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();
        });
        root.requestApplyInsets();
        content=new FrameLayout(this);FrameLayout.LayoutParams box=new FrameLayout.LayoutParams(-1,-1);
        box.topMargin=dp(60);root.addView(content,box);
        progress=new LinearProgressIndicator(this);progress.setTrackThickness(dp(2));progress.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(3));lp.topMargin=dp(60);root.addView(progress,lp);
        agent=new Agent(this);
        if(incognito)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(!restoreTabs())addTab("",true);
        shell=new WebView(this);
        shell.setBackgroundColor(Color.TRANSPARENT);shell.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings ui=shell.getSettings();ui.setJavaScriptEnabled(true);ui.setAllowFileAccess(false);ui.setAllowContentAccess(false);
        ui.setTextZoom(100);ui.setDomStorageEnabled(false);
        shell.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return true;}
            public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri u=req.getUrl();String path=u.getPath();
                if(("https://ui.invalid"+path).equals(u.toString())&&Arrays.asList("/index.html","/style.css","/icons.js","/shell.js","/inter.woff2").contains(path)){
                    String type=path.endsWith(".js")?"application/javascript":path.endsWith(".css")?"text/css":path.endsWith(".woff2")?"font/woff2":"text/html";
                    try{return new WebResourceResponse(type,"UTF-8",getAssets().open(path.substring(1)));}catch(IOException ignored){}
                }
                return denied();
            }
        });
        shell.addJavascriptInterface(new Bridge(),"Native");
        root.addView(shell,new FrameLayout.LayoutParams(-1,-1));
        if(incognito){
            shell.clearCache(true);WebStorage.getInstance().deleteAllData();
            CookieManager.getInstance().removeAllCookies(ok->shell.loadUrl("https://ui.invalid/index.html"));
        }else shell.loadUrl("https://ui.invalid/index.html");
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            public void handleOnBackPressed(){if(panel)js("back()");else back();}
        });
        if(!incognito&&getIntent().getDataString()!=null){
            if(current.view!=null)addTab("",true);
            navigate(getIntent().getDataString());
        }
    }
    protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(incognito)addTab("",true);
        else if(intent.getDataString()!=null){addTab("",true);navigate(intent.getDataString());}
        js(intent.getBooleanExtra("results",false)?"show('drafts')":"close()");
    }
    static WebResourceResponse denied(){return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",new HashMap<>(),new ByteArrayInputStream(new byte[0]));}
    final class Bridge{
        @JavascriptInterface public void send(String raw){
            if(raw.length()>150000)return;
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())try{dispatch(new JSONObject(raw));}catch(Exception e){toast("Tindakan tidak tersedia di perangkat ini");}});
        }
    }
    void js(String code){if(ready&&!isDestroyed()&&!isFinishing())shell.evaluateJavascript(code,null);}
    void toast(String message){
        if(panel||current==null||current.url.isEmpty())js("toast("+quote(message)+")");
        else Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
    }
    void paint(){
        if(!ready||current==null||isDestroyed())return;
        JSONArray list=new JSONArray();for(Tab tab:tabs)list.put(tab.info());
        JSONObject state=obj("tabs",list,"current",current.id,"account",account,"incognito",incognito,"p",prefs,"dark",dark,
            "history",history,"bookmarks",bookmarks,"models",agent.publicModels(),"reports",agent.reports,"plan",agent.plan,"busy",agent.busy);
        js("paint(JSON.parse("+quote(state.toString())+"))");
    }
    void size(JSONObject data){
        panel=data.optBoolean("panel");
        if(incognito||data.optBoolean("secure"))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        int h=data.optBoolean("expanded")?-1:dp(60);
        if(shell.getLayoutParams().height!=h){shell.getLayoutParams().height=h;shell.requestLayout();}
    }
    class Tab{
        final int id=++nextId;
        String url="",title="Tab baru",group="";
        int load=100;WebView view;
        boolean alive=true;
        JSONObject info(){return obj("id",id,"title",title,"group",group,"url",url);}
        void configure(){
            if(view==null)return;
            WebSettings w=view.getSettings();
            w.setJavaScriptEnabled(flag("js"));w.setSafeBrowsingEnabled(flag("safe"));w.setTextZoom(prefs.optInt("zoom",100));
            view.setImportantForAutofill(!incognito&&flag("fill")?View.IMPORTANT_FOR_AUTOFILL_AUTO:View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            CookieManager.getInstance().setAcceptThirdPartyCookies(view,!incognito&&flag("cookies"));
        }
        void open(String address){
            if(!https(address))return;
            url=address;title=Uri.parse(url).getHost();
            if(view==null){
                view=new WebView(Main.this);WebSettings w=view.getSettings();
                w.setAllowFileAccess(false);w.setAllowContentAccess(false);w.setDomStorageEnabled(true);w.setBuiltInZoomControls(true);
                w.setUseWideViewPort(true);w.setLoadWithOverviewMode(true);w.setDisplayZoomControls(false);
                w.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                if(incognito)w.setCacheMode(WebSettings.LOAD_NO_CACHE);
                configure();
                view.setWebViewClient(new WebViewClient(){
                    public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                        if(!r.isForMainFrame())return false;
                        String to=r.getUrl().toString();
                        if(to.startsWith("http://")){v.loadUrl("https://"+to.substring(7));return true;}
                        return !https(to);
                    }
                    public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                        String host=r.getUrl().getHost();
                        if("ui.invalid".equals(host))return denied();
                        if("demo.invalid".equals(host)){
                            boolean two="2".equals(r.getUrl().getQueryParameter("page"));
                            return new WebResourceResponse("text/html","UTF-8",new ByteArrayInputStream(asset(two?"two.html":"one.html").getBytes(StandardCharsets.UTF_8)));
                        }
                        return null;
                    }
                    public void onPageStarted(WebView v,String to,Bitmap b){
                        if(!alive||v!=view)return;
                        if(!https(to)){v.stopLoading();return;}
                        if(!to.equals(url)){title=Uri.parse(to).getHost();agent.onNavigate(Tab.this);}
                        url=to;paint();
                    }
                    public void doUpdateVisitedHistory(WebView v,String to,boolean reload){
                        if(alive&&v==view&&https(to)){if(!url.equals(to))agent.onNavigate(Tab.this);url=to;paint();}
                    }
                    public void onPageFinished(WebView v,String to){
                        if(!alive||v!=view||!https(to)||!to.equals(v.getUrl()))return;
                        url=to;if(v.getTitle()!=null)title=trim(v.getTitle(),125);
                        if(!incognito&&flag("history")&&!to.startsWith("https://demo.invalid/")){
                            history=prepend(history,obj("title",title,"url",trim(url,4096),"time",System.currentTimeMillis()),400);saveLists();
                        }
                        agent.onLoaded(Tab.this);paint();
                    }
                    public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){if(alive)remove(Tab.this);return true;}
                });
                view.setWebChromeClient(new WebChromeClient(){
                    public void onProgressChanged(WebView v,int n){load=n;if(current==Tab.this)showProgress();}
                    public void onReceivedTitle(WebView v,String titleText){
                        if(alive&&v==view&&titleText!=null){title=trim(titleText,125);paint();}
                    }
                });
                view.setDownloadListener((to,ua,disposition,type,len)->download(to,ua,disposition,type));
                content.addView(view,-1,-1);
            }
            view.setVisibility(this==current?View.VISIBLE:View.INVISIBLE);
            view.loadUrl(address);paint();
        }
        void destroy(){
            alive=false;
            if(view!=null){content.removeView(view);view.stopLoading();view.destroy();view=null;}
        }
    }
    private boolean restoreTabs(){
        if(incognito||!flag("restore")||!flag("history"))return false;
        JSONArray snapshot=array(store.getString(scope()+"tabs","[]"));
        int position=0;
        for(int i=0;i<snapshot.length()&&i<32;i++){
            JSONObject item=snapshot.optJSONObject(i);
            if(item==null)continue;
            Tab tab=new Tab();
            String url=item.optString("url");
            if(!url.isEmpty()&&!https(url))continue;
            tab.url=url;tab.title=item.optString("title");tab.group=item.optString("group");
            if(item.optBoolean("active"))position=tabs.size();
            tabs.add(tab);
        }
        if(tabs.isEmpty())return false;
        select(tabs.get(position));return true;
    }
    protected void onStop(){
        super.onStop();
        if(!incognito&&flag("restore")&&flag("history")){
            JSONArray snapshot=new JSONArray();
            for(Tab tab:tabs)if(tab.url.length()<4096){
                snapshot.put(obj("url",tab.url,"title",tab.title,"group",tab.group,"active",tab==current));
            }
            store.edit().putString(scope()+"tabs",snapshot.toString()).apply();
        }
    }
    void showProgress(){
        progress.setVisibility(current.load>=100?View.GONE:View.VISIBLE);progress.setProgress(current.load);
    }
    Tab addTab(String url,boolean select){
        if(tabs.size()>=32){toast("Tutup tab sebelum menambah tab baru");return null;}
        Tab tab=new Tab();tabs.add(tab);
        if(select)select(tab);
        if(!url.isEmpty())tab.open(url);else paint();
        return tab;
    }
    void select(Tab tab){
        current=tab;
        if(tab.view==null&&!tab.url.isEmpty())tab.open(tab.url);
        for(Tab x:tabs)if(x.view!=null)x.view.setVisibility(tab==x?View.VISIBLE:View.INVISIBLE);
        if(tab.view!=null&&!flag("reduce")){tab.view.setAlpha(.4f);tab.view.animate().alpha(1).setDuration(180).start();}
        showProgress();paint();
    }
    void remove(Tab tab){
        agent.forget(tab);
        int i=tabs.indexOf(tab);tabs.remove(tab);tab.destroy();
        if(tabs.isEmpty()){
            if(incognito){finish();return;}
            addTab("",true);js("close()");
        }else if(tab==current)select(tabs.get(Math.min(i,tabs.size()-1)));
        else paint();
    }
    void back(){
        WebView v=current.view;
        if(v!=null&&v.canGoBack())v.goBack();
        else if(tabs.size()>1||incognito||v!=null)remove(current);
        else moveTaskToBack(true);
    }
    String search(String query){
        String template=switch(prefs.optString("engine")){
            case "Bing"->"https://www.bing.com/search?q=%s";
            case "DuckDuckGo"->"https://duckduckgo.com/?q=%s";
            case "Brave"->"https://search.brave.com/search?q=%s";
            case "Ecosia"->"https://www.ecosia.org/search?q=%s";
            case "Startpage"->"https://www.startpage.com/sp/search?query=%s";
            case "Kustom"->prefs.optString("template");
            default->"https://www.google.com/search?q=%s";
        };
        return template.replace("%s",Uri.encode(query));
    }
    void navigate(String input){
        hideKeyboard();
        String q=input.trim();
        if(q.startsWith("http://"))q="https://"+q.substring(7);
        if(!q.contains("://"))q=q.contains(".")&&!q.contains(" ")?"https://"+q:search(q);
        if(https(q)){agent.onNavigate(current);current.open(q);}
        else toast("Alamat HTTPS tidak valid");
    }
    void hideKeyboard(){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);}
    void download(String url,String ua,String disposition,String type){
        if(!https(url)){toast("Format unduhan tidak didukung");return;}
        String name=URLUtil.guessFileName(url,disposition,type).replaceAll("[^a-zA-Z0-9._-]","_");
        confirm("Download "+name+"?",origin(url)+"\nFile akan tersimpan di folder Download Android, termasuk saat samaran.",()->{
            try{
                DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                r.addRequestHeader("User-Agent",ua);
                getSystemService(DownloadManager.class).enqueue(r);toast("Download dimulai");
            }catch(Exception e){toast("Download tidak tersedia untuk tautan ini");}
        });
    }
    void confirm(String title,String message,Runnable yes){
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message).setNegativeButton("Batal",null).setPositiveButton("Lanjutkan",(d,i)->yes.run()).show();
    }
    void dispatch(JSONObject m)throws Exception{
        String action=m.getString("action"),value=m.optString("value","");
        int index=m.optInt("index",-1);
        WebView web=current.view;
        switch(action){
            case "ready"->{ready=true;paint();}
            case "layout"->size(m);
            case "navigate"->navigate(value);
            case "home"->{
                if(web!=null){agent.forget(current);current.destroy();current.alive=true;current.title="Tab baru";current.url="";current.load=100;showProgress();}
                hideKeyboard();paint();
            }
            case "back"->back();
            case "forward"->{if(web!=null&&web.canGoForward())web.goForward();}
            case "reload"->{if(web!=null)web.reload();}
            case "share"->{if(web!=null)startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,current.url),"Bagikan"));}
            case "new"->{hideKeyboard();addTab("",true);}
            case "private"->{if(incognito)addTab("",true);else startActivity(new Intent(this,Private.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
            case "normal"->{if(incognito)startActivity(new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
            case "select","remove"->{for(Tab tab:tabs)if(tab.id==index){if(action.equals("select"))select(tab);else remove(tab);break;}}
            case "group"->{current.group=trim(value,50);paint();}
            case "mark"->{
                if(web==null||incognito){toast("Buka situs di tab biasa untuk menyimpan bookmark");return;}
                bookmarks=prepend(bookmarks,obj("title",current.title,"url",current.url),300);saveLists();paint();toast("Bookmark tersimpan");
            }
            case "forget","unmark"->{(action.equals("forget")?history:bookmarks).remove(index);saveLists();paint();}
            case "erase"->{
                String choices=m.getJSONArray("selected").toString();
                confirm("Hapus data yang dipilih?","Data yang dihapus tidak bisa dipulihkan.",()->{
                    if(choices.contains("hist")){
                        store.edit().remove(scope()+"tabs").apply();
                        pref("restore",false);
                        history=new JSONArray();saveLists();for(Tab x:tabs)if(x.view!=null)x.view.clearHistory();}
                    if(choices.contains("cache"))shell.clearCache(true);
                    if(choices.contains("draft"))agent.clear();
                    if(choices.contains("cookie")){
                        agent.cancel();for(Tab x:tabs)x.destroy();tabs.clear();current=null;
                        CookieManager.getInstance().removeAllCookies(ok->CookieManager.getInstance().flush());
                        WebStorage.getInstance().deleteAllData();WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
                        addTab("",true);
                    }
                    js("close()");paint();toast("Data dihapus");
                });
            }
            case "pref"->{
                String k=m.getString("key");
                if(!prefs.has(k)&&!k.matches("(role|backup)[012]|template|cookies|reduce"))return;
                if(k.matches("(role|backup)[012]")&&value.length()>0&&value.equals(prefs.optString((k.startsWith("role")?"backup":"role")+k.charAt(k.length()-1)))){
                    paint();toast("Gunakan model cadangan yang berbeda");return;
                }
                if(k.equals("write")||k.startsWith("role")||k.startsWith("backup"))agent.cancel();
                pref(k,m.get("value"));if(!incognito&&(!flag("history")||!flag("restore")))store.edit().remove(scope()+"tabs").apply();color();for(Tab x:tabs)x.configure();paint();
                if(k.equals("notify")&&flag(k)&&Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},42);
            }
            case "downloads"->startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            case "notifications"->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            case "passwords"->startActivity(new Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE,Uri.parse("package:"+getPackageName())));
            case "defaultApp"->{
                if(Build.VERSION.SDK_INT>=29){
                    android.app.role.RoleManager rm=getSystemService(android.app.role.RoleManager.class);
                    if(rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)){toast("Browtic sudah menjadi browser default");return;}
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER),7);
                }else startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            }
            case "license"->new MaterialAlertDialogBuilder(this).setTitle("Inter · Lucide").setMessage(asset("inter.txt")+"\n"+asset("lucide-react.txt")).setPositiveButton("Tutup",null).show();
            case "voice"->startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),3);
            case "choose","logout"->{
                if(incognito){toast("Profil tersedia di tab biasa");return;}
                if(action.equals("logout"))switchProfile("");
                else startActivityForResult(AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},"Pilih profil lokal Browtic",null,null,null),5);
            }
            default->{if(incognito)toast("Gunakan tab biasa untuk AI");else agent.action(action,m);}
        }
    }
    void switchProfile(String name){
        if(name.equals(account))return;
        confirm("Ganti profil lokal?","Semua tab biasa dan hasil AI akan ditutup. Cookie situs dan setelan AI tetap digunakan bersama.",()->{
            agent.clear();for(Tab x:tabs)x.destroy();tabs.clear();profile(name);current=null;addTab("",true);js("close()");
        });
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null)return;
        if(code==5){
            String name=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
            if(name!=null)switchProfile(name);
        }
        if(code==3){
            ArrayList<String> lines=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(lines!=null&&!lines.isEmpty())js("speech("+quote(lines.get(0))+")");
        }
    }
    void notifyDone(){
        if(!flag("notify")||incognito)return;
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        nm.createNotificationChannel(new NotificationChannel("tasks","Tugas AI",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class).putExtra("results",true),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(47,new Notification.Builder(this,"tasks").setContentTitle("Tugas Browtic selesai").setContentText("Ketuk untuk meninjau hasil AI").setSmallIcon(R.drawable.icon).setContentIntent(open).setAutoCancel(true).build());
    }
    protected void onDestroy(){
        ready=false;agent.shutdown();for(Tab x:tabs)x.destroy();
        if(incognito){shell.clearCache(true);CookieManager.getInstance().removeAllCookies(null);WebStorage.getInstance().deleteAllData();}
        root.removeView(shell);shell.destroy();super.onDestroy();
    }
}
