package il.co.voicenotes;

import android.app.*;
import android.os.*;
import android.media.MediaRecorder;
import android.media.MediaPlayer;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private File dir;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private boolean recording=false;
    private TextView status;
    private Button recButton;
    private LinearLayout list;
    private ServerSocket server;
    private volatile boolean serving=true;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 21) getWindow().setStatusBarColor(0xff123b63);
        dir=new File(Environment.getExternalStorageDirectory(),"VoiceNotes");
        if(!dir.exists()) dir.mkdirs();
        buildUi();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        }
        startServer();
        refresh();
    }

    private TextView text(String s,int size) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(0xff172b3a);
        t.setPadding(8,8,8,8);
        return t;
    }

    private void buildUi() {
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(1); root.setPadding(16,14,16,10);
        root.setBackgroundColor(0xfff3f6fa);
        TextView head=text("ההקלטות שלי",26);
        head.setTextColor(0xff123b63); root.addView(head);
        status=text("מתחבר…",13); root.addView(status);
        recButton=new Button(this);
        recButton.setText("●  התחל הקלטה"); recButton.setTextSize(19);
        root.addView(recButton);
        recButton.setOnClickListener(v->{ if(!recording) startRecording(); else stopRecording(); });
        ScrollView scroll=new ScrollView(this);
        list=new LinearLayout(this); list.setOrientation(1);
        scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }

    private void startRecording() {
        try {
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            File f=new File(dir,"הקלטה_"+stamp+".m4a");
            recorder=new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setAudioSamplingRate(44100);
            recorder.setOutputFile(f.getAbsolutePath());
            recorder.prepare(); recorder.start();
            recording=true; recButton.setText("■  עצור הקלטה");
            status.setText("מקליט…"); refresh();
        } catch(Exception e) { toast("לא ניתן להתחיל הקלטה"); }
    }

    private void stopRecording() {
        try { if(recorder!=null) recorder.stop(); } catch(Exception ignored) {}
        try { if(recorder!=null) recorder.release(); } catch(Exception ignored) {}
        recorder=null; recording=false;
        recButton.setText("●  התחל הקלטה");
        refresh();
    }

    private void toast(String s) {
        Toast.makeText(this,s,Toast.LENGTH_SHORT).show();
    }

    private void refresh() {
        if(list==null) return;
        list.removeAllViews();
        File[] fs=dir.listFiles((d,n)->n.toLowerCase(Locale.US).endsWith(".m4a"));
        if(fs==null) return;
        Arrays.sort(fs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        for(File f:fs) {
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(1); row.setPadding(7,6,7,6);
            row.setBackgroundColor(0xffffffff);
            TextView name=text(f.getName()+"  |  "+(f.length()/1024)+" KB",14);
            row.addView(name);
            File transcript=new File(dir,f.getName().replaceAll("(?i)\\.m4a$",".txt"));
            if(transcript.isFile()) {
                String preview="";
                try { BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(transcript),"UTF-8")); String ln; while((ln=br.readLine())!=null && preview.length()<420) preview+=ln+"\\n"; br.close(); } catch(Exception ignored) {}
                TextView pv=text(preview.trim(),13); pv.setMaxLines(4); pv.setEllipsize(android.text.TextUtils.TruncateAt.END); pv.setBackgroundColor(0xffedf4fa); row.addView(pv);
                pv.setOnClickListener(v->showText(transcript));
                Button full=new Button(this); full.setText("▤ פתח תמלול מלא"); full.setOnClickListener(v->showText(transcript)); row.addView(full);
            } else row.addView(text("ממתין לתמלול מהמחשב",11));
            LinearLayout actions=new LinearLayout(this);
            Button play=new Button(this); play.setText("▶ השמע"); play.setOnClickListener(v->playAudio(f));
            Button rename=new Button(this); rename.setText("שינוי שם"); rename.setOnClickListener(v->renameFile(f));
            Button delete=new Button(this); delete.setText("מחיקה"); delete.setOnClickListener(v->confirmDelete(f));
            actions.addView(play); actions.addView(rename); actions.addView(delete); row.addView(actions);
            list.addView(row);
            View gap=new View(this); gap.setLayoutParams(new LinearLayout.LayoutParams(1,7)); list.addView(gap);
        }
        if(fs.length==0) list.addView(text("אין הקלטות",15));
    }
    private void playAudio(File f) {
        try { if(player!=null){player.release();player=null;} player=new MediaPlayer(); player.setDataSource(f.getAbsolutePath()); player.setOnCompletionListener(mp->{mp.release();player=null;}); player.prepare(); player.start(); }
        catch(Exception e){toast("לא ניתן להשמיע את ההקלטה");}
    }
    private void showText(File f) {
        try { BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(f),"UTF-8")); StringBuilder b=new StringBuilder(); String s; while((s=br.readLine())!=null)b.append(s).append("\\n"); br.close(); TextView t=text(b.toString(),16); ScrollView sc=new ScrollView(this); sc.addView(t); new AlertDialog.Builder(this).setTitle("תמלול ההקלטה").setView(sc).setPositiveButton("סגור",null).show(); }
        catch(Exception e){toast("לא ניתן לפתוח את התמלול");}
    }

    private void confirmDelete(File f) {
        new AlertDialog.Builder(this)
            .setMessage("למחוק את ההקלטה?")
            .setPositiveButton("מחק",(d,w)->{
                if(f.exists() && f.delete()) { File tx=new File(dir,f.getName().replaceAll("(?i)\\.m4a$",".txt")); if(tx.exists())tx.delete(); refresh(); }
                else toast("לא ניתן למחוק את ההקלטה");
            })
            .setNegativeButton("ביטול",null)
            .show();
    }

    private void renameFile(File f) {
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setText(f.getName().replace(".m4a",""));
        new AlertDialog.Builder(this).setTitle("שם חדש להקלטה").setView(input)
          .setPositiveButton("שמור",(d,w)->{
            String n=input.getText().toString().trim();
            n=n.replace("/", "_").replace("\\", "_").replace(":", "_").replace("*", "_").replace("?", "_").replace("\"", "_").replace("<", "_").replace(">", "_").replace("|", "_");
            if(n.length()==0) return;
            File dest=new File(dir,n.endsWith(".m4a")?n:n+".m4a");
            if(dest.exists()) toast("כבר קיימת הקלטה בשם הזה");
            else if(f.renameTo(dest)) { File tx=new File(dir,f.getName().replaceAll("(?i)\\.m4a$",".txt")); if(tx.exists())tx.renameTo(new File(dir,dest.getName().replaceAll("(?i)\\.m4a$",".txt"))); refresh(); }
            else toast("לא הצלחתי לשנות את השם");
          }).setNegativeButton("ביטול",null).show();
    }

    private void startServer() {
        Thread t=new Thread(()->{
            try {
                server=new ServerSocket(8765);
                while(serving) {
                    Socket s=server.accept();
                    new Thread(()->handle(s)).start();
                }
            } catch(Exception e) {
                runOnUiThread(()->status.setText("שרת Wi-Fi לא זמין"));
            }
        });
        t.setDaemon(true); t.start();
        new Handler().postDelayed(()->{
            try {
                Enumeration<NetworkInterface> en=NetworkInterface.getNetworkInterfaces();
                String ip="?";
                while(en.hasMoreElements()) {
                    NetworkInterface ni=en.nextElement();
                    Enumeration<InetAddress> as=ni.getInetAddresses();
                    while(as.hasMoreElements()) {
                        InetAddress a=as.nextElement();
                        if(!a.isLoopbackAddress() && a instanceof Inet4Address) ip=a.getHostAddress();
                    }
                }
                status.setText("כתובת: "+ip+"   יציאה: 8765");
            } catch(Exception e) {
                status.setText("Wi-Fi: 8765");
            }
        },1200);
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in=s.getInputStream();
            String request=readHttpLine(in);
            if(request==null){s.close();return;}
            String[] parts=request.split(" ");
            String method=parts.length>0?parts[0]:"GET";
            String path=parts.length>1?parts[1]:"/";
            int contentLength=0;
            String line;
            while((line=readHttpLine(in))!=null && line.length()>0) {
                int colon=line.indexOf(':');
                if(colon>0 && line.substring(0,colon).trim().equalsIgnoreCase("Content-Length")) {
                    try { contentLength=Integer.parseInt(line.substring(colon+1).trim()); } catch(Exception ignored) {}
                }
            }
            OutputStream out=s.getOutputStream();
            if(method.equalsIgnoreCase("POST") && path.startsWith("/transcript?name=")) {
                String n=URLDecoder.decode(path.substring(17),"UTF-8");
                n=n.replace("/", "_").replace("\\", "_");
                if(n.length()==0 || n.equals(".") || n.equals("..") || contentLength<0 || contentLength>10*1024*1024) {
                    header(out,400,"text/plain",0);
                } else {
                    File audio=new File(dir,n);
                    if(!audio.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()) || !audio.isFile()) {
                        header(out,404,"text/plain",0);
                    } else {
                        File target=new File(dir,n.replaceAll("(?i)\\.m4a$", "")+".txt");
                        FileOutputStream fout=new FileOutputStream(target);
                        byte[] buf=new byte[8192]; int remaining=contentLength;
                        while(remaining>0) {
                            int z=in.read(buf,0,Math.min(buf.length,remaining));
                            if(z<0) throw new EOFException("Incomplete transcript");
                            fout.write(buf,0,z); remaining-=z;
                        }
                        fout.close();
                        byte[] ok="OK".getBytes("UTF-8");
                        header(out,200,"text/plain; charset=utf-8",ok.length); out.write(ok);
                    }
                }
            } else if(path.equals("/list")) {
                File[] fs=dir.listFiles((d,n)->n.toLowerCase(Locale.US).endsWith(".m4a"));
                StringBuilder j=new StringBuilder("[");
                if(fs!=null) for(int i=0;i<fs.length;i++) {
                    if(i>0) j.append(",");
                    j.append("{\"name\":\"").append(json(fs[i].getName())).append("\",\"size\":").append(fs[i].length()).append("}");
                }
                j.append("]");
                byte[] data=j.toString().getBytes("UTF-8");
                header(out,200,"application/json; charset=utf-8",data.length); out.write(data);
            } else if(path.startsWith("/file?name=")) {
                String n=URLDecoder.decode(path.substring(11),"UTF-8");
                File f=new File(dir,n);
                if(!f.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()) || !f.isFile()) {
                    header(out,404,"text/plain",0);
                } else {
                    header(out,200,"audio/mp4",f.length());
                    FileInputStream fin=new FileInputStream(f);
                    byte[] buf=new byte[8192]; int z;
                    while((z=fin.read(buf))>0) out.write(buf,0,z);
                    fin.close();
                }
            } else {
                byte[] msg="VoiceNotes WiFi server".getBytes("UTF-8");
                header(out,200,"text/plain",msg.length); out.write(msg);
            }
            out.flush(); s.close();
        } catch(Exception ignored) {
            try{s.close();}catch(Exception e){}
        }
    }

    private String readHttpLine(InputStream in) throws IOException {
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        int c;
        while((c=in.read())!=-1) {
            if(c=='\n') break;
            if(c!='\r') line.write(c);
            if(line.size()>8192) throw new IOException("HTTP line too long");
        }
        if(c==-1 && line.size()==0) return null;
        return line.toString("UTF-8");
    }

    private String json(String s) {
        return s.replace("\\","\\\\").replace("\"","\\\"");
    }

    private void header(OutputStream o,int code,String type,long len)throws Exception {
        String h="HTTP/1.1 "+code+" OK\r\nContent-Type: "+type+"\r\nContent-Length: "+len+"\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n";
        o.write(h.getBytes("UTF-8"));
    }

    protected void onDestroy() {
        serving=false;
        try{if(server!=null)server.close();}catch(Exception e){}
        if(recording) stopRecording();
        super.onDestroy();
    }
}