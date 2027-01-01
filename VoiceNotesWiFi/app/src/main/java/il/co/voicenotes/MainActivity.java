package il.co.voicenotes;

import android.app.*;
import android.os.*;
import android.media.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private File dir;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private boolean recording=false, night=false;
    private TextView status, recIndicator, timer;
    private Button recButton;
    private LinearLayout list;
    private ServerSocket server;
    private volatile boolean serving=true;
    private Handler handler=new Handler();
    private long recStart=0;
    private Runnable timerTask;
    private WaveView wave;
    private File playingFile;
    private File recordingTarget, recordingSegment;
    private boolean appendRecording=false, insertRecording=false;
    private long insertPositionMs=0;
    private File undoBackup=null;
    private SeekBar activeSeek;
    private Runnable seekTask;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        installCrashReporter();
        dir=new File(Environment.getExternalStorageDirectory(),"VoiceNotes");
        if(!dir.exists()) dir.mkdirs();
        night=getPreferences(0).getBoolean("night",false);
        if(Build.VERSION.SDK_INT>=21) getWindow().setStatusBarColor(0xff123b63);
        buildUi();
        // Use reflection for Android 6+ runtime permissions. Direct references to
        // Activity.checkSelfPermission/requestPermissions can break verification on Android 4.x.
        if(Build.VERSION.SDK_INT>=23) {
            try {
                java.lang.reflect.Method check=Activity.class.getMethod("checkSelfPermission",String.class);
                int granted=((Integer)check.invoke(this,android.Manifest.permission.RECORD_AUDIO)).intValue();
                if(granted!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    java.lang.reflect.Method request=Activity.class.getMethod("requestPermissions",String[].class,int.class);
                    request.invoke(this,new Object[]{new String[]{android.Manifest.permission.RECORD_AUDIO,android.Manifest.permission.WRITE_EXTERNAL_STORAGE},7});
                }
            } catch(Exception ignored) {}
        }
        startServer();
        refresh();
    }

    // Writes uncaught Java crashes to shared storage so the user can send the report
    // without USB debugging. Install this before initializing the UI or Wi-Fi server.
    private void installCrashReporter() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread thread, Throwable error) {
                writeCrashReport(thread, error);
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                }
            }
        });
    }

    private void writeCrashReport(Thread thread, Throwable error) {
        File reportDir = new File(Environment.getExternalStorageDirectory(), "VoiceNotes");
        File report = new File(reportDir, "crash-report.txt");
        try {
            if (!reportDir.exists()) reportDir.mkdirs();
            PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(report, false), "UTF-8"));
            out.println("VoiceNotes crash report");
            out.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date()));
            out.println("Android SDK: " + Build.VERSION.SDK_INT);
            out.println("Android release: " + Build.VERSION.RELEASE);
            out.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
            out.println("Thread: " + (thread == null ? "unknown" : thread.getName()));
            try {
                android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                out.println("App version: " + info.versionName + " (" + info.versionCode + ")");
            } catch (Exception ignored) {}
            out.println();
            out.println("FULL STACK TRACE:");
            if (error != null) error.printStackTrace(out);
            out.flush();
            try { out.close(); } catch (Exception ignored) {}
        } catch (Exception first) {
            // Fallback to the app's private files directory if shared storage is unavailable.
            try {
                File fallback = new File(getFilesDir(), "crash-report.txt");
                PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(fallback, false), "UTF-8"));
                out.println("VoiceNotes crash report (private fallback)");
                out.println("Android SDK: " + Build.VERSION.SDK_INT);
                out.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
                if (error != null) error.printStackTrace(out);
                out.flush();
                out.close();
            } catch (Exception ignored) {}
        }
    }

    private GradientDrawable shape(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    private int bg(){return night?0xff121a24:0xfff1f5f9;}
    private int card(){return night?0xff202b38:0xffffffff;}
    private int fg(){return night?0xffedf3f8:0xff18324b;}
    private TextView text(String s,int size) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(fg()); t.setPadding(8,7,8,7); return t;
    }
    private Button button(String label,int color) {
        Button b=new Button(this); b.setText(label); b.setTextColor(0xffffffff); b.setTextSize(10);
        b.setPadding(5,1,5,1); b.setMinHeight(34); b.setMinimumHeight(34); b.setBackgroundDrawable(shape(color,13)); return b;
    }
    private void buildUi() {
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(10,8,10,8); root.setBackgroundColor(bg());
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        recButton=button("●  הקלט",0xff16865b);
        top.addView(recButton,new LinearLayout.LayoutParams(0,42,1));
        TextView title=text("ההקלטות שלי",18); title.setGravity(Gravity.CENTER); title.setTypeface(null,1);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1.5f));
        Button theme=button(night?"☀ יום":"☾ לילה",0xff526a80);
        top.addView(theme,new LinearLayout.LayoutParams(0,42,1));
        theme.setOnClickListener(v->{night=!night;getPreferences(0).edit().putBoolean("night",night).commit();buildUi();refresh();});
        root.addView(top);
        status=text("מתחיל שרת Wi-Fi…",11); status.setGravity(Gravity.CENTER); root.addView(status);
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(1); panel.setGravity(Gravity.CENTER);
        panel.setPadding(8,5,8,5); panel.setBackgroundDrawable(shape(card(),16));
        recIndicator=text("🎙  מוכן להקלטה",13); recIndicator.setGravity(Gravity.CENTER); panel.addView(recIndicator);
        timer=text("00:00",23); timer.setGravity(Gravity.CENTER); timer.setTypeface(null,1); panel.addView(timer);
        wave=new WaveView(); panel.addView(wave,new LinearLayout.LayoutParams(-1,35));
        root.addView(panel);
        TextView section=text("ההקלטות השמורות",14); section.setTypeface(null,1); root.addView(section);
        ScrollView scroll=new ScrollView(this); list=new LinearLayout(this); list.setOrientation(1); scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        recButton.setOnClickListener(v->{if(recording)stopRecording();else startRecording((File)null);});
    }

    private void startRecording(File existing) {
        if(recording)return;
        try {
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            recordingTarget = existing==null ? new File(dir,"הקלטה_"+stamp+".aac") : existing;
            recordingSegment = new File(dir,".segment_"+stamp+".aac");
            appendRecording = existing!=null && !insertRecording;
            recorder=new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioChannels(1);
            recorder.setOutputFile(recordingSegment.getAbsolutePath());
            recorder.prepare(); recorder.start();
            recording=true; recStart=System.currentTimeMillis();
            recButton.setText("■  עצור הקלטה"); recButton.setBackgroundDrawable(shape(0xffc62828,14));
            recIndicator.setText(appendRecording?"●  ממשיך את ההקלטה הקיימת":"●  מקליט עכשיו"); recIndicator.setTextColor(0xffe34b55);
            timerTask=new Runnable(){public void run(){if(recording){long s=(System.currentTimeMillis()-recStart)/1000;timer.setText(String.format(Locale.US,"%02d:%02d",s/60,s%60));wave.invalidate();handler.postDelayed(this,500);}}};
            handler.post(timerTask); refresh();
        } catch(Exception e) { toast("לא ניתן להתחיל הקלטה"); }
    }

    private void stopRecording() {
        boolean valid=true;
        try { if(recorder!=null) recorder.stop(); } catch(Exception ignored) { valid=false; }
        try { if(recorder!=null) recorder.release(); } catch(Exception ignored) {}
        recorder=null; recording=false;
        if(valid && recordingSegment!=null && recordingSegment.isFile() && recordingSegment.length()>0) {
            try {
                if(insertRecording) {
                    insertAacAtPosition(recordingTarget,recordingSegment,insertPositionMs);
                    toast("הקטע הוכנס למיקום שבחרת");
                } else {
                    FileInputStream in=new FileInputStream(recordingSegment);
                    FileOutputStream out=new FileOutputStream(recordingTarget,appendRecording);
                    byte[] buffer=new byte[8192]; int count;
                    while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                    out.flush(); out.close(); in.close();
                }
            } catch(Exception e) { toast("לא ניתן לשלב את קטע ההקלטה: "+e.getMessage()); }
        } else if(!valid) { toast("הקטע קצר מדי או שההקלטה נכשלה"); }
        if(recordingSegment!=null) recordingSegment.delete();
        recordingSegment=null; recordingTarget=null; appendRecording=false; insertRecording=false;
        if(timerTask!=null)handler.removeCallbacks(timerTask);
        recButton.setText("●  הקלט"); recButton.setBackgroundDrawable(shape(0xff16865b,14));
        recIndicator.setText("✓  ההקלטה נשמרה"); recIndicator.setTextColor(0xff16865b);
        wave.invalidate(); refresh();
    }
    private void startInsertion(File f,long positionMs) {
        if(recording)return;
        if(!f.getName().toLowerCase(Locale.US).endsWith(".aac")) { toast("אפשר להוסיף באמצע קובצי AAC בלבד"); return; }
        insertRecording=true; insertPositionMs=Math.max(0,positionMs);
        startRecording(f);
    }

    // Splice complete AAC-ADTS frames. At 44.1 kHz each frame is about 23 ms.
    // The original is backed up first so the most recent insertion can be undone.
    private void insertAacAtPosition(File original,File segment,long positionMs)throws Exception {
        byte[] a=readAll(original), b=readAll(segment);
        int[] af=adtsFrames(a), bf=adtsFrames(b);
        if(af.length<2||bf.length<2) throw new IOException("AAC frame structure not recognized");
        int sampleRate=adtsSampleRate(a,af[0]);
        if(sampleRate<=0||sampleRate!=adtsSampleRate(b,bf[0])) throw new IOException("AAC format mismatch");
        int frameIndex=(int)Math.max(0,Math.min(af.length-1,(positionMs*sampleRate)/(1024L*1000L)));
        int cut=af[frameIndex];
        File backup=new File(dir,original.getName()+".undo");
        copyFile(original,backup); undoBackup=backup;
        File temp=new File(dir,original.getName()+".splice");
        FileOutputStream out=new FileOutputStream(temp);
        out.write(a,0,cut);
        out.write(b,0,b.length);
        out.write(a,cut,a.length-cut);
        out.flush();out.close();
        if(!original.delete()||!temp.renameTo(original)) {
            copyFile(backup,original);
            throw new IOException("could not replace recording");
        }
    }
    private byte[] readAll(File f)throws Exception {
        ByteArrayOutputStream o=new ByteArrayOutputStream();FileInputStream in=new FileInputStream(f);
        byte[] x=new byte[16384];int n;while((n=in.read(x))!=-1)o.write(x,0,n);in.close();return o.toByteArray();
    }
    private void copyFile(File from,File to)throws Exception {
        FileInputStream in=new FileInputStream(from);FileOutputStream out=new FileOutputStream(to);
        byte[] x=new byte[16384];int n;while((n=in.read(x))!=-1)out.write(x,0,n);out.flush();out.close();in.close();
    }
    private int[] adtsFrames(byte[] x)throws Exception {
        ArrayList<Integer> offsets=new ArrayList<Integer>();int p=0;
        while(p+7<=x.length) {
            if((x[p]&255)!=255||((x[p+1]&0xf6)!=0xf0)) throw new IOException("invalid ADTS frame at "+p);
            int len=((x[p+3]&3)<<11)|((x[p+4]&255)<<3)|((x[p+5]&0xe0)>>5);
            if(len<7||p+len>x.length) throw new IOException("incomplete ADTS frame");
            offsets.add(p);p+=len;
        }
        if(p!=x.length) throw new IOException("trailing AAC data");
        offsets.add(x.length);int[] out=new int[offsets.size()];for(int i=0;i<out.length;i++)out[i]=offsets.get(i);return out;
    }
    private int adtsSampleRate(byte[] x,int p) {
        int idx=(x[p+2]>>2)&15;int[] rates={96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350};
        return idx>=0&&idx<rates.length?rates[idx]:-1;
    }
    private void undoInsertion(File f) {
        if(undoBackup==null||!undoBackup.isFile()){toast("אין הוספה שאפשר לבטל");return;}
        try{copyFile(undoBackup,f);undoBackup.delete();undoBackup=null;refresh();toast("ההוספה האחרונה בוטלה");}
        catch(Exception e){toast("לא ניתן לבטל את ההוספה");}
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}

    private void refresh() {
        if(list==null)return;
        list.removeAllViews();
        File[] fs=dir.listFiles((d,n)->n.toLowerCase(Locale.US).endsWith(".aac")||n.toLowerCase(Locale.US).endsWith(".m4a"));
        if(fs==null)fs=new File[0];
        Arrays.sort(fs,(a,b)->{long x=b.lastModified(),y=a.lastModified();return x<y?-1:(x==y?0:1);});
        for(File f:fs) {
            LinearLayout row=new LinearLayout(this); row.setOrientation(1); row.setPadding(9,7,9,7); row.setBackgroundDrawable(shape(card(),14));
            TextView name=text(new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.getDefault()).format(new Date(f.lastModified()))+"  •  "+f.getName()+"  •  "+(f.length()/1024)+" KB",12);
            name.setTypeface(null,1); row.addView(name);
            File tx=transcriptFor(f);
            if(tx.isFile()) {
                TextView preview=text(readPreview(tx),12); preview.setMaxLines(3); preview.setEllipsize(TextUtils.TruncateAt.END);
                preview.setBackgroundDrawable(shape(night?0xff17212c:0xffedf4fa,10)); row.addView(preview);
                preview.setOnClickListener(v->showTranscript(tx));
                Button full=button("▤  פתח תמלול מלא",0xff2868a8); row.addView(full); full.setOnClickListener(v->showTranscript(tx));
            } else {
                TextView waiting=text("התמלול יופיע כאן לאחר הסנכרון עם המחשב",10); waiting.setTextColor(night?0xff9fb0c1:0xff647b90); row.addView(waiting);
            }
            SeekBar seek=new SeekBar(this); row.addView(seek,new LinearLayout.LayoutParams(-1,30));
            LinearLayout actions=new LinearLayout(this); actions.setGravity(Gravity.CENTER); actions.setOrientation(LinearLayout.HORIZONTAL);
            Button play=button("▶ השמע",0xff2868a8); actions.addView(play,new LinearLayout.LayoutParams(0,38,1)); play.setOnClickListener(v->playAudio(f,seek));
            Button pause=button("Ⅱ השהה",0xff526a80); actions.addView(pause,new LinearLayout.LayoutParams(0,38,1)); pause.setOnClickListener(v->{if(player!=null&&f.equals(playingFile)){if(player.isPlaying()){player.pause();pause.setText("▶ המשך");}else{player.start();pause.setText("Ⅱ השהה");}}});
            Button stop=button("■ עצור",0xff526a80); actions.addView(stop,new LinearLayout.LayoutParams(0,38,1)); stop.setOnClickListener(v->stopPlayback());
            Button cont=button("＋ המשך",0xff16865b); actions.addView(cont,new LinearLayout.LayoutParams(0,38,1));
            cont.setOnClickListener(v->{
                if(f.getName().toLowerCase(Locale.US).endsWith(".aac")) {
                    long pos=0; if(player!=null&&f.equals(playingFile))pos=player.getCurrentPosition(); else toast("בחר נקודה בפס ההתקדמות על ידי הפעלת ההקלטה וגרירת הפס");
                    final long at=pos;
                    new AlertDialog.Builder(this).setMessage("להקליט קטע ולהכניס אותו בנקודה שנבחרה?").setPositiveButton("הוסף כאן",(d,w)->{stopPlayback();startInsertion(f,at);}).setNegativeButton("ביטול",null).show();
                } else toast("אפשר להוסיף באמצע קובצי AAC בלבד.");
            });
            Button undo=button("↶ בטל",0xff8b5c36); actions.addView(undo,new LinearLayout.LayoutParams(0,38,0.8f)); undo.setOnClickListener(v->undoInsertion(f));
            Button rename=button("שם",0xff526a80); actions.addView(rename,new LinearLayout.LayoutParams(0,38,0.8f)); rename.setOnClickListener(v->renameFile(f));
            Button del=button("מחק",0xffb53a43); actions.addView(del,new LinearLayout.LayoutParams(0,38,0.8f)); del.setOnClickListener(v->confirmDelete(f));
            row.addView(actions);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=8;list.addView(row,rp);
        }
        if(fs.length==0)list.addView(text("עדיין אין הקלטות. לחץ על הקלט כדי להתחיל.",14));
    }
    private File transcriptFor(File f){return new File(dir,f.getName().replaceAll("(?i)\\.(aac|m4a)$",".txt"));}
    private String readPreview(File f) {
        try {BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),"UTF-8"));StringBuilder b=new StringBuilder();String s;while((s=r.readLine())!=null){if(b.length()>0)b.append("\\n");b.append(s);if(b.length()>500)break;}r.close();return b.length()==0?"התמלול ריק":b.toString();}
        catch(Exception e){return "לא ניתן לטעון תצוגה מקדימה";}
    }
    private void showTranscript(File f) {
        try {BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),"UTF-8"));StringBuilder b=new StringBuilder();String s;while((s=r.readLine())!=null)b.append(s).append("\\n");r.close();
            TextView t=text(b.toString(),16);t.setTextIsSelectable(true);ScrollView sc=new ScrollView(this);sc.addView(t);
            new AlertDialog.Builder(this).setTitle("תמלול ההקלטה").setView(sc).setPositiveButton("סגור",null).show();
        } catch(Exception e){toast("לא ניתן לפתוח את התמלול");}
    }
    private void playAudio(File f,SeekBar seek) {
        try {
            stopPlayback(); player=new MediaPlayer();playingFile=f;activeSeek=seek;
            player.setDataSource(f.getAbsolutePath());player.prepare();seek.setMax(1000);seek.setProgress(0);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&player!=null&&f.equals(playingFile))player.seekTo((int)((long)player.getDuration()*p/1000));}
                public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
            });
            player.setOnCompletionListener(mp->{stopPlayback();seek.setProgress(0);});
            player.start();
            seekTask=new Runnable(){public void run(){if(player!=null&&f.equals(playingFile)){seek.setProgress((int)((long)player.getCurrentPosition()*1000/Math.max(1,player.getDuration())));handler.postDelayed(this,300);}}};handler.post(seekTask);
        }catch(Exception e){toast("לא ניתן להשמיע את ההקלטה");}
    }
    private void stopPlayback() {
        try{if(player!=null){player.stop();player.release();}}catch(Exception ignored){}
        player=null;playingFile=null;if(seekTask!=null)handler.removeCallbacks(seekTask);
    }
    private void renameFile(File f) {
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(f.getName().replaceAll("(?i)\\.aac$",""));
        new AlertDialog.Builder(this).setTitle("שם חדש להקלטה").setView(input).setPositiveButton("שמור",(d,w)->{
            String n=input.getText().toString().trim().replaceAll("[\\\\/:*?\\\"<>|]","_");if(n.length()==0)return;
            String ext=f.getName().toLowerCase(Locale.US).endsWith(".m4a")?".m4a":".aac"; File dest=new File(dir,n.toLowerCase(Locale.US).endsWith(".aac")||n.toLowerCase(Locale.US).endsWith(".m4a")?n:n+ext);
            if(dest.exists()){toast("כבר קיימת הקלטה בשם הזה");return;}
            if(f.renameTo(dest)){File old=transcriptFor(f);if(old.exists())old.renameTo(transcriptFor(dest));refresh();}else toast("לא ניתן לשנות שם");
        }).setNegativeButton("ביטול",null).show();
    }
    private void confirmDelete(File f) {
        new AlertDialog.Builder(this).setMessage("למחוק את ההקלטה ואת התמלול שלה?").setPositiveButton("מחק",(d,w)->{
            File tx=transcriptFor(f);boolean ok=!f.exists()||f.delete();if(tx.exists())tx.delete();if(ok)refresh();else toast("לא ניתן למחוק את ההקלטה");
        }).setNegativeButton("ביטול",null).show();
    }

    private void startServer() {
        Thread t=new Thread(()->{try{server=new ServerSocket(8765);while(serving){Socket s=server.accept();Thread h=new Thread(()->handle(s));h.setDaemon(true);h.start();}}
            catch(Exception e){if(serving)runOnUiThread(()->status.setText("שרת Wi-Fi לא זמין"));}});t.setDaemon(true);t.start();
        handler.postDelayed(()->{try{Enumeration<NetworkInterface> en=NetworkInterface.getNetworkInterfaces();String ip="?";
            while(en.hasMoreElements()){NetworkInterface ni=en.nextElement();Enumeration<InetAddress> as=ni.getInetAddresses();while(as.hasMoreElements()){InetAddress a=as.nextElement();if(!a.isLoopbackAddress()&&a instanceof Inet4Address)ip=a.getHostAddress();}}
            status.setText("Wi-Fi פעיל  •  "+ip+"  •  יציאה 8765");
        }catch(Exception e){status.setText("שרת Wi-Fi פעיל ביציאה 8765");}},1200);
    }
    private void handle(Socket s) {
        try {
            s.setSoTimeout(30000);InputStream in=s.getInputStream();String req=readLine(in);if(req==null){s.close();return;}
            String[] p=req.split(" ");String method=p[0],path=p.length>1?p[1]:"/";int len=0;String line;
            while((line=readLine(in))!=null&&line.length()>0){int c=line.indexOf(':');if(c>0&&line.substring(0,c).trim().equalsIgnoreCase("Content-Length"))try{len=Integer.parseInt(line.substring(c+1).trim());}catch(Exception ignored){}}
            OutputStream out=s.getOutputStream();
            if(method.equalsIgnoreCase("POST")&&path.startsWith("/transcript?name=")){
                String n=URLDecoder.decode(path.substring(17),"UTF-8").replace("/","_").replace("\\\\","_");
                File audio=new File(dir,n);
                if(len<0||len>10*1024*1024||!audio.isFile()||!audio.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile())){header(out,400,"text/plain",0);}
                else{FileOutputStream fo=new FileOutputStream(transcriptFor(audio));byte[] buf=new byte[8192];int left=len;while(left>0){int z=in.read(buf,0,Math.min(left,buf.length));if(z<0)throw new EOFException();fo.write(buf,0,z);left-=z;}fo.close();byte[] ok="OK".getBytes("UTF-8");header(out,200,"text/plain; charset=utf-8",ok.length);out.write(ok);runOnUiThread(()->refresh());}
            } else if(path.equals("/list")){
                File[] fs=dir.listFiles((d,n)->n.toLowerCase(Locale.US).endsWith(".aac")||n.toLowerCase(Locale.US).endsWith(".m4a"));StringBuilder j=new StringBuilder("[");
                if(fs!=null)for(int i=0;i<fs.length;i++){if(i>0)j.append(",");j.append("{\\\"name\\\":\\\"").append(json(fs[i].getName())).append("\\\",\\\"size\\\":").append(fs[i].length()).append("}");}
                j.append("]");byte[] data=j.toString().getBytes("UTF-8");header(out,200,"application/json; charset=utf-8",data.length);out.write(data);
            } else if(path.startsWith("/file?name=")){
                String n=URLDecoder.decode(path.substring(11),"UTF-8");File f=new File(dir,n);
                if(!f.isFile()||!f.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))header(out,404,"text/plain",0);
                else{header(out,200,f.getName().toLowerCase(Locale.US).endsWith(".aac")?"audio/aac":"audio/mp4",f.length());FileInputStream fi=new FileInputStream(f);byte[] buf=new byte[8192];int z;while((z=fi.read(buf))>0)out.write(buf,0,z);fi.close();}
            } else {byte[] msg="VoiceNotes WiFi server".getBytes("UTF-8");header(out,200,"text/plain",msg.length);out.write(msg);}
            out.flush();s.close();
        }catch(Exception e){try{s.close();}catch(Exception ignored){}}
    }
    private String readLine(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();int c;while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r')b.write(c);if(b.size()>8192)throw new IOException("line too long");}if(c==-1&&b.size()==0)return null;return b.toString("UTF-8");}
    private String json(String s){return s.replace("\\\\","\\\\\\\\").replace("\\\"","\\\\\\\"");}
    private void header(OutputStream o,int code,String type,long len)throws Exception{o.write(("HTTP/1.1 "+code+" OK\r\nContent-Type: "+type+"\r\nContent-Length: "+len+"\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n").getBytes("UTF-8"));}
    class WaveView extends View {
        Paint p=new Paint(3);WaveView(){super(MainActivity.this);}
        protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),mid=h/2;int bars=48;for(int i=0;i<bars;i++){float phase=(float)(Math.sin(i*.72+System.currentTimeMillis()/180.0)*.35+.65);float bh=(recording?12:4)*phase;p.setColor(recording?0xffe04e59:0xff8aa5bd);c.drawRoundRect(new android.graphics.RectF(i*(w/bars)+2,mid-bh,i*(w/bars)+w/bars-2,mid+bh),3,3,p);}}
    }
    protected void onDestroy(){serving=false;try{if(server!=null)server.close();}catch(Exception ignored){}if(recording)stopRecording();stopPlayback();super.onDestroy();}
}