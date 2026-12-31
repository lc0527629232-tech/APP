import base64,json,os,threading,time,urllib.request,tkinter as tk,ssl
from tkinter import ttk,messagebox
try: import serial
except ImportError: serial=None
try:
 import truststore
 truststore.inject_into_ssl()
except Exception:
 pass
ROOT=os.path.dirname(os.path.abspath(__file__)); CFG=os.path.join(ROOT,"settings.json")
def readcfg():
 try:return json.load(open(CFG,encoding="utf-8"))
 except:return {"port":"COM5","key":""}
def line(s):
 b=bytearray()
 while True:
  c=s.read(1)
  if not c:raise TimeoutError("Bluetooth timeout")
  if c==b"\n":return b.decode("utf-8").rstrip("\r")
  b+=c
def put(s,x):s.write((x+"\n").encode());s.flush()
def exact(s,n):
 b=bytearray()
 while len(b)<n:
  x=s.read(min(8192,n-len(b)))
  if not x:raise TimeoutError("העברת קובץ נקטעה")
  b+=x
 return bytes(b)
def transcribe(key,audio,filename):
 mime="audio/wav" if filename.lower().endswith(".wav") else "audio/mp4"
 # Send audio inline in a single generateContent request. This avoids the
 # separate /upload endpoint, which some filtered networks block.
 data={"contents":[{"parts":[
  {"inline_data":{"mime_type":mime,"data":base64.b64encode(audio).decode("ascii")}},
  {"text":"בצע תמלול מקצועי, מלא ונאמן למקור של הדיבור בקובץ האודיו המצורף, בעברית ובסדר שבו הדברים נאמרו.\n\nהנחיות לזיהוי הדיבור וניקוי רעשי רקע: התמקד בקול האנושי ובמילים שנאמרות. התעלם ככל האפשר מרעשי רקע שאינם דיבור, כגון זמזום, רוח, רעשי חדר, תנועת מכשיר, נקישות, לחיצות, הדהוד ורעשי מיקרופון. אל תתמלל רעשים כאילו היו מילים. אם יש כמה קולות, תמלל כל דובר לפי הסדר; אל תייחס מילים לדובר אם אין ודאות.\n\nדיוק: תמלל את כל המשפטים, בלי לסכם, בלי לקצר, בלי לתרגם, בלי לשכתב ובלי להשמיט חזרות, גמגומים או תיקונים עצמיים שיש להם משמעות. שמור על הניסוח המקורי ככל האפשר. תקן רק שגיאות זיהוי ברורות כאשר ההקשר והצליל תומכים בתיקון. אל תשלים מילים על סמך ניחוש.\n\nעריכה: הוסף פיסוק עברי תקין, סימני שאלה וקריאה לפי הצורך, וחלק לפסקאות במעברים טבעיים בין נושאים או משפטים. אל תוסיף כותרת, הקדמה, סיכום, הערות או תיאור של רעשי רקע.\n\nכאשר מילה או קטע אינם מובנים גם לאחר ניסיון להבחין בדיבור, כתוב [לא ברור] במקום המתאים. החזר את התמלול בלבד."}
 ]}],"generationConfig":{"temperature":0.1,"candidateCount":1,"maxOutputTokens":8192}}
 req=urllib.request.Request(
  "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent",
  data=json.dumps(data).encode("utf-8"),
  headers={"Content-Type":"application/json","x-goog-api-key":key},
  method="POST")
 try:
  with urllib.request.urlopen(req,timeout=300) as r:j=json.loads(r.read())
 except urllib.error.HTTPError as e:
  detail=e.read().decode("utf-8","replace")[:1200]
  raise RuntimeError("Gemini החזיר שגיאת HTTP "+str(e.code)+". "+("תשובת השרת: "+detail if detail else "בדוק הרשאת גישה ל-Gemini API ב-NetFree."))
 return "".join(p.get("text","") for c in j.get("candidates",[]) for p in c.get("content",{}).get("parts",[])).strip()

class App:
 def __init__(self,root):
  self.root=root;self.cfg=readcfg();self.running=False;root.title("VoiceNotes Bluetooth + Gemini");root.geometry("700x560");root.minsize(640,500)
  f=ttk.Frame(root,padding=14);f.pack(fill="both",expand=True)
  ttk.Label(f,text="הקלטות Bluetooth – תמלול Gemini",font=("Arial",15,"bold")).pack(anchor="w")
  r=ttk.Frame(f);r.pack(fill="x",pady=8);ttk.Label(r,text="COM נכנס:").pack(side="left")
  self.port=tk.StringVar(value=self.cfg.get("port","COM5"));ttk.Entry(r,textvariable=self.port,width=12).pack(side="left",padx=6)
  ttk.Label(f,text="מפתח Gemini:").pack(anchor="w")
  self.key=tk.StringVar(value=self.cfg.get("key",""))
  keyrow=ttk.Frame(f);keyrow.pack(fill="x")
  self.key_entry=ttk.Entry(keyrow,textvariable=self.key,show="*",width=65)
  self.key_entry.pack(side="left",fill="x",expand=True)
  ttk.Button(keyrow,text="הדבק",command=self.paste_key).pack(side="left",padx=(6,0))
  self.key_menu=tk.Menu(root,tearoff=0)
  self.key_menu.add_command(label="הדבק",command=self.paste_key)
  self.key_menu.add_command(label="העתק",command=lambda:self.key_entry.event_generate("<<Copy>>"))
  self.key_menu.add_command(label="גזור",command=lambda:self.key_entry.event_generate("<<Cut>>"))
  self.key_entry.bind("<Control-v>",self.paste_key)
  self.key_entry.bind("<Control-V>",self.paste_key)
  self.key_entry.bind("<Shift-Insert>",self.paste_key)
  self.key_entry.bind("<Button-3>",self.show_key_menu)

  ttk.Button(f,text="שמור הגדרות",command=self.save).pack(anchor="e",pady=6)
  self.status=tk.StringVar(value="הזן מפתח Gemini והפעל קבלה. לאחר מכן התחבר מהטלפון.")
  ttk.Button(f,text="⬇  התחל לקבל הקלטות ולתמלל",command=self.start).pack(fill="x",pady=(8,10),ipady=8)
  ttk.Label(f,textvariable=self.status,wraplength=640).pack(anchor="w",pady=6)
  self.log=tk.Text(f,height=12);self.log.pack(fill="both",expand=True)
  if serial is None:self.status_set("התקן pyserial בעזרת install.bat")
 def paste_key(self,event=None):
  try:
   value=self.root.clipboard_get()
   try:
    self.key_entry.delete("sel.first","sel.last")
   except tk.TclError:
    pass
   self.key_entry.insert("insert",value.strip())
   self.key_entry.focus_set()
  except tk.TclError:
   self.status_set("הלוח ריק. העתק תחילה את מפתח Gemini ואז לחץ הדבק.")
  return "break"
 def show_key_menu(self,event):
  self.key_menu.tk_popup(event.x_root,event.y_root)
  return "break"
 def status_set(self,value):
  self.root.after(0,lambda:self.status.set(value))
 def save(self):
  self.cfg={"port":self.port.get().strip(),"key":self.key.get().strip()}
  with open(CFG,"w",encoding="utf-8") as f:json.dump(self.cfg,f)
  self.status.set("ההגדרות נשמרו במחשב.")
 def logit(self,x):self.root.after(0,lambda:(self.log.insert("end",x+"\n"),self.log.see("end")))
 def start(self):
  self.save()
  if not self.cfg["key"]:messagebox.showerror("Gemini","חסר מפתח Gemini");return
  if self.running:return
  self.running=True
  threading.Thread(target=self.worker,daemon=True).start()
 def worker(self):
  try:
   import serial
   with serial.Serial(self.cfg["port"],115200,timeout=45,write_timeout=45) as s:
    self.status_set("ממתין לחיבור מהטלפון ב-Bluetooth…")
    while True:
     put(s,"LIST");h=line(s)
     if not h.startswith("COUNT "):raise RuntimeError("שגיאת פרוטוקול: "+h)
     items=[]
     while True:
      x=line(s)
      if x=="END":break
      p=x.split()
      if len(p)==4 and p[0]=="ITEM":items.append((p[1],int(p[2]),int(p[3])))
     for enc,size,modified in items:
      name=base64.urlsafe_b64decode(enc+"===").decode("utf-8")
      put(s,"GET "+enc);h=line(s)
      if not h.startswith("DATA "):continue
      audio=exact(s,int(h.split()[1]))
      archive=os.path.join(ROOT,"VoiceNotes")
      audio_dir=os.path.join(archive,"הקלטות")
      text_dir=os.path.join(archive,"תמלולים")
      os.makedirs(audio_dir,exist_ok=True)
      os.makedirs(text_dir,exist_ok=True)
      audio_path=os.path.join(audio_dir,os.path.basename(name))
      local=os.path.join(text_dir,name.rsplit(".",1)[0]+".txt")
      meta=local+".audio-meta"
      # Keep a local copy of every recording on the PC, alongside its transcript.
      if not os.path.exists(audio_path) or os.path.getsize(audio_path)!=len(audio):
       with open(audio_path,"wb") as af:af.write(audio)
      stamp=str(size)+":"+str(modified)
      try:cached=(open(meta,encoding="ascii").read()==stamp and os.path.exists(local))
      except OSError:cached=False
      if cached:trans=open(local,encoding="utf-8").read()
      else:
       self.logit("מתמלל "+name);trans=transcribe(self.cfg["key"],audio,name)
       with open(local,"w",encoding="utf-8") as f:f.write(trans)
       with open(meta,"w",encoding="ascii") as f:f.write(stamp)
      raw=trans.encode("utf-8");put(s,"PUT "+enc+" "+str(len(raw)));s.write(raw);s.flush()
      if line(s)!="OK":raise RuntimeError("הטלפון לא אישר את התמלול")
      self.logit("הוחזר לטלפון: "+name)
     self.status_set("סנכרון הושלם; בודק שוב בעוד 15 שניות.");time.sleep(15)
  except Exception as e:self.status_set("שגיאה: "+str(e));self.logit(str(e))
  finally:self.running=False
if __name__=="__main__":App(tk.Tk()).root.mainloop()
