#!/usr/bin/env python3
"""Membuat katalog sound effect demo SONORA FX secara sintetis (karya asli, lisensi CC0).
Jalankan dari akar repo: python3 tools/generate_sounds.py  (butuh numpy dan ffmpeg)."""
import json, os, subprocess, zlib, wave, tempfile
import numpy as np

SR = 32000
OUT = "app/src/main/assets"
rng = np.random.default_rng(7)

def t(d): return np.arange(int(SR * d)) / SR
def noise(d): return rng.uniform(-1, 1, int(SR * d))
def env(x, a=0.005, r=0.1, curve=2.0):
    n = len(x); e = np.ones(n)
    na, nr = max(1, min(n, int(a * SR))), max(1, min(n, int(r * SR)))
    e[:na] *= np.linspace(0, 1, na); e[-nr:] *= np.linspace(1, 0, nr) ** curve
    return x * e
def decay(x, k): return x * np.exp(-np.arange(len(x)) / SR * k)
def band(x, lo, hi):
    f = np.fft.rfft(x); fr = np.fft.rfftfreq(len(x), 1 / SR)
    g = 1 / (1 + (lo / np.maximum(fr, 1)) ** 4) / (1 + (fr / hi) ** 4)
    return np.fft.irfft(f * g, len(x))
def norm(x, peak=0.89):
    m = np.max(np.abs(x)); return x * (peak / m) if m > 0 else x
def sweep(f0, f1, d, shape="sin"):
    f = np.geomspace(f0, f1, int(SR * d)); p = 2 * np.pi * np.cumsum(f) / SR
    if shape == "square": return np.sign(np.sin(p)) * 0.6
    if shape == "saw": return 2 * ((p / (2 * np.pi)) % 1) - 1
    if shape == "tri": return 2 * np.abs(2 * ((p / (2 * np.pi)) % 1) - 1) - 1
    return np.sin(p)
def tone(f, d, shape="sin"): return sweep(f, f, d, shape)
def place(d, events):
    out = np.zeros(int(SR * d))
    for at, sig in events:
        i = int(at * SR)
        if i >= len(out): continue
        n = min(len(sig), len(out) - i); out[i:i + n] += sig[:n]
    return out

# ---------- resep suara; v = 0..1 variasi ----------
def whoosh(d, lo, hi):
    x = noise(d); n = len(x); seg = 24; out = np.zeros(n); w = n // seg
    win = np.hanning(2 * w)
    for i in range(seg):
        c = lo * (hi / lo) ** np.sin(np.pi * i / seg)
        a = max(0, i * w - w // 2); chunk = x[a:a + 2 * w]
        if len(chunk) < 2 * w: continue
        out[a:a + 2 * w] += band(chunk, c * 0.6, c * 1.5) * win
    return out * np.sin(np.pi * np.linspace(0, 1, n)) ** 2
def impact(d, f, grit):
    body = decay(sweep(f * 2.5, f * 0.6, d), 4)
    hit = decay(band(noise(d), 60, 3000 * grit + 500), 14)
    return body + hit * 0.8
def boom(d, f):
    return env(decay(sweep(f * 2, f * 0.5, d), 1.6) + decay(band(noise(d), 20, 300), 1.8) * 1.5 + decay(noise(d), 30) * 0.4, 0.002, d / 2)
def riser(d, f0, f1):
    x = sweep(f0, f1, d, "saw") * 0.4 + band(noise(d), f0, f1 * 2) * 0.8
    return env(x * np.linspace(0, 1, len(x)) ** 2, 0.01, 0.03)
def pop(f, d): return env(decay(sweep(f, f * 2.2, d), 18), 0.002, 0.03)
def beep(f, d, shape="sin"): return env(tone(f, d, shape), 0.005, 0.03)
def bell(f, d):
    return decay(tone(f, d) + 0.5 * tone(f * 2.76, d) + 0.25 * tone(f * 5.4, d), 4)
def notes(seq, step, d, fn=bell):
    return place(step * len(seq) + d, [(i * step, fn(f, d)) for i, f in enumerate(seq)])
def rain(d, dens):
    drops = [(rng.uniform(0, d - .05), decay(tone(rng.uniform(1500, 5000), .03), 180) * rng.uniform(.1, .5)) for _ in range(int(d * dens))]
    return env(band(noise(d), 400, 7000) * 0.35 + place(d, drops), 0.4, 0.6)
def wind(d, f):
    lfo = 0.6 + 0.4 * np.sin(2 * np.pi * 0.35 * t(d))
    return env((band(noise(d), f * 0.5, f * 1.6) + 0.3 * band(noise(d), f * 2, f * 2.4)) * lfo, 0.7, 0.9)
def waves(d, f):
    lfo = np.sin(np.pi * t(d) / (d / 2)) ** 4 + 0.15
    return env(band(noise(d), 80, f) * lfo, 0.3, 0.6)
def thunder(d):
    crack = decay(band(noise(d), 500, 6000), 9)
    rumble = band(noise(d), 25, 180) * np.exp(-t(d) * 0.9) * (1 + 0.6 * np.sin(2 * np.pi * 3 * t(d)))
    return env(norm(crack) * 0.6 + norm(rumble), 0.003, 0.8)
def fire(d, dens):
    cr = [(rng.uniform(0, d - .05), decay(band(noise(.04), 900, 7000), 120) * rng.uniform(.4, 2)) for _ in range(int(d * dens))]
    return env(band(noise(d), 60, 600) * 0.8 + place(d, cr), 0.2, 0.4)
def chirp(d, f, count):
    ev = [(i * d / count + rng.uniform(0, .04), env(sweep(f * rng.uniform(.9, 1.1), f * rng.uniform(1.3, 1.8), .09), .01, .04)) for i in range(count)]
    return place(d, ev)
def cricket(d, f):
    one = np.concatenate([env(tone(f, .025), .003, .008) if i % 2 == 0 else np.zeros(int(.015 * SR)) for i in range(7)])
    return place(d, [(i * 0.34, one) for i in range(int(d / .34))])
def voiced(f0, f1, d, formants):
    src = sweep(f0, f1, d, "saw") * (1 + 0.04 * np.sin(2 * np.pi * 6 * t(d)))
    return env(sum(band(src, a * .85, a * 1.15) * g for a, g in formants) + src * 0.05, 0.03, d * 0.4)
def meow(f, d): return voiced(f, f * 0.75, d, [(900, 1), (1900, .7)])
def bark(f): 
    one = voiced(f * 1.4, f * .7, .16, [(600, 1), (1300, .6)]) + decay(band(noise(.16), 300, 3000), 30) * .3
    return place(.6, [(0, one), (.3, one)])
def frog(f): 
    one = env(tone(f, .14, "square") * (0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 55 * t(.14)))), .01, .05)
    return place(.7, [(0, one), (.32, one)])
def claps(d, dens):
    ev = [(rng.uniform(0, d - .1), decay(band(noise(.06), 700, 5000), 70) * rng.uniform(.3, 1)) for _ in range(int(d * dens))]
    return env(place(d, ev), 0.25, d * 0.4)
def heartbeat(bpm):
    lub = decay(tone(58, .18), 25); step = 60 / bpm
    return place(step * 4, [(i * step + o, lub * g) for i in range(4) for o, g in ((0, 1), (.19, .7))])
def steps(n, gap, hi):
    return place(n * gap + .1, [(i * gap, decay(band(noise(.12), 80, hi * rng.uniform(.8, 1.2)), 45)) for i in range(n)])
def engine(d, f0, f1):
    x = sweep(f0, f1, d, "saw") + 0.5 * sweep(f0 * 1.5, f1 * 1.5, d, "square")
    am = 0.7 + 0.3 * np.sign(np.sin(2 * np.pi * np.cumsum(np.geomspace(f0 / 4, f1 / 4, len(x))) / SR))
    return env(band(x * am, 40, 1800) + band(noise(d), 50, 500) * .4, 0.2, 0.5)
def horn(f, d): return env(band(tone(f, d, "saw") + tone(f * 1.26, d, "saw"), 150, 3500), .02, .06)
def passby(d, f):
    x = engine(d, f, f * 0.7); g = np.exp(-((t(d) - d / 2) ** 2) / (d / 5) ** 2)
    return x * g
def laser(f0, f1, d, shape): return env(sweep(f0, f1, d, shape), .002, .05)
def sword(f, d):
    ring = sum(decay(tone(f * m, d), 6 + i * 2) for i, m in enumerate((1, 1.47, 2.09, 2.56)))
    return ring + decay(band(noise(d), 2000, 9000), 30)
def reload_():
    clk = lambda f: decay(band(noise(.07), f, f * 3), 90)
    return place(.8, [(0, clk(900)), (.25, clk(1500)), (.52, clk(700) * 1.4)])
def boing(f, d):
    x = sweep(f, f * 1.6, d) * 0
    p = 2 * np.pi * np.cumsum(f * (1 + .5 * np.sin(2 * np.pi * 11 * t(d)) * np.exp(-t(d) * 3))) / SR
    return env(decay(np.sin(p) + x, 2.5), .003, .1)
def wahwah(f):
    fs = [f, f * .944, f * .89, f * .84]
    return place(2.0, [(i * .36, voiced(a, a * .98, .34 if i < 3 else .8, [(500, 1), (1100, .5)])) for i, a in enumerate(fs)])
def drum_roll(d):
    ev = [(i * .04, decay(band(noise(.06), 150, 6000), 50) * (0.3 + 0.7 * i * .04 / d)) for i in range(int((d - .5) / .04))]
    return place(d, ev + [(d - .5, decay(band(noise(.5), 300, 11000), 7) * 1.6)])
def drone(d, f):
    x = sum(tone(f * m, d) * g for m, g in ((1, 1), (1.007, .8), (1.498, .4), (2.003, .3)))
    return env(x + band(noise(d), 100, 400) * .25, 1.0, 1.0)
def creak(d, f):
    mod = np.cumsum(f * (1 + .6 * np.sin(2 * np.pi * 1.7 * t(d)) + .3 * rng.uniform(-1, 1, int(SR * d)))) / SR
    clicks = (np.diff(np.floor(mod), prepend=0) > 0).astype(float)
    return env(band(clicks, 500, 2600), .05, .2)
def door(f):
    return impact(1.1, f, .5) + place(1.1, [(.02, sword(f * 3.3, .9) * .12)])
def scream_synth(f, d): return voiced(f, f * 2.1, d, [(1100, 1), (2600, .8)])
def chord(fs, d, shape="saw"):
    return env(band(sum(tone(f, d, shape) + tone(f * 1.005, d, shape) for f in fs), 80, 3500), .01, d * .6)
def shimmer(d, f):
    ev = [(rng.uniform(0, d * .7), bell(f * rng.choice([1, 1.25, 1.5, 2, 2.5]), .5) * rng.uniform(.2, .8)) for _ in range(26)]
    return env(place(d, ev), .01, .4)
def glitch(d):
    ev = []
    at = 0
    while at < d:
        l = rng.uniform(.02, .09)
        ev.append((at, tone(rng.uniform(100, 4000), l, "square") if rng.random() < .5 else noise(l) * .6)); at += l
    return env(place(d, ev), .002, .02)
def click(f): return env(decay(tone(f, .06) + band(noise(.06), 2000, 8000) * .4, 80), .001, .01)
def typing(n): return place(n * .11 + .1, [(i * .11 + rng.uniform(0, .03), click(rng.uniform(1200, 2400))) for i in range(n)])
def water_drop(f): return env(decay(sweep(f, f * 2.6, .18), 14), .002, .04)
def bubbles(d):
    return place(d, [(rng.uniform(0, d - .2), water_drop(rng.uniform(250, 900)) * rng.uniform(.3, 1)) for _ in range(int(d * 12))])

C = 261.63
def N(s): return C * 2 ** (s / 12)

# (kategori, judul, judul_en, mood, intensitas, tags, resep)
S = []
def add(cat, title, en, mood, inten, tags, fn): S.append((cat, title, en, mood, inten, tags, fn))
for i,(n,e,d,lo,hi) in enumerate([("Cepat","Fast",.45,500,6000),("Lembut","Soft",1.1,250,2200),("Berat","Heavy",1.3,90,1400),("Udara Tipis","Thin Air",.7,1500,9000),("Panjang","Long",2.2,200,4000),("Sapuan Ganda","Double",.9,400,5000),("Gelap","Dark",1.6,60,900),("Kilat","Zip",.25,900,9000)]):
    add("whoosh",f"Whoosh {n}",f"{e} Whoosh","dinamis",["sedang","ringan","kuat"][i%3],"whoosh,wus,angin,lewat,swish",lambda d=d,lo=lo,hi=hi:whoosh(d,lo,hi))
for n,e,d,f,g in [("Pukulan Sinematik","Cinematic Hit",1.6,55,.8),("Hantaman Logam","Metal Slam",1.2,90,2),("Gedebuk Kayu","Wood Thud",.6,140,.6),("Tumbukan Dalam","Deep Impact",2.0,40,.5),("Pukulan Tinju","Punch",.35,110,1.2),("Benda Jatuh","Object Drop",.8,75,1)]:
    add("impact",n,e,"epik","kuat","impact,hantam,pukul,benturan,hit",lambda d=d,f=f,g=g:impact(d,f,g))
for n,e,d,f in [("Ledakan Sinematik","Cinematic Explosion",2.8,60),("Ledakan Jauh","Distant Explosion",3.0,35),("Dentum Bass","Bass Drop",2.2,48),("Ledakan Kecil","Small Blast",1.2,110)]:
    add("cinematic",n,e,"epik","kuat","ledakan,boom,dentum,explosion,sinematik",lambda d=d,f=f:boom(d,f))
for n,e,d,a,b in [("Riser Tegang","Tension Riser",3.0,120,2400),("Riser Pendek","Short Riser",1.2,300,3000),("Riser Megah","Grand Riser",4.5,60,4000),("Turunan Dramatis","Downer",2.0,2000,70)]:
    add("cinematic",n,e,"tegang","sedang","riser,naik,build up,tegang,trailer",lambda d=d,a=a,b=b:riser(d,a,b))
for n,e,d,a,b in [("Transisi Kilau","Sparkle Transition",1.6,880,0),("Transisi Mimpi","Dream Transition",2.4,587,0),("Kilau Ajaib","Magic Shimmer",2.0,1175,0)]:
    add("transition",n,e,"ajaib","ringan","transisi,kilau,sihir,magic,sparkle",lambda d=d,a=a:shimmer(d,a))
add("transition","Transisi Glitch","Glitch Transition","digital","sedang","glitch,rusak,digital,error",lambda:glitch(.6))
add("transition","Glitch Panjang","Long Glitch","digital","kuat","glitch,digital,statis",lambda:glitch(1.5))
add("transition","Sapuan Balik","Reverse Sweep","dinamis","sedang","transisi,reverse,balik",lambda:whoosh(1.4,200,5000)[::-1]*np.linspace(0,1,int(SR*1.4)))
for n,e,d,f in [("Angin Malam","Night Wind",7,350),("Angin Gunung","Mountain Wind",7,800),("Badai Angin","Windstorm",6,1400)]:
    add("ambience",n,e,"tenang" if f<1000 else "tegang","ringan","angin,wind,malam,suasana,ambience",lambda d=d,f=f:wind(d,f))
for n,e,d,k in [("Gerimis","Drizzle",6,30),("Hujan Deras","Heavy Rain",7,260)]:
    add("nature",n,e,"tenang","ringan" if k<100 else "kuat","hujan,rain,air,gerimis",lambda d=d,k=k:rain(d,k))
add("nature","Ombak Pantai","Beach Waves","tenang","sedang","ombak,laut,pantai,sea,ocean",lambda:waves(8,2500))
add("nature","Ombak Karang","Rocky Surf","tenang","kuat","ombak,laut,karang",lambda:waves(7,6000))
add("nature","Guntur Menggelegar","Thunder","tegang","kuat","petir,guntur,thunder,badai",lambda:thunder(4))
add("nature","Petir Jauh","Distant Thunder","tegang","sedang","petir,guntur",lambda:band(thunder(4.5),20,500))
add("nature","Api Unggun","Campfire","hangat","ringan","api,kayu bakar,fire",lambda:fire(6,22))
add("nature","Tetes Air","Water Drop","tenang","ringan","air,tetes,drip,water",lambda:water_drop(600))
add("nature","Gelembung Air","Bubbles","lucu","ringan","gelembung,air,bubble",lambda:bubbles(3))
for n,e,f,c in [("Kicau Burung","Bird Chirp",2600,6),("Burung Pagi","Morning Birds",3400,14),("Burung Hutan","Forest Bird",1900,5)]:
    add("animal",n,e,"ceria","ringan","burung,bird,kicau,pagi",lambda f=f,c=c:chirp(3.5,f,c))
add("animal","Jangkrik Malam","Night Crickets","tenang","ringan","jangkrik,cricket,malam",lambda:cricket(5,4400))
add("animal","Kucing Mengeong","Cat Meow","lucu","sedang","kucing,cat,meong",lambda:meow(620,.8))
add("animal","Anak Kucing","Kitten","lucu","ringan","kucing,kitten,meong",lambda:meow(900,.5))
add("animal","Anjing Menggonggong","Dog Bark","waspada","kuat","anjing,dog,gonggong",lambda:bark(300))
add("animal","Kodok","Frog Croak","lucu","sedang","kodok,katak,frog",lambda:frog(190))
add("human","Tepuk Tangan","Applause","meriah","sedang","tepuk,applause,penonton",lambda:claps(4,60))
add("human","Sorak Meriah","Big Applause","meriah","kuat","tepuk,sorak,crowd",lambda:claps(5,200))
add("human","Tepuk Sekali","Single Clap","netral","sedang","tepuk,clap",lambda:decay(band(noise(.25),700,6000),35))
add("human","Detak Jantung","Heartbeat","tegang","sedang","jantung,heartbeat,degup",lambda:heartbeat(70))
add("human","Jantung Berdebar","Racing Heart","tegang","kuat","jantung,cepat,panik",lambda:heartbeat(130))
add("human","Langkah Kaki","Footsteps","netral","ringan","langkah,jalan,kaki,footstep",lambda:steps(6,.5,1600))
add("human","Berlari","Running","dinamis","sedang","lari,langkah,run",lambda:steps(10,.27,2200))
add("vehicle","Mesin Menyala","Engine Start","dinamis","kuat","mobil,mesin,engine,motor",lambda:engine(3,30,95))
add("vehicle","Akselerasi","Acceleration","dinamis","kuat","mobil,gas,ngebut",lambda:engine(3,60,230))
add("vehicle","Kendaraan Lewat","Vehicle Pass","netral","sedang","mobil,motor,lewat,pass by",lambda:passby(3.5,130))
add("vehicle","Klakson Mobil","Car Horn","waspada","kuat","klakson,horn,mobil",lambda:horn(349,.7))
add("vehicle","Klakson Truk","Truck Horn","waspada","kuat","klakson,truk,horn",lambda:horn(155,1.4))
for n,e,a,b,d,sh in [("Laser Tembak","Laser Shot",2400,180,.3,"square"),("Plasma","Plasma Blast",900,80,.55,"saw"),("Laser Kecil","Pew",3200,700,.14,"sin")]:
    add("game",n,e,"dinamis","sedang","laser,tembak,sci-fi,game,senjata",lambda a=a,b=b,d=d,sh=sh:laser(a,b,d,sh))
add("game","Tebasan Pedang","Sword Clash","epik","kuat","pedang,sword,logam,senjata",lambda:sword(1300,.9))
add("game","Isi Ulang Senjata","Reload","tegang","sedang","reload,senjata,game",lambda:reload_())
add("game","Ambil Koin","Coin Pickup","ceria","ringan","koin,coin,game,point",lambda:place(.5,[(0,beep(988,.08,"square")),(.08,env(decay(tone(1319,.4,"square"),7),.002,.05))]))
add("game","Naik Level","Level Up","ceria","sedang","level,menang,game",lambda:notes([N(0),N(4),N(7),N(12),N(16)],.09,.3,lambda f,d:beep(f,d,"square")))
add("game","Game Over","Game Over","sedih","sedang","kalah,game over",lambda:notes([N(7),N(3),N(0),N(-5)],.22,.35,lambda f,d:beep(f,d,"tri")))
add("game","Lompat","Jump","lucu","ringan","lompat,jump,game",lambda:laser(220,900,.25,"square"))
add("game","Kekuatan Aktif","Power Up","epik","sedang","power up,kuat,game",lambda:env(sweep(200,1600,1.0,"tri")*(0.5+0.5*np.sign(np.sin(2*np.pi*18*t(1.0)))),.01,.1))
for n,e,f in [("Klik Tombol","Button Click",1800),("Klik Lembut","Soft Click",900),("Klik Tajam","Sharp Tick",3200)]:
    add("ui",n,e,"netral","ringan","klik,click,tombol,ui",lambda f=f:click(f))
for n,e,seq,step,d,m in [("Notifikasi Ceria","Happy Notification",[N(12),N(16),N(19)],.1,.5,"ceria"),("Notifikasi Lembut","Gentle Notification",[N(7),N(12)],.18,.9,"tenang"),("Notifikasi Lucu","Funny Notification",[N(19),N(7),N(24)],.09,.25,"lucu"),("Berhasil","Success",[N(12),N(19),N(24)],.12,.6,"ceria"),("Pesan Masuk","Message In",[N(16),N(23)],.09,.45,"netral"),("Bel Pintu","Doorbell",[N(16),N(12)],.45,1.3,"netral")]:
    add("ui",n,e,m,"ringan","notifikasi,notif,bel,bell,ting",lambda seq=seq,step=step,d=d:notes(seq,step,d))
add("ui","Gagal","Error Buzz","waspada","sedang","gagal,salah,error,wrong",lambda:place(.55,[(0,beep(150,.2,"square")),(.26,beep(130,.28,"square"))]))
add("ui","Mengetik","Keyboard Typing","netral","ringan","ketik,keyboard,typing",lambda:typing(18))
add("ui","Hitung Mundur","Countdown","tegang","sedang","hitung mundur,countdown,timer",lambda:place(4,[(0,beep(660,.15)),(1,beep(660,.15)),(2,beep(660,.15)),(3,beep(1320,.7))]))
for n,e,f,d in [("Pop Lucu","Funny Pop",400,.18),("Pop Tinggi","High Pop",800,.12),("Plop","Plop",200,.25)]:
    add("comedy",n,e,"lucu","ringan","pop,lucu,plop,kartun",lambda f=f,d=d:pop(f,d))
add("comedy","Boing Kartun","Cartoon Boing","lucu","sedang","boing,pegas,kartun,spring",lambda:boing(220,1.0))
add("comedy","Boing Tinggi","High Boing","lucu","ringan","boing,pegas,kartun",lambda:boing(440,.7))
add("comedy","Trombon Sedih","Sad Trombone","lucu","sedang","gagal,sedih,wah wah,trombone",lambda:wahwah(233))
add("comedy","Peluit Meluncur Naik","Slide Whistle Up","lucu","sedang","peluit,slide,naik",lambda:env(sweep(350,1800,.8),.02,.08))
add("comedy","Peluit Jatuh","Slide Whistle Down","lucu","sedang","peluit,jatuh,turun",lambda:env(sweep(1800,250,1.1),.02,.1))
add("comedy","Drum Roll","Drum Roll","meriah","kuat","drum,pengumuman,kejutan",lambda:drum_roll(3))
for n,e,d,f in [("Dengung Mencekam","Horror Drone",7,55),("Lorong Gelap","Dark Corridor",7,41),("Bisikan Frekuensi","Eerie Tone",6,233)]:
    add("horror",n,e,"seram","sedang","horror,seram,horor,drone,mencekam",lambda d=d,f=f:drone(d,f))
add("horror","Pintu Berderit","Creaking Door","seram","sedang","pintu,derit,creak,horor",lambda:creak(2.2,60))
add("horror","Lantai Kayu Berderit","Creaking Floor","seram","ringan","lantai,derit,kayu",lambda:creak(1.3,35))
add("horror","Pintu Besi Tertutup","Iron Door Slam","seram","kuat","pintu,besi,tertutup,door,metal,banting",lambda:door(70))
add("horror","Lolongan Hantu","Ghost Wail","seram","kuat","hantu,ghost,jeritan",lambda:scream_synth(260,2.4))
add("horror","Sengatan Kejut","Jump Scare Stinger","seram","kuat","kaget,jumpscare,stinger",lambda:chord([N(12),N(13),N(18),N(19)],1.3))
for n,e,fs,m in [("Stinger Kemenangan","Victory Stinger",[N(0),N(4),N(7),N(12)],"ceria"),("Stinger Dramatis","Drama Stinger",[N(-12),N(-9),N(-5),N(0)],"tegang"),("Stinger Sedih","Sad Stinger",[N(-3),N(0),N(4)],"sedih")]:
    add("stinger",n,e,m,"kuat","musik,stinger,jingle,intro",lambda fs=fs:chord(fs,1.8))
add("stinger","Jingle Intro","Intro Jingle","ceria","sedang","intro,jingle,youtube,opening",lambda:notes([N(0),N(7),N(4),N(12),N(9),N(16)],.16,.6))
add("stinger","Jingle Penutup","Outro Jingle","tenang","sedang","outro,jingle,penutup",lambda:notes([N(16),N(12),N(7),N(0)],.28,1.2))
add("other","Jam Berdetak","Clock Ticking","tegang","ringan","jam,detik,clock,tick",lambda:place(6,[(i,click(1400 if i%2 else 1100)) for i in range(6)]))
add("other","Alarm","Alarm","waspada","kuat","alarm,bangun,sirene",lambda:place(2.4,[(i*.3,beep(880 if i%2 else 660,.25,"square")) for i in range(8)]))
add("other","Sirene","Siren","waspada","kuat","sirene,ambulans,darurat",lambda:env(np.sin(2*np.pi*np.cumsum(800+300*np.sin(2*np.pi*.7*t(4)))/SR),.1,.3))
add("other","Jepretan Kamera","Camera Shutter","netral","ringan","kamera,foto,shutter",lambda:place(.35,[(0,click(2500)),(.12,click(1700))]))

os.makedirs(f"{OUT}/sounds", exist_ok=True)
items = []
DESC = {"ringan":"halus","sedang":"seimbang","kuat":"bertenaga"}
for i,(cat,title,en,mood,inten,tags,fn) in enumerate(S):
    x = norm(env(np.asarray(fn(),dtype=float),0.002,0.02,1.0))
    d = len(x)/SR
    fmt = "WAV" if d <= 0.4 else ("MP3" if i % 4 == 0 else "OGG")
    sid = "sfx%03d" % (i+1)
    name = f"{sid}.{fmt.lower()}"
    path = f"{OUT}/sounds/{name}"
    pcm = (x*32767).astype("<i2").tobytes()
    with tempfile.NamedTemporaryFile(suffix=".wav",delete=False) as tf:
        with wave.open(tf,"wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm)
    args = {"WAV":["-c:a","pcm_s16le"],"OGG":["-c:a","libvorbis","-q:a","3"],"MP3":["-c:a","libmp3lame","-b:a","96k"]}[fmt]
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",tf.name,*args,"-map_metadata","-1","-fflags","+bitexact",path],check=True)
    os.unlink(tf.name)
    peaks = [round(float(np.max(np.abs(c)))*100) for c in np.array_split(x,48)]
    items.append({"soundId":sid,"title":title,"titleEn":en,
        "description":f"{title}: efek {DESC[inten]} bernuansa {mood}. Audio demo asli buatan SONORA FX.",
        "categoryId":cat,"tags":tags.split(","),"mood":mood,"intensity":inten,"duration":round(d,2),
        "format":fmt,"fileSize":os.path.getsize(path),"sampleRate":SR,"asset":f"sounds/{name}",
        "creator":"SONORA FX (demo)","licenseId":"cc0","createdAt":"2026-%02d-%02d"%(1+i*12//len(S),1+i%27),
        "popularity":zlib.crc32(title.encode())%1000,"editorPick":i%9==0,"demo":True,"peaks":peaks})

CATS = [("whoosh","Whoosh","Whoosh"),("impact","Impact","Impact"),("transition","Transisi","Transition"),("ambience","Ambience","Ambience"),
 ("nature","Alam","Nature"),("animal","Hewan","Animal"),("human","Manusia","Human"),("vehicle","Kendaraan","Vehicle"),
 ("game","Senjata & Game","Weapon & Game"),("ui","Suara UI","UI Sounds"),("comedy","Komedi","Comedy"),("horror","Horor","Horror"),
 ("cinematic","Sinematik","Cinematic"),("stinger","Music Stinger","Music Stingers"),("other","Lainnya","Other")]
LIC = [{"licenseId":"cc0","name":"CC0 1.0 (Domain Publik)","version":"1.0","commercialUse":True,"attributionRequired":False,
  "permissions":"Dengar, unduh, pakai di konten pribadi maupun komersial, ubah, dan bagikan.","restrictions":"Jangan mengaku sebagai pihak resmi SONORA FX."},
 {"licenseId":"by","name":"Atribusi Kreator (CC BY 4.0)","version":"4.0","commercialUse":True,"attributionRequired":True,
  "permissions":"Pakai di konten pribadi dan komersial.","restrictions":"Wajib mencantumkan nama kreator."},
 {"licenseId":"personal","name":"Pemakaian Pribadi","version":"1.0","commercialUse":False,"attributionRequired":True,
  "permissions":"Pakai di konten non-komersial.","restrictions":"Dilarang komersial dan dilarang menjual ulang file mentah."}]
json.dump({"version":1,"categories":[{"categoryId":a,"name":b,"nameEn":c,"sortOrder":i} for i,(a,b,c) in enumerate(CATS)],"licenses":LIC,"sounds":items},
          open(f"{OUT}/catalog.json","w"),ensure_ascii=False,separators=(",",":"))
print(len(items),"suara")
