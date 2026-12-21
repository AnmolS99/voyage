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
beat=N/S/64
for i in range(16):
 a=i*beat*4
 if i==7: continue
 root=[45,41,48,43,45,41,43,48,48,43,45,41,41,43,48,43][i]
 minor=root==45
 chord=[root,root+7,root+15 if minor else root+16,root+19,root+26]
 for k in range(4):
  t=a+k*beat
  if k%2==0:
   note(t,root-12,.055,.96)
   plop(t,68,.052)
  else:
   hiss(t,.067,3200,.056,.12)
   for j in [1,2,3]:note(t+.013*j,chord[j],.021,.34,.23*(-1)**j)
  hiss(t+.238,.045,8520,.016)
 for k,m in enumerate([2,4,3,1]):
  note(a+k*.236,chord[m]+12,.014,.77,.32*(-1)**k,1)
for a in [1.83,2.13,2.63,3.32,23.92,25.19,25.65,26.27,26.95,27.46,28.12]:
 for j,m in enumerate([81,88,93]):note(a+j*.051,m,.032,.63,(-1)**j*.26,1)
for a in [0.083,.262,.431,.613,4.73,5,5.22,5.41,5.66,5.93,6.36,6.7,6.98,7.94,8.16,29.962,30.139,30.313]:
 hiss(a,.053,6210,.091)
 plop(a,326,.078)
for a in [1.49,4.14,7.66,8.83,10.55,12.89,15.27,17.41,19.81,22.57,24.59,26.65]:
 hiss(a,.41,1980,.043)
for j in range(6):hiss(10.63+.39*j,.93,1260,.047,.41*(-1)**j)
for i in range(3):plop(13.76+i*.29,536+i*121,.078)
for j,m in enumerate([72,76,79,84]):note(14.74+j*.09,m,.051,1.3)
for i,m in enumerate([86,93,98]):
 note(20.65+.042*i,m,.028,.73,.25)
hiss(20.59,.34,3580,.028,.31)
hiss(21.714,.085,4300,.069,-.39)
plop(21.77,281,.056)
note(21.773,79,.033,.64,-.25)
hiss(23.49,.135,1750,.048)
plop(23.6,114,.189)
hiss(23.6,.055,2150,.117)
plop(23.632,206,.069)
for z,count in [(.27,8),(.57,5),(.68,7),(1,4),(-.04,3)]:
 for i in range(count):
  at=25.205+i*.174+z*.37
  hiss(at,.026,6100,.038)
  note(at,92+(i*5)%12,.014,.135,z-.5,1)
v,s=sf.read('read.wav')
from scipy.signal import resample_poly
v=resample_poly(v,S,s)
v=sosfilt(butter(2,74,fs=S,btype='highpass',output='sos'),v)
v[:128]*=np.linspace(0,1,128);v[-480:]*=np.linspace(1,0,480)
v=np.tanh(v*.118/np.sqrt(np.mean(v*v)))
cut=int(13.76*S)
v[cut-480:cut]*=np.linspace(1,0,480);v[cut:cut+480]*=np.linspace(0,1,480)
put(.017,v[:cut]);put(.737+cut/S,v[cut:])
sf.write('sound.wav',.94*out/abs(out).max(),S)
