package il.co.aichat.android4;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.AsyncTask;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.*;
import java.io.*;
import java.util.*;
import java.util.UUID;
import android.util.Base64;

public class MainActivity extends Activity {
    private static final UUID SERVICE_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private BluetoothAdapter adapter;
    private BluetoothSocket socket;
    private LinearLayout messages;
    private ScrollView scroll;
    private EditText input;
    private TextView status;
    private final int ink=Color.rgb(30,41,59), accent=Color.rgb(37,99,235), muted=Color.rgb(100,116,139);

    public void onCreate(Bundle b) {
        super.onCreate(b);
        adapter=BluetoothAdapter.getDefaultAdapter();
        buildUi();
        if(adapter==null) status.setText("המכשיר אינו תומך ב-Bluetooth");
        else if(!adapter.isEnabled()) status.setText("הפעל Bluetooth וחבר את הטלפון למחשב");
    }
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(r);return d;}
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(14,12,14,10);root.setBackgroundColor(Color.rgb(245,248,253));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(15,14,15,14);head.setBackground(bg(Color.WHITE,20));
        LinearLayout titles=new LinearLayout(this);titles.setOrientation(1);titles.addView(label("העוזר האישי",22,ink,true));titles.addView(label("Gemini דרך המחשב • Bluetooth",12,muted,false));
        head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        Button pair=new Button(this);pair.setText("חיבור למחשב");pair.setTextSize(12);pair.setOnClickListener(v->chooseComputer());head.addView(pair);
        root.addView(head,new LinearLayout.LayoutParams(-1,-2));
        status=label("לא מחובר למחשב",13,muted,false);status.setPadding(8,12,8,8);root.addView(status);
        scroll=new ScrollView(this);messages=new LinearLayout(this);messages.setOrientation(1);messages.setPadding(2,8,2,12);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(8,6,8,6);bar.setBackground(bg(Color.WHITE,20));
        input=new EditText(this);input.setHint("כתוב שאלה...");input.setTextSize(15);input.setMinLines(1);input.setMaxLines(4);input.setBackgroundColor(Color.TRANSPARENT);bar.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        Button send=new Button(this);send.setText("שלח");send.setTextColor(Color.WHITE);send.setBackground(bg(accent,16));send.setOnClickListener(v->sendQuestion());bar.addView(send,new LinearLayout.LayoutParams(76,48));
        root.addView(bar,new LinearLayout.LayoutParams(-1,-2));setContentView(root);
        add("שלום! חבר את הטלפון למחשב באמצעות Bluetooth, ואז לחץ על „חיבור למחשב”.",false);
    }
    private void chooseComputer(){
        if(adapter==null){say("אין תמיכה ב-Bluetooth במכשיר.");return;}
        if(!adapter.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),1);return;}
        final ArrayList<BluetoothDevice> devices=new ArrayList<BluetoothDevice>(adapter.getBondedDevices());
        if(devices.size()==0){say("לא נמצאו מכשירים מצומדים. בצע צימוד Bluetooth בהגדרות הטלפון והמחשב.");return;}
        String[] names=new String[devices.size()];
        for(int i=0;i<devices.size();i++) names[i]=devices.get(i).getName()+"\n"+devices.get(i).getAddress();
        new AlertDialog.Builder(this).setTitle("בחר את המחשב").setItems(names,(d,w)->connect(devices.get(w))).setNegativeButton("ביטול",null).show();
    }
    private void connect(BluetoothDevice device){
        status.setText("מתחבר אל "+device.getName()+"...");
        new AsyncTask<BluetoothDevice,Void,String>(){
            protected String doInBackground(BluetoothDevice... ds){
                try{if(socket!=null)try{socket.close();}catch(Exception e){} socket=ds[0].createRfcommSocketToServiceRecord(SERVICE_UUID);socket.connect();return "OK";}
                catch(Exception e){return "שגיאת חיבור: "+e.getMessage();}
            }
            protected void onPostExecute(String r){status.setText(r.equals("OK")?"מחובר למחשב: "+device.getName():r);if(r.equals("OK"))add("התחברת למחשב. אפשר לשלוח שאלות ל-Gemini.",false);else say(r+"\nודא שתוכנת הגישור פועלת במחשב וששני המכשירים מצומדים.");}
        }.execute(device);
    }
    private void sendQuestion(){
        final String q=input.getText().toString().trim();if(q.length()==0)return;
        if(socket==null||!socket.isConnected()){say("תחילה התחבר למחשב באמצעות Bluetooth.");return;}
        input.setText("");add(q,true);status.setText("המחשב שולח את השאלה ל-Gemini...");
        new AsyncTask<Void,Void,String>(){
            protected String doInBackground(Void... v){
                try{
                    String encoded=Base64.encodeToString(q.getBytes("UTF-8"),Base64.NO_WRAP);
                    BufferedWriter out=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),"UTF-8"));
                    BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));
                    out.write(encoded);out.write("\n");out.flush();
                    String line=in.readLine();if(line==null)return "המחשב ניתק את החיבור.";
                    return new String(Base64.decode(line,Base64.DEFAULT),"UTF-8");
                }catch(Exception e){return "שגיאת תקשורת Bluetooth: "+e.getMessage();}
            }
            protected void onPostExecute(String answer){add(answer,false);status.setText("מוכן • Bluetooth מחובר");}
        }.execute();
    }
    private void add(String s,boolean user){
        TextView b=label(s,15,user?Color.WHITE:ink,false);b.setPadding(14,11,14,11);b.setBackground(bg(user?accent:Color.WHITE,18));
        LinearLayout line=new LinearLayout(this);line.setGravity(user?Gravity.RIGHT:Gravity.LEFT);line.setPadding(4,5,4,5);line.addView(b);messages.addView(line,new LinearLayout.LayoutParams(-1,-2));scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void say(String s){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("הבנתי",null).show();}
    protected void onDestroy(){super.onDestroy();if(socket!=null)try{socket.close();}catch(Exception e){}}
}
