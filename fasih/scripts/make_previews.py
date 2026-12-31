"""pip install sherpa-onnx numpy && python scripts/make_previews.py : عينة لكل صوت في app/src/main/assets/previews (IMA ADPCM 22050)"""
import re, os, numpy as np, sherpa_onnx as s
A = os.path.join(os.path.dirname(__file__), "../app/src/main/assets/"); d = A + "multi/"; os.makedirs(A + "previews", exist_ok=True)
STEP = [7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767]
MOVE = [-1,-1,-1,-1,2,4,6,8]
def enc(x):
    o = bytearray((len(x)+1)//2); p = ix = 0
    for i, v in enumerate(x):
        t = STEP[ix]; D = int(v*32767) - p; c = 0
        if D < 0: c = 8; D = -D
        e = t >> 3
        if D >= t: c |= 4; D -= t; e += t
        if D >= t >> 1: c |= 2; D -= t >> 1; e += t >> 1
        if D >= t >> 2: c |= 1; e += t >> 2
        p = max(-32768, min(32767, p - e if c & 8 else p + e)); ix = max(0, min(88, ix + MOVE[c & 7])); o[i//2] |= c << (4*(i & 1))
    return bytes(o)
def tts(m): return s.OfflineTts(s.OfflineTtsConfig(model=m))
K = tts(s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=A+"kareem/kareem.onnx", tokens=A+"kareem/tokens.txt", data_dir=A+"kareem/espeak-ng-data", lexicon=""), num_threads=4))
M = tts(s.OfflineTtsModelConfig(supertonic=s.OfflineTtsSupertonicModelConfig(duration_predictor=d+"duration_predictor.int8.onnx", text_encoder=d+"text_encoder.int8.onnx", vector_estimator=d+"vector_estimator.int8.onnx", vocoder=d+"vocoder.int8.onnx", tts_json=d+"tts.json", unicode_indexer=d+"unicode_indexer.bin", voice_style=d+"voice.bin"), num_threads=4))
for id, name, sid in (("kareem","كَرِيم",-1),("salma","سَلْمَى",4),("noor","نُور",3),("layla","لَيْلَى",1),("yusuf","يُوسُف",7),("omar","عُمَر",8),("saleem","سَلِيم",5)):
    t = f"مَرْحَبًا، أَنَا {name}. يَسُرُّنِي أَنْ أَقْرَأَ لَكَ كُتُبَك."
    if sid < 0: a = K.generate(t)
    else:
        g = s.GenerationConfig(); g.sid = sid; g.num_steps = 6; g.extra = {"lang": "ar"}; a = M.generate(re.sub("([أإءؤئ])[\u064b-\u0650\u0652]", r"\1", t), g)
    x = np.array(a.samples, "f4")
    if a.sample_rate == 44100: k = np.arange(-31, 32); x = np.convolve(x, .48*np.sinc(.48*k)*(.54+.46*np.cos(np.pi*k/31)), "same")[::2]
    q = np.abs(x) > .012*np.abs(x).max(); i = np.argmax(q); j = len(x)-np.argmax(q[::-1]); x = x[max(0, i-900):j+1800]; x *= .89/np.abs(x).max()
    open(A+f"previews/{id}.bin", "wb").write(enc(x)); print(id, round(len(x)/22050, 1), "s")
