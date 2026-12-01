package il.co.aichat.hebrew;

import android.app.*;
import android.os.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.*;
import android.bluetooth.*;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import javax.net.ssl.*;
import java.security.*;
import java.security.cert.*;

public class MainActivity extends Activity {
    // Android 4.x may support TLS 1.2 but leave it disabled by default; enable it when available.
    static class Tls12SocketFactory extends SSLSocketFactory {
      private final SSLSocketFactory delegate;
      Tls12SocketFactory(SSLSocketFactory factory){delegate=factory;}
      private Socket tune(Socket socket){
        if(socket instanceof SSLSocket){
          SSLSocket ssl=(SSLSocket)socket;
          try {
            Set<String> supported=new HashSet<String>(Arrays.asList(ssl.getSupportedProtocols()));
            if(supported.contains("TLSv1.2")) ssl.setEnabledProtocols(new String[]{"TLSv1.2"});
          } catch(Exception ignored){}
        }
        return socket;
      }
      public Socket createSocket() throws IOException{return tune(delegate.createSocket());}
      public String[] getDefaultCipherSuites(){return delegate.getDefaultCipherSuites();}
      public String[] getSupportedCipherSuites(){return delegate.getSupportedCipherSuites();}
      public Socket createSocket(Socket s,String host,int port,boolean autoClose)throws IOException{return tune(delegate.createSocket(s,host,port,autoClose));}
      public Socket createSocket(String host,int port)throws IOException{return tune(delegate.createSocket(host,port));}
      public Socket createSocket(String host,int port,java.net.InetAddress local,int localPort)throws IOException{return tune(delegate.createSocket(host,port,local,localPort));}
      public Socket createSocket(java.net.InetAddress host,int port)throws IOException{return tune(delegate.createSocket(host,port));}
      public Socket createSocket(java.net.InetAddress address,int port,java.net.InetAddress local,int localPort)throws IOException{return tune(delegate.createSocket(address,port,local,localPort));}
    }
    // Gemini uses Google's published CA bundle in addition to the device trust store.
    // Normal certificate-chain and hostname validation remain enabled.
    SSLSocketFactory geminiSocketFactory() throws Exception {
      KeyStore combined=KeyStore.getInstance(KeyStore.getDefaultType());
      combined.load(null,null);
      TrustManagerFactory systemTmf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      systemTmf.init((KeyStore)null);
      int index=0;
      for(TrustManager tm:systemTmf.getTrustManagers()){
        if(tm instanceof X509TrustManager){
          for(X509Certificate cert:((X509TrustManager)tm).getAcceptedIssuers())
            combined.setCertificateEntry("system-"+(index++),cert);
        }
      }
      CertificateFactory cf=CertificateFactory.getInstance("X.509");
      InputStream roots=getResources().openRawResource(R.raw.google_roots);
      try {
        Collection<? extends java.security.cert.Certificate> certs=cf.generateCertificates(roots);
        for(java.security.cert.Certificate cert:certs)
          combined.setCertificateEntry("google-"+(index++),cert);
      } finally { roots.close(); }
      TrustManagerFactory tmf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      tmf.init(combined);
      SSLContext context=SSLContext.getInstance("TLS");
      context.init(null,tmf.getTrustManagers(),new SecureRandom());
      return context.getSocketFactory();
    }
    void enableTls12(HttpsURLConnection connection, boolean gemini) throws Exception {
      SSLSocketFactory factory=gemini?geminiSocketFactory():(SSLSocketFactory)SSLSocketFactory.getDefault();
      if(Build.VERSION.SDK_INT>=16 && Build.VERSION.SDK_INT<=19)
        factory=new Tls12SocketFactory(factory);
      connection.setSSLSocketFactory(factory);
    }
    LinearLayout root, messages; EditText input; ScrollView scroll; TextView status;
    android.content.SharedPreferences prefs; JSONArray history=new JSONArray();
    BluetoothAdapter btAdapter; BluetoothSocket btSocket; InputStream btIn; OutputStream btOut;
    volatile boolean btRunning=false; final Object btWriteLock=new Object();
    final UUID SPP_UUID=UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    final int ink=Color.rgb(30,38,58), muted=Color.rgb(112,124,145), purple=Color.rgb(99,82,220);
    public void onCreate(Bundle b){
      super.onCreate(b);
      // Keep the window setup compatible with Android 4.1.2 (API 16).
      prefs=getSharedPreferences("chat",0);
      btAdapter=BluetoothAdapter.getDefaultAdapter();
      // Migrate the old Gemini default to a currently recommended model for new API projects.
      String savedGeminiModel=prefs.getString("model_gemini","gemini-3.8-flash");
      if("gemini-2.5-flash".equals(savedGeminiModel) || savedGeminiModel.length()==0)
        prefs.edit().putString("model_gemini","gemini-3.8-flash").apply();
      String savedGeminiEndpoint=prefs.getString("endpoint_gemini","");
      if(savedGeminiEndpoint.length()==0 || savedGeminiEndpoint.equals("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
        prefs.edit().putString("endpoint_gemini","https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent").apply();
      try { history=new JSONArray(prefs.getString("history","[]")); } catch(Exception e) { history=new JSONArray(); }
      build();
      load();
    }
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    void build(){
      root=new LinearLayout(this);root.setOrientation(1);root.setPadding(18,12,18,12);root.setBackgroundColor(Color.rgb(246,247,252));setContentView(root);
      LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(4,8,4,14);
      TextView logo=text("✦",25,Color.WHITE,true);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(purple,18));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(48,48);top.addView(logo,lp);
      LinearLayout brand=new LinearLayout(this);brand.setOrientation(1);brand.setPadding(12,0,0,0);brand.addView(text("צ׳אט AI",21,ink,true));brand.addView(text("העוזר החכם שלך",12,muted,false));top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
      TextView bluetooth=text("↔",23,ink,true);bluetooth.setGravity(Gravity.CENTER);bluetooth.setOnClickListener(v->chooseBluetoothDevice());top.addView(bluetooth,new LinearLayout.LayoutParams(44,48));
      TextView settings=text("⚙",24,ink,true);settings.setGravity(Gravity.CENTER);settings.setOnClickListener(v->settings());top.addView(settings,new LinearLayout.LayoutParams(44,48));
      TextView fresh=text("＋ שיחה חדשה",13,purple,true);fresh.setGravity(Gravity.CENTER);fresh.setPadding(12,10,12,10);fresh.setBackground(shape(Color.WHITE,22));fresh.setOnClickListener(v->{history=new JSONArray();messages.removeAllViews();welcome();save();});top.addView(fresh);
      root.addView(top);
      status=text("●  מוכן לשיחה",12,Color.rgb(36,151,111),false);status.setPadding(4,0,0,10);root.addView(status);
      scroll=new ScrollView(this);scroll.setFillViewport(true);messages=new LinearLayout(this);messages.setOrientation(1);messages.setPadding(0,8,0,12);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
      LinearLayout composer=new LinearLayout(this);composer.setGravity(Gravity.CENTER_VERTICAL);composer.setPadding(8,8,8,8);composer.setBackground(shape(Color.WHITE,25));
      input=new EditText(this);input.setTextSize(15);input.setTextColor(ink);input.setHintTextColor(muted);input.setHint("כתבו הודעה...");input.setSingleLine(false);input.setMinLines(1);input.setMaxLines(4);input.setPadding(10,8,10,8);input.setBackgroundColor(Color.TRANSPARENT);composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
      TextView send=text("➤",21,Color.WHITE,true);send.setGravity(Gravity.CENTER);send.setBackground(shape(purple,22));LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(46,46);sp.leftMargin=6;composer.addView(send,sp);send.setOnClickListener(v->send());
      root.addView(composer);TextView foot=text("התשובות נוצרות באמצעות שירות AI חיצוני",10,muted,false);foot.setGravity(Gravity.CENTER);foot.setPadding(0,7,0,0);root.addView(foot);

    }
    void welcome(){TextView title=text("שלום! 👋",25,ink,true);title.setGravity(Gravity.RIGHT);title.setPadding(4,22,4,4);messages.addView(title);TextView sub=text("אני כאן כדי לעזור לך לחשוב, ללמוד, ליצור ולפתור בעיות. במה נתחיל?",15,muted,false);sub.setGravity(Gravity.RIGHT);sub.setPadding(4,4,4,20);messages.addView(sub);String[] tips={"הסבר לי נושא מורכב בפשטות","עזור לי לכתוב משהו","תן לי רעיונות לפרויקט"};for(String s:tips){TextView t=text("✧  "+s,14,purple,true);t.setGravity(Gravity.RIGHT);t.setPadding(14,14,14,14);t.setBackground(shape(Color.WHITE,18));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=9;messages.addView(t,p);t.setOnClickListener(v->{input.setText(s);send();});}}
    void bubble(String s,boolean user){TextView t=text(s,15,user?Color.WHITE:ink,false);t.setTextIsSelectable(true);t.setGravity(Gravity.RIGHT);t.setPadding(15,12,15,12);t.setBackground(shape(user?purple:Color.WHITE,18));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.leftMargin=user?42:0;p.rightMargin=user?0:42;p.bottomMargin=10;messages.addView(t,p);scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
    void send(){String q=input.getText().toString().trim();if(q.length()==0)return;String provider=prefs.getString("provider","openai");
      String key=prefs.getString("gemini".equals(provider)?"key_gemini":"key_openai","");
      boolean relay="gemini".equals(provider) && prefs.getBoolean("gemini_proxy",false);
      if(key.length()==0 && !relay){settings();Toast.makeText(this,"יש להגדיר מפתח API או להפעיל שרת מחשב",Toast.LENGTH_LONG).show();return;}input.setText("");bubble(q,true);try{JSONObject m=new JSONObject();m.put("role","user");m.put("content",q);history.put(m);save();}catch(Exception e){}status.setText("●  חושב...");new Thread(()->ask(key,q)).start();}
    void ask(String key,String q){ask(key,q,false);}
    void ask(String key,String q,boolean replyToBluetooth){HttpURLConnection c=null;try{
      String provider=prefs.getString("provider","openai");
      String model=prefs.getString("gemini".equals(provider)?"model_gemini":"model_openai","gemini".equals(provider)?"gemini-3.8-flash":"gpt-4o-mini");
      boolean relay="gemini".equals(provider) && prefs.getBoolean("gemini_proxy",false);
      String endpoint=relay?prefs.getString("gemini_proxy_url","http://192.168.1.100:8765/gemini"):prefs.getString("gemini".equals(provider)?"endpoint_gemini":"endpoint_openai","gemini".equals(provider)?"https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent":"https://api.openai.com/v1/chat/completions");
      c=(HttpURLConnection)new URL(endpoint).openConnection();if(c instanceof HttpsURLConnection)enableTls12((HttpsURLConnection)c,"gemini".equals(provider));c.setRequestMethod("POST");c.setConnectTimeout(25000);c.setReadTimeout(60000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
      if(relay){c.setRequestProperty("X-Relay-Token",prefs.getString("gemini_proxy_token",""));c.setRequestProperty("X-Gemini-Model",model);}
      JSONObject body=new JSONObject();
      if("gemini".equals(provider)){
        if(!relay)c.setRequestProperty("x-goog-api-key",key);
        JSONArray contents=new JSONArray();
        for(int i=0;i<history.length();i++){
          JSONObject item=history.getJSONObject(i);String role=item.optString("role");
          if(!"user".equals(role)&&!"assistant".equals(role))continue;
          JSONObject part=new JSONObject();part.put("text",item.optString("content"));
          JSONObject content=new JSONObject();content.put("role","assistant".equals(role)?"model":"user");content.put("parts",new JSONArray().put(part));contents.put(content);
        }
        body.put("contents",contents);
        JSONObject generation=new JSONObject();generation.put("temperature",0.7);body.put("generationConfig",generation);
      } else {
        c.setRequestProperty("Authorization","Bearer "+key);
        body.put("model",model);body.put("messages",history);body.put("temperature",0.7);
      }
      OutputStream os=c.getOutputStream();os.write(body.toString().getBytes("UTF-8"));os.close();int code=c.getResponseCode();InputStream is=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=is.read(buf))>0)out.write(buf,0,n);is.close();JSONObject response=new JSONObject(new String(out.toByteArray(),"UTF-8"));
      if(code<200||code>=300)throw new Exception(response.optJSONObject("error")!=null?response.getJSONObject("error").optString("message","שגיאת שרת"):("HTTP "+code));
      String answer;
      if("gemini".equals(provider)){
        JSONArray candidates=response.getJSONArray("candidates");JSONObject candidate=candidates.getJSONObject(0);JSONArray parts=candidate.getJSONObject("content").getJSONArray("parts");StringBuilder sb=new StringBuilder();for(int i=0;i<parts.length();i++)sb.append(parts.getJSONObject(i).optString("text",""));answer=sb.toString();
      } else answer=response.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
      JSONObject a=new JSONObject();a.put("role","assistant");a.put("content",answer);history.put(a);save();
      if(replyToBluetooth)sendBluetoothPacket("phone_message",answer);
      runOnUiThread(()->{bubble(answer,false);status.setText("●  מוכן לשיחה");});
      }catch(Exception e){String err="לא הצלחתי לקבל תשובה: "+e.getMessage()+"\\nבדקו חיבור לאינטרנט ואת הגדרות ה־API.";
      if(replyToBluetooth)sendBluetoothPacket("phone_message",err);
      runOnUiThread(()->{bubble(err,false);status.setText("●  נדרשת בדיקה");});}
      finally{if(c!=null)c.disconnect();}}
    void save(){prefs.edit().putString("history",history.toString()).apply();}

    void chooseBluetoothDevice(){
      if(btAdapter==null){new AlertDialog.Builder(this).setMessage("במכשיר זה אין Bluetooth").setPositiveButton("סגירה",null).show();return;}
      if(!btAdapter.isEnabled()){
        try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),101);}
        catch(Exception e){Toast.makeText(this,"לא ניתן להפעיל Bluetooth",Toast.LENGTH_LONG).show();}
        return;
      }
      Set<BluetoothDevice> paired=btAdapter.getBondedDevices();
      if(paired==null||paired.isEmpty()){
        new AlertDialog.Builder(this).setTitle("אין מכשירים משויכים").setMessage("תחילה שייך את הטלפון למחשב בהגדרות Bluetooth של Android ו-Windows, ואז נסה שוב.").setPositiveButton("הבנתי",null).show();return;
      }
      final ArrayList<BluetoothDevice> devices=new ArrayList<BluetoothDevice>(paired);
      String[] names=new String[devices.size()];
      for(int i=0;i<devices.size();i++){
        BluetoothDevice d=devices.get(i);String name=d.getName();
        names[i]=(name==null||name.length()==0?"מכשיר Bluetooth":name)+"\\n"+d.getAddress();
      }
      new AlertDialog.Builder(this).setTitle("בחר מחשב לחיבור").setItems(names,(dialog,which)->connectBluetooth(devices.get(which))).setNegativeButton("ביטול",null).show();
    }

    void connectBluetooth(BluetoothDevice device){
      closeBluetooth();btRunning=true;status.setText("●  מתחבר ל-Bluetooth...");
      new Thread(()->{
        BluetoothSocket socket=null;
        try{
          btAdapter.cancelDiscovery();
          socket=device.createRfcommSocketToServiceRecord(SPP_UUID);
          socket.connect();
          btSocket=socket;btIn=socket.getInputStream();btOut=socket.getOutputStream();
          runOnUiThread(()->status.setText("●  Bluetooth מחובר: "+device.getName()));
          BufferedReader reader=new BufferedReader(new InputStreamReader(btIn,"UTF-8"));
          String line;
          while(btRunning&&(line=reader.readLine())!=null){
            try{
              JSONObject packet=new JSONObject(line);
              if("browser_message".equals(packet.optString("type")))handleBrowserMessage(packet.optString("text",""));
            }catch(Exception ignored){}
          }
        }catch(Exception e){
          final String error=e.getMessage()==null?"לא ניתן להתחבר":e.getMessage();
          runOnUiThread(()->{status.setText("●  Bluetooth נותק: "+error);Toast.makeText(this,"בדוק שהגישור במחשב פועל",Toast.LENGTH_LONG).show();});
        }finally{
          btRunning=false;
          try{if(socket!=null)socket.close();}catch(Exception ignored){}
          if(btSocket==socket){btSocket=null;btIn=null;btOut=null;}
        }
      }).start();
    }

    void closeBluetooth(){
      btRunning=false;
      try{if(btSocket!=null)btSocket.close();}catch(Exception ignored){}
      btSocket=null;btIn=null;btOut=null;
    }

    void sendBluetoothPacket(String type,String message){
      try{
        JSONObject packet=new JSONObject();packet.put("type",type);packet.put("text",message);
        synchronized(btWriteLock){
          if(btOut==null)throw new IOException("Bluetooth אינו מחובר");
          btOut.write((packet.toString()+"\\n").getBytes("UTF-8"));btOut.flush();
        }
      }catch(Exception e){android.util.Log.e("PhoneLink","Bluetooth send failed",e);}
    }

    void handleBrowserMessage(String question){
      final String q=question==null?"":question.trim();if(q.length()==0)return;
      runOnUiThread(()->{bubble("מהדפדפן: "+q,true);status.setText("●  קיבלתי שאלה מהדפדפן");});
      try{JSONObject m=new JSONObject();m.put("role","user");m.put("content",q);history.put(m);save();}catch(Exception ignored){}
      String provider=prefs.getString("provider","openai");
      String key=prefs.getString("gemini".equals(provider)?"key_gemini":"key_openai","");
      boolean relay="gemini".equals(provider)&&prefs.getBoolean("gemini_proxy",false);
      if(key.length()==0&&!relay){
        String message="יש להגדיר מפתח API באפליקציה לפני שליחת שאלות מהדפדפן.";
        runOnUiThread(()->{bubble(message,false);status.setText("●  נדרשת הגדרת API");});
        sendBluetoothPacket("phone_message",message);return;
      }
      new Thread(()->ask(key,q,true)).start();
    }

    protected void onDestroy(){closeBluetooth();super.onDestroy();}
    void load(){try{if(history.length()==0){welcome();return;}for(int i=0;i<history.length();i++){JSONObject m=history.getJSONObject(i);bubble(m.optString("content"),"user".equals(m.optString("role")));}}catch(Exception e){history=new JSONArray();welcome();}}
    void settings(){
      // Preserve an older single key as the OpenAI key during upgrade.
      if(!prefs.contains("key_openai") && prefs.contains("key")) {
        prefs.edit().putString("key_openai",prefs.getString("key","")).apply();
      }
      final String geminiDefaultUrl="https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
      final String openaiDefaultUrl="https://api.openai.com/v1/chat/completions";
      ScrollView scroller=new ScrollView(this);
      LinearLayout box=new LinearLayout(this);box.setPadding(18,8,18,8);box.setOrientation(1);scroller.addView(box);
      TextView activeTitle=text("באיזה שירות להשתמש בצ׳אט?",14,ink,true);box.addView(activeTitle);
      Spinner provider=new Spinner(this);
      String[] providers={"GPT – OpenAI","Gemini – Google"};
      provider.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,providers));
      provider.setSelection("gemini".equals(prefs.getString("provider","openai"))?1:0);
      box.addView(provider);
      TextView note=text("בחרו את השירות הפעיל. לכל שירות יש מפתח API והגדרות נפרדים.",12,muted,false);
      note.setPadding(0,4,0,12);box.addView(note);

      TextView gTitle=text("① Google Gemini",16,Color.rgb(66,133,244),true);gTitle.setPadding(0,10,0,4);box.addView(gTitle);
      TextView gDesc=text("מפתח API של Google AI Studio",12,muted,false);box.addView(gDesc);
      EditText gKey=new EditText(this);gKey.setSingleLine(true);gKey.setInputType(129);gKey.setHint("הדבק כאן מפתח Gemini");gKey.setText(prefs.getString("key_gemini",""));box.addView(gKey);
      EditText gModel=new EditText(this);gModel.setSingleLine(true);gModel.setHint("מודל Gemini");gModel.setText(prefs.getString("model_gemini","gemini-3.8-flash"));box.addView(gModel);
      EditText gUrl=new EditText(this);gUrl.setSingleLine(true);gUrl.setTextSize(12);gUrl.setHint("כתובת API של Gemini");gUrl.setText(prefs.getString("endpoint_gemini",geminiDefaultUrl));box.addView(gUrl);
      CheckBox proxy=new CheckBox(this);proxy.setText("להתחבר ל-Gemini דרך מחשב Windows");proxy.setTextSize(13);proxy.setChecked(prefs.getBoolean("gemini_proxy",false));box.addView(proxy);
      TextView proxyInfo=text("הפעלת השרת במחשב עוקפת את מגבלת תעודות האבטחה של הטלפון. הטלפון והמחשב צריכים להיות באותה רשת Wi-Fi.",11,muted,false);proxyInfo.setPadding(0,3,0,3);box.addView(proxyInfo);
      EditText proxyUrl=new EditText(this);proxyUrl.setSingleLine(true);proxyUrl.setTextSize(12);proxyUrl.setHint("כתובת שרת במחשב, למשל http://192.168.1.20:8765/gemini");proxyUrl.setText(prefs.getString("gemini_proxy_url",""));box.addView(proxyUrl);
      EditText proxyToken=new EditText(this);proxyToken.setSingleLine(true);proxyToken.setInputType(129);proxyToken.setHint("קוד גישה שמוצג בחלון השרת במחשב");proxyToken.setText(prefs.getString("gemini_proxy_token",""));box.addView(proxyToken);

      View separator=new View(this);separator.setBackgroundColor(Color.rgb(225,228,238));LinearLayout.LayoutParams sep=new LinearLayout.LayoutParams(-1,1);sep.topMargin=14;sep.bottomMargin=8;box.addView(separator,sep);
      TextView oTitle=text("② GPT – OpenAI",16,Color.rgb(16,163,127),true);oTitle.setPadding(0,6,0,4);box.addView(oTitle);
      TextView oDesc=text("מפתח API של OpenAI",12,muted,false);box.addView(oDesc);
      EditText oKey=new EditText(this);oKey.setSingleLine(true);oKey.setInputType(129);oKey.setHint("הדבק כאן מפתח GPT");oKey.setText(prefs.getString("key_openai",""));box.addView(oKey);
      EditText oModel=new EditText(this);oModel.setSingleLine(true);oModel.setHint("מודל GPT");oModel.setText(prefs.getString("model_openai","gpt-4o-mini"));box.addView(oModel);
      EditText oUrl=new EditText(this);oUrl.setSingleLine(true);oUrl.setTextSize(12);oUrl.setHint("כתובת API של OpenAI");oUrl.setText(prefs.getString("endpoint_openai",openaiDefaultUrl));box.addView(oUrl);
      TextView privacy=text("המפתחות נשמרים בנפרד במכשיר שלך ואינם נכתבים למאגר GitHub.",11,muted,false);privacy.setPadding(0,12,0,4);box.addView(privacy);

      new AlertDialog.Builder(this).setTitle("הגדרות שירותי AI").setView(scroller)
        .setNegativeButton("ביטול",null)
        .setPositiveButton("שמירת ההגדרות",(d,w)->{
          String active=provider.getSelectedItemPosition()==1?"gemini":"openai";
          prefs.edit()
            .putString("provider",active)
            .putString("key_gemini",gKey.getText().toString().trim())
            .putString("model_gemini",gModel.getText().toString().trim())
            .putString("endpoint_gemini",gUrl.getText().toString().trim())
            .putBoolean("gemini_proxy",proxy.isChecked())
            .putString("gemini_proxy_url",proxyUrl.getText().toString().trim())
            .putString("gemini_proxy_token",proxyToken.getText().toString().trim())
            .putString("key_openai",oKey.getText().toString().trim())
            .putString("model_openai",oModel.getText().toString().trim())
            .putString("endpoint_openai",oUrl.getText().toString().trim())
            .apply();
          Toast.makeText(this,"ההגדרות נשמרו",Toast.LENGTH_SHORT).show();
        }).show();
    }
}
