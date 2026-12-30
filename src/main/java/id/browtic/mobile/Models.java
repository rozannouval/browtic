package id.browtic.mobile;

import android.security.keystore.*;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static id.browtic.mobile.Main.*;

final class Models {
    private final Main app;
    private final LinkedHashMap<String,JSONObject> entries=new LinkedHashMap<>();
    private volatile HttpsURLConnection connection;
    private volatile long generation;

    Models(Main app){
        this.app=app;
        if(app.incognito)return;
        JSONArray saved=array(app.store.getString("models","[]"));
        for(int i=0;i<saved.length();i++){
            JSONObject m=saved.optJSONObject(i);
            entries.put(m.optString("id"),m);
        }
        if(!app.store.contains("models"))migrate();
    }
    private void migrate(){
        String[] presets={"https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","https://api.openai.com/v1/chat/completions","https://openrouter.ai/api/v1/chat/completions"};
        for(int i=0;i<4;i++){
            String name=app.store.getString("m"+i,""),key=app.store.getString("k"+i,"");
            if(name.isEmpty()||key.isEmpty())continue;
            String id=UUID.randomUUID().toString(),url=presets[app.store.getInt("p"+i,0)];
            entries.put(id,obj("id",id,"model",name,"name",name,"key",key,"url",url));
            String prefix=i%2==0?"role":"backup";
            if(i<2)app.pref(prefix+0,id);
            app.pref(prefix+(i<2?1:2),id);
        }
        persist();
    }
    JSONArray list(){
        JSONArray out=new JSONArray();
        for(JSONObject m:entries.values())out.put(obj("name",m.optString("name"),"model",m.optString("model"),"url",m.optString("url"),"id",m.optString("id")));
        return out;
    }
    void persist(){
        android.content.SharedPreferences.Editor e=app.store.edit().putString("models",new JSONArray(entries.values()).toString());
        for(int i=0;i<4;i++)e.remove("k"+i).remove("m"+i).remove("p"+i);
        e.apply();
    }
    void save(JSONObject m)throws Exception{
        String id=m.optString("id"),secret=m.optString("key"),url=m.optString("url"),model=m.optString("model");
        if(!https(url)||model.isEmpty()||url.contains("?")||url.contains("#")||secret.contains("\n")||secret.contains("\r"))throw new IOException();
        if(id.isEmpty())id=UUID.randomUUID().toString();
        JSONObject old=entries.get(id);
        if(secret.isEmpty()&&(old==null||!old.optString("url").equals(url)))throw new IOException();
        entries.put(id,obj("id",id,"key",secret.isEmpty()?old.optString("key"):crypt(secret,true),"name",trim(m.optString("name"),80),"url",url,"model",model));
        if(entries.size()==1)for(int i=0;i<3;i++)app.pref("role"+i,id);
        persist();
    }
    void remove(String id){
        entries.remove(id);
        for(int i=0;i<3;i++)for(String k:new String[]{"role"+i,"backup"+i})if(id.equals(app.prefs.optString(k)))app.pref(k,"");
        persist();
    }
    private SecretKey key()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias("api"))return (SecretKey)store.getKey("api",null);
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder("api",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
        return gen.generateKey();
    }
    private String crypt(String value,boolean encrypt)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        if(encrypt){
            cipher.init(Cipher.ENCRYPT_MODE,key());
            return Base64.getEncoder().encodeToString(cipher.getIV())+"."+Base64.getEncoder().encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        }
        String[] parts=value.split("[.]");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.getDecoder().decode(parts[0])));
        return new String(cipher.doFinal(Base64.getDecoder().decode(parts[1])),StandardCharsets.UTF_8);
    }
    JSONObject[] config(int role){
        return new JSONObject[]{entries.get(app.prefs.optString("role"+role)),entries.get(app.prefs.optString("backup"+role))};
    }
    String description(int role){
        StringBuilder b=new StringBuilder();
        for(JSONObject model:config(role))if(model!=null){
            if(b.length()>0)b.append("\nCadangan: ");
            b.append(model.optString("model")).append(" · ").append(origin(model.optString("url")));
        }
        return b.toString();
    }
    void cancel(){generation++;HttpsURLConnection c=connection;if(c!=null)new Thread(c::disconnect).start();}
    String call(JSONObject[] config,String prompt)throws Exception{
        long token=generation;
        String error="Layanan tidak tersedia";
        for(JSONObject m:config){
            if(m==null||token!=generation)continue;
            HttpsURLConnection c=(HttpsURLConnection)new URL(m.getString("url")).openConnection();
            connection=c;
            try{
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(75000);c.setDoOutput(true);
                c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");
                c.setRequestProperty("Authorization","Bearer "+crypt(m.getString("key"),false));
                byte[] data=obj("model",m.getString("model"),"messages",new JSONArray().put(obj("role","user","content",prompt))).toString().getBytes(StandardCharsets.UTF_8);
                if(token!=generation)break;
                try(OutputStream os=c.getOutputStream()){os.write(data);}
                int code=c.getResponseCode();
                if(code!=200){
                    error=m.optString("name")+" · HTTP "+code;
                    if(code==429||code==408||code==404||code==402||code>=500)continue;
                    break;
                }
                String out=new JSONObject(text(c.getInputStream())).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim();
                if(!out.isEmpty()&&!out.equals("null"))return out;
                error="Jawaban kosong";
            }catch(IOException e){error="Tidak dapat terhubung ke penyedia AI";}
            finally{c.disconnect();connection=null;}
        }
        throw new IOException(error);
    }
}
