import bpy, numpy as np

size=768
y,x=np.mgrid[-2:2:complex(size),-2:2:complex(size)].astype('f')
r=np.hypot(x,y)
a=np.arctan2(y,x)
spokes=.6+.2*np.sin(55*a+4*r)+.15*np.sin(121*a-2*r)+.09*np.cos(89*a+8*r)
def smooth(t):
    t=np.clip(t,0,1)
    return t*t*(3-2*t)
def disk(d,radius):
    return smooth((radius+.013-d)/.026)
def blend(c,d,f):
    return c+(d-c)*f[...,None]
glow=np.exp(-60*((x-.32)**2+(y-.24)**2))[...,None]*[.4,.24,.064]
catch=(disk(np.hypot(x+.32,y-.4),.2)+.85*disk(np.hypot(x-.35,y+.34),.085))[...,None]*[1.42,1.36,1.22]
def iris(kind,params):
    tint,dilation=params
    tint=np.array(tint,dtype='f')
    image=bpy.data.images.new(kind,width=size,height=size,float_buffer=True)
    image.colorspace_settings.name='Non-Color'
    base=blend(tint*.1,tint*1.65,(.6-.45*y)*spokes)
    base=blend(base,tint*.04,smooth((r-.79)/.19))
    base=blend(base,np.array([.009,.006,.015]),disk(r,.60*dilation))
    base=blend(base,np.array([1,.94,.88]),smooth((r-.987)/.026))
    pixels=np.ones((size,size,4),dtype='f')
    pixels[:,:,:3]=base+glow+catch
    image.pixels.foreach_set(pixels.ravel())
    return image
