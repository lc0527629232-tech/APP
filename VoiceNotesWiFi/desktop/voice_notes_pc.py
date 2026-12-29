import json, os, threading, urllib.request, urllib.parse, tkinter as tk
from tkinter import ttk, messagebox, filedialog
from pathlib import Path

APP_DIR = Path.home() / "VoiceNotes"
MODEL = None

def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return r.read()

def transcribe(path, model_name, log):
    global MODEL
    from faster_whisper import WhisperModel
    if MODEL is None:
        log("טוען מודל תמלול מקומי (בפעם הראשונה נדרשת הורדה)…")
        MODEL = WhisperModel(model_name, device="cpu", compute_type="int8")
    segments, info = MODEL.transcribe(str(path), language="he", vad_filter=True)
    txt = "".join(s.text for s in segments).strip()
    path.with_suffix(".txt").write_text(txt, encoding="utf-8")
    return txt

class App:
    def __init__(self, root):
        self.root=root; root.title("ייבוא ותמלול הקלטות"); root.geometry("700x520")
        root.configure(bg="#f2f5f9")
        ttk.Label(root,text="הקלטות שלי – ייבוא ותמלול",font=("Arial",20,"bold")).pack(pady=14)
        box=ttk.Frame(root,padding=12); box.pack(fill="x",padx=18)
        ttk.Label(box,text="כתובת IP שמופיעה באפליקציה בטלפון:").grid(row=0,column=0,sticky="w")
        self.ip=tk.StringVar(value="192.168.1.100")
        ttk.Entry(box,textvariable=self.ip,width=24).grid(row=0,column=1,padx=8)
        ttk.Label(box,text="מודל תמלול:").grid(row=1,column=0,sticky="w",pady=8)
        self.model=tk.StringVar(value="small")
        ttk.Combobox(box,textvariable=self.model,values=["tiny","base","small"],state="readonly",width=20).grid(row=1,column=1,sticky="w")
        ttk.Label(box,text="תיקיית שמירה:").grid(row=2,column=0,sticky="w")
        self.folder=tk.StringVar(value=str(APP_DIR))
        ttk.Entry(box,textvariable=self.folder,width=42).grid(row=2,column=1,sticky="w",padx=8)
        ttk.Button(box,text="בחר תיקייה",command=self.choose).grid(row=2,column=2)
        ttk.Button(root,text="ייבא הקלטות חדשות ותמלל",command=self.start).pack(pady=12)
        self.logbox=tk.Text(root,height=15,wrap="word",font=("Arial",10)); self.logbox.pack(fill="both",expand=True,padx=18,pady=8)
        ttk.Label(root,text="הטלפון והמחשב חייבים להיות מחוברים לאותה רשת Wi-Fi.",foreground="#345").pack(pady=6)
    def root_var(self, var):\n        result=[]\n        self.root.after(0, lambda: result.append(var.get()))\n        # Tk variables are read on the UI thread via a synchronous event handoff.\n        import time\n        for _ in range(200):\n            if result: return result[0]\n            time.sleep(0.01)\n        return var.get()\n    def choose(self):
        p=filedialog.askdirectory()
        if p:self.folder.set(p)
    def log(self,s):
        self.root.after(0,lambda:(self.logbox.insert("end",s+"\n"),self.logbox.see("end")))
    def start(self):
        threading.Thread(target=self.work,daemon=True).start()
    def work(self):
        try:
            host=self.root_var(self.ip).strip()
            if not host: raise ValueError("יש להזין כתובת IP")
            base="http://"+host+":8765"
            items=json.loads(fetch(base+"/list").decode("utf-8"))
            if not items: self.log("לא נמצאו הקלטות בטלפון."); return
            folder=Path(self.root_var(self.folder)); folder.mkdir(parents=True,exist_ok=True)
            self.log("נמצאו "+str(len(items))+" הקלטות.")
            for item in items:
                name=item["name"]
                target=folder/name
                if target.exists() and target.stat().st_size==item["size"]:
                    self.log("כבר קיים, מדלג: "+name); continue
                data=fetch(base+"/file?name="+urllib.parse.quote(name))
                target.write_bytes(data); self.log("הועתק: "+name)
                try:
                    transcribe(target,self.root_var(self.model),self.log)
                    self.log("התמלול נשמר: "+target.with_suffix(".txt").name)
                except Exception as e:self.log("שגיאת תמלול "+name+": "+str(e))
            self.log("הייבוא הסתיים.")
        except Exception as e:self.log("שגיאה: "+str(e))
def main():
    root=tk.Tk(); App(root); root.mainloop()
if __name__=="__main__": main()
