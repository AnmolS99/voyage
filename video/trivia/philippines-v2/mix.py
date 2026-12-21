import json
import numpy as np,soundfile as sf
from scipy.signal import butter,sosfilt
S=48000;N=json.loads(open("episode.json").read())["frames"]*1600;out=np.zeros((N,2));rng=np.random.default_rng(28)
def put(a,sig,p=0):
 i=int(a*S)%N;n=min(N-i,len(sig))
 if n<len(sig):out[:len(sig)-n]+=sig[n:,None]*np.array([1-p,1+p])
 if n>0:out[i:i+n]+=sig[:n,None]*np.array([1-p,1+p])
def tm(n):return np.arange(int(n*S))/S
def note(a,m,g=.03,d=.42,p=0,kind=0):
 t=tm(d);w=2*np.pi*440*2**((m-69)/12)*t
 env=(1-np.exp(-750*t))*np.exp(-6*t/d)
 v=np.sin(w+.25*np.sin(2*w)*np.exp(-25*t))+.28*np.sin(w*2.007)*np.exp(-8*t)+.15*np.sin(w*(3.98 if kind else 3))*np.exp(-14*t)
 put(a,v*env*g,p)
def hiss(a,d,f,g,p=0):
 t=tm(d);sig=sosfilt(butter(2,[f*.24,f],fs=S,btype='bandpass',output='sos'),rng.normal(size=len(t)))
 put(a,sig*g*np.sin(np.pi*t/d)**2,p)
def plop(a,h,g=.14):
 t=tm(.17);put(a,g*np.sin(2*np.pi*h*(t+.008*np.exp(-90*t)))*np.exp(-33*t)*(1-np.exp(-920*t)))
# Eight bars of celesta, alternating with the sound of the bay.
chords=[[48,55,64,67],[48,55,64,72],[53,60,65,69],[55,62,67,71],[45,52,60,64],[53,60,65,69],[55,62,65,71],[48,55,64,67]]
def bells(a,v):
 for j in range(5):
  t=tm(.29)
  w=2*np.pi*(2690+350*j+rng.uniform(-63,63))*t
  put(a+j*.007,v*(np.sin(w+2.8*np.sin(.63*w))+.4*np.sin(w*2.18))*np.exp(-23*t)*(1-np.exp(-900*t)),.48*(-1)**j)
for i in range(16):
 a=i*2
 ch=chords[i%8]
 if i==6:continue
 note(a,ch[0],.041,1.32)
 note(a+1,ch[1]-12,.037,1.03)
 for j in range(4):
  for k in range(1,4):
   note(a+.5*j+.025*k,ch[k]+(12 if i in [4,5,11,12] else 0),.011,.93,.21*(-1)**k)
  if i not in [4,5,12,13]:bells(a+j*.5,.0038 if j%2 else .007)
  hiss(a+.25+j*.5,.071,7740,.011)
for start in [1.55,27.7]:
 for j,pitch in enumerate([76,76,76,None,76,76,76,None,76,79,72,74,76]):
  if pitch:note(start+j*.226,pitch,.055 if j<3 else .029,.8,-.15,1)
for a in [1.47,1.78,2.09,27.72,28.07]:bells(a,.022)
for start,notes in [(4.1,[76,79,84]),(7.21,[83,79]),(13.79,[72,76,79,84]),(22.4,[81,84,88]),(25.57,[72,79,84,88,91,96])]:
 for i,m in enumerate(notes):note(start+i*.11,m,.046,1.76,-.4+i*.15,1)
for i in range(3):plop(12.76+i*.312,539+i*106,.071)
for i in range(3):
 a=20.29+i*.624
 hiss(a,.197,3670,.116,.19);plop(a+.141,267,.049);note(a+.161,72+i*4,.037,.86)
for a in [1.31,3.8,8.19,11.28,13.51,16.71,22.16,25.27,27.52]:
 hiss(a,.51,2200,.048)
for i in range(47):
 a=i*32/47
 if a<11.6 or a>27:hiss(a,1.43,1520,.037 if 8<a<11 else .017,.44*(-1)**i)
v,s=sf.read('read.wav')
from scipy.signal import resample_poly
v=resample_poly(v,S,s)
v=sosfilt(butter(2,74,fs=S,btype='highpass',output='sos'),v)
v[:128]*=np.linspace(0,1,128);v[-480:]*=np.linspace(1,0,480)
v=np.tanh(v*.118/np.sqrt(np.mean(v*v)))
cut=int(12.82*S)
v[cut-480:cut]*=np.linspace(1,0,480);v[cut:cut+480]*=np.linspace(0,1,480)
put(.017,v[:cut]);put(.737+cut/S,v[cut:])
sf.write('sound.wav',.94*out/abs(out).max(),S)
