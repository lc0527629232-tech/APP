import json, os, threading, urllib.request, urllib.parse, urllib.error, tkinter as tk, time, mimetypes
from tkinter import ttk, messagebox, filedialog
from pathlib import Path

ROOT=Path(__file__).resolve().parent
CFG=ROOT/"settings.json"
SAVE=Path.home()/"VoiceNotes"
MODEL="gemini-3.8-flash"
PROMPT="""בצע תמלול מקצועי, מלא ונאמן למקור של הדיבור בקובץ האודיו המצורף, בעברית ובסדר שבו הדברים נאמרו.

התמקד בקול האנושי. התעלם ככל האפשר מרעשי רקע שאינם דיבור, כגון זמזום, רוח, רעשי חדר, נקישות, לחיצות והדהוד. אל תתמלל רעשים כאילו היו מילים. אם יש כמה דוברים, שמור על סדר הדיבור ואל תנחש מי הדובר.

תמלל את כל הנאמר בלי לסכם, לקצר, לתרגם או להשמיט משפטים וחזרות בעלות משמעות. שמור על הניסוח המקורי. תקן רק שגיאות זיהוי ברורות הנתמכות בצליל ובהקשר; אל תשלים מילים בניחוש.

הוסף פיסוק עברי תקין: נקודות, פסיקים, סימני שאלה וסימני קריאה במקומות המתאימים. חלק את התמלול לפסקאות טבעיות לפי נושא והפסקות בדיבור. אין להוסיף ניקוד (סימני תנועות) לאף מילה. אם מילה או קטע אינם מובנים, כתוב [לא ברור]. אל תוסיף כותרת, הקדמה, סיכום או הערות. החזר את התמלול בלבד."""

def readcfg():
    try: return json.loads(CFG.read_text(encoding="utf-8"))
    except: return {"ip":"192.168.1.100","key":"","folder":str(SAVE)}
def request(url, data=None, headers=None, method=None, timeout=300):
    req=urllib.request.Request(url,data=data,headers=headers or {},method=method)
    with urllib.request.urlopen(req,timeout=timeout) as res: return res.read(),dict(res.headers)
def gemini_transcribe(key,audio,name,log):
    mime="audio/wav" if name.lower().endswith(".wav") else ("audio/aac" if name.lower().endswith(".aac") else "audio/mp4")
    # Prefer the Gemini Files API for long recordings. If a filtered network blocks
    # uploads, fall back to inline audio when the request is small enough.
    uri=None; file_name=None
    try:
        start_url="https://generativelanguage.googleapis.com/upload/v1beta/files?key="+urllib.parse.quote(key)
        metadata=json.dumps({"file":{"display_name":name}},ensure_ascii=False).encode("utf-8")
        headers={"X-Goog-Upload-Protocol":"resumable","X-Goog-Upload-Command":"start","X-Goog-Upload-Header-Content-Length":str(len(audio)),"X-Goog-Upload-Header-Content-Type":mime,"Content-Type":"application/json"}
        _,h=request(start_url,metadata,headers,timeout=90)
        upload_url=h.get("x-goog-upload-url") or h.get("X-Goog-Upload-URL")
        if not upload_url: raise RuntimeError("Gemini לא החזיר כתובת העלאה")
        _,_=request(upload_url,audio,{"Content-Length":str(len(audio)),"X-Goog-Upload-Offset":"0","X-Goog-Upload-Command":"upload, finalize","Content-Type":mime},timeout=900)
        # Find uploaded file by display name; list endpoint returns the canonical URI.
        raw,_=request("https://generativelanguage.googleapis.com/v1beta/files?key="+urllib.parse.quote(key),timeout=90)
        files=json.loads(raw.decode("utf-8")).get("files",[])
        for f in files:
            if f.get("displayName")==name and f.get("state")=="ACTIVE":
                uri=f.get("uri"); file_name=f.get("name")
        if not uri: raise RuntimeError("הקובץ הועלה אך לא נמצא ברשימת Gemini")
        body={"contents":[{"parts":[{"file_data":{"mime_type":mime,"file_uri":uri}},{"text":PROMPT}]}],"generationConfig":{"temperature":0.1,"candidateCount":1,"maxOutputTokens":8192}}
        raw,_=request("https://generativelanguage.googleapis.com/v1beta/models/"+MODEL+":generateContent?key="+urllib.parse.quote(key),json.dumps(body,ensure_ascii=False).encode("utf-8"),{"Content-Type":"application/json"},timeout=900)
        j=json.loads(raw.decode("utf-8"))
        return "".join(p.get("text","") for c in j.get("candidates",[]) for p in c.get("content",{}).get("parts",[])).strip()
    except Exception as upload_error:
        log("העלאה ל-Gemini לא הצליחה; בודק אפשרות לשליחה ישירה...")
        if len(audio)>18*1024*1024:
            raise RuntimeError("ההקלטה גדולה מדי לשליחה ישירה, והעלאת קבצים ל-Gemini נחסמה או נכשלה. בדוק ש-NetFree מאפשר את כתובת upload של Google. פרטים: "+str(upload_error))
        import base64
        body={"contents":[{"parts":[{"inline_data":{"mime_type":mime,"data":base64.b64encode(audio).decode("ascii")}},{"text":PROMPT}]}],"generationConfig":{"temperature":0.1,"candidateCount":1,"maxOutputTokens":8192}}
        raw,_=request("https://generativelanguage.googleapis.com/v1beta/models/"+MODEL+":generateContent?key="+urllib.parse.quote(key),json.dumps(body).encode("utf-8"),{"Content-Type":"application/json"},timeout=900)
        j=json.loads(raw.decode("utf-8"))
        return "".join(p.get("text","") for c in j.get("candidates",[]) for p in c.get("content",{}).get("parts",[])).strip()

class App:
    def __init__(self,root):
        self.root=root; self.cfg=readcfg(); self.running=False
        root.title("VoiceNotes Wi-Fi + Gemini"); root.geometry("760x600"); root.minsize(650,500)
        root.configure(bg="#f1f5f9")
        style=ttk.Style(); style.theme_use("clam")
        f=ttk.Frame(root,padding=16); f.pack(fill="both",expand=True)
        ttk.Label(f,text="ההקלטות שלי – Wi-Fi ו-Gemini",font=("Arial",18,"bold")).pack(anchor="w",pady=(0,12))
        r=ttk.Frame(f); r.pack(fill="x",pady=4)
        ttk.Label(r,text="כתובת IP של הטלפון:").pack(side="left")
        self.ip=tk.StringVar(value=self.cfg.get("ip","192.168.1.100")); ttk.Entry(r,textvariable=self.ip,width=22).pack(side="left",padx=8)
        ttk.Label(f,text="מפתח Gemini:").pack(anchor="w",pady=(10,3))
        kr=ttk.Frame(f); kr.pack(fill="x")
        self.key=tk.StringVar(value=self.cfg.get("key","")); self.ke=ttk.Entry(kr,textvariable=self.key,show="*",width=60); self.ke.pack(side="left",fill="x",expand=True)
        ttk.Button(kr,text="הדבק",command=self.paste).pack(side="left",padx=6)
        ttk.Label(f,text="תיקיית שמירה במחשב:").pack(anchor="w",pady=(10,3))
        fr=ttk.Frame(f); fr.pack(fill="x")
        self.folder=tk.StringVar(value=self.cfg.get("folder",str(SAVE))); ttk.Entry(fr,textvariable=self.folder).pack(side="left",fill="x",expand=True)
        ttk.Button(fr,text="בחר תיקייה",command=self.choose).pack(side="left",padx=6)
        ttk.Button(f,text="שמור הגדרות",command=self.save).pack(anchor="e",pady=8)
        self.status=tk.StringVar(value="הטלפון והמחשב צריכים להיות באותה רשת Wi-Fi.")
        ttk.Label(f,textvariable=self.status,wraplength=700).pack(anchor="w",pady=5)
        ttk.Button(f,text="⬇  התחל סנכרון ותמלול",command=self.start).pack(fill="x",ipady=9,pady=8)
        self.logbox=tk.Text(f,height=16,wrap="word",font=("Arial",10)); self.logbox.pack(fill="both",expand=True,pady=8)
    def paste(self):
        try:self.key.set(self.root.clipboard_get().strip())
        except: self.status.set("הלוח ריק. העתק תחילה את מפתח Gemini.")
    def choose(self):
        p=filedialog.askdirectory()
        if p:self.folder.set(p)
    def save(self):
        self.cfg={"ip":self.ip.get().strip(),"key":self.key.get().strip(),"folder":self.folder.get().strip()}
        CFG.write_text(json.dumps(self.cfg,ensure_ascii=False,indent=2),encoding="utf-8")
        self.status.set("ההגדרות נשמרו במחשב.")
    def log(self,s): self.root.after(0,lambda:(self.logbox.insert("end",s+"\n"),self.logbox.see("end")))
    def start(self):
        self.save()
        if not self.cfg["key"]: messagebox.showerror("Gemini","חסר מפתח Gemini"); return
        if self.running:return
        self.running=True; threading.Thread(target=self.work,daemon=True).start()
    def work(self):
        try:
            base="http://"+self.cfg["ip"]+":8765"
            folder=Path(self.cfg["folder"]); ad=folder/"הקלטות"; td=folder/"תמלולים"; ad.mkdir(parents=True,exist_ok=True); td.mkdir(parents=True,exist_ok=True)
            self.status.set("מתחבר לטלפון דרך Wi-Fi…")
            while True:
                raw,_=request(base+"/list",timeout=30); items=json.loads(raw.decode("utf-8"))
                self.log("נמצאו "+str(len(items))+" הקלטות בטלפון.")
                for item in items:
                    name=item["name"]; safe=os.path.basename(name)
                    audio_path=ad/safe; transcript=td/(Path(safe).stem+".txt")
                    meta=td/(Path(safe).stem+".meta")
                    stamp=str(item.get("size",0))
                    try: cached=meta.read_text(encoding="ascii")==stamp and transcript.exists()
                    except: cached=False
                    if cached:
                        text=transcript.read_text(encoding="utf-8")
                        self.log("התמלול כבר קיים: "+safe)
                    else:
                        data,_=request(base+"/file?name="+urllib.parse.quote(name),timeout=300)
                        audio_path.write_bytes(data); self.log("הועתק למחשב: "+safe+" ("+str(len(data)//1024)+" KB)")
                        self.status.set("מתמלל ב-Gemini: "+safe)
                        text=gemini_transcribe(self.cfg["key"],data,safe,self.log)
                        if not text: raise RuntimeError("Gemini החזיר תמלול ריק עבור "+safe)
                        transcript.write_text(text,encoding="utf-8"); meta.write_text(stamp,encoding="ascii")
                        self.log("התמלול נשמר במחשב: "+transcript.name)
                    body=text.encode("utf-8")
                    _,_=request(base+"/transcript?name="+urllib.parse.quote(name),body,{"Content-Type":"text/plain; charset=utf-8"},method="POST",timeout=120)
                    self.log("התמלול הוחזר לטלפון: "+safe)
                self.status.set("הסנכרון הושלם. בודק הקלטות חדשות בעוד 20 שניות…")
                time.sleep(20)
        except Exception as e:
            self.status.set("שגיאה: "+str(e)); self.log("שגיאה: "+str(e))
        finally:self.running=False
if __name__=="__main__":
    root=tk.Tk(); App(root); root.mainloop()
