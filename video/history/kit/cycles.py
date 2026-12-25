import bpy as b, numpy as np, os, sys, json, time, math
from mathutils import Matrix,Vector
from pathlib import Path
sys.path.insert(0,os.getcwd())
from iris import iris
b.ops.wm.read_factory_settings(use_empty=True)
s=b.context.scene
r=s.render
r.engine='CYCLES'
p=b.context.preferences.addons['cycles'].preferences
p.compute_device_type='METAL'
p.refresh_devices()
for d in p.devices:d.use=d.type=='METAL'
s.cycles.device=os.getenv('DEVICE','GPU')
s.cycles.samples=int(os.getenv('SPP',10))
s.cycles.use_denoising=True
s.cycles.max_bounces=3
s.cycles.diffuse_bounces=2
s.cycles.glossy_bounces=2
s.cycles.sample_clamp_indirect=3
s.cycles.use_adaptive_sampling=False
r.use_persistent_data=True
r.use_motion_blur=True
r.motion_blur_shutter=.998
s.frame_set(2)
s.cycles.use_animated_seed=False
r.resolution_x=int(os.getenv('WIDTH',1080))
r.resolution_y=r.resolution_x*16//9
r.resolution_percentage=100
r.image_settings.file_format='PNG'
r.image_settings.compression=28
s.view_settings.view_transform='Khronos PBR Neutral'
s.world=b.data.worlds.new("Late afternoon")
s.world.color=(.58,.66,.88)
s.world.use_nodes=True
s.world.node_tree.nodes["Background"].inputs[0].default_value=(.96,.77,.59,1)
def link(name,data):
 o=b.data.objects.new(name,data)
 s.collection.objects.link(o)
 return o
def lamp(name,kind,loc,color,w,size,target=(0,0,.6)):
 d=b.data.lights.new(name,kind)
 d.color=color;d.energy=w
 if kind=='SUN':d.angle=size
 if kind=='AREA':d.shape='DISK';d.size=size
 if kind=='POINT':d.shadow_soft_size=size
 o=link(name,d);o.location=loc
 o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
 return o
lamp('Sun','SUN',(.55,6,5),(1,.71,.45),4.45,.25)
lamp('Softbox','AREA',(1,-2,5),(1,.83,.67),275,5)
lamp('Rim','AREA',(-1,4,3),(.75,.79,1),275,3)
fill=lamp("Bounce","AREA",(0,0,0),(1,.95,.89),77,3)
flash=lamp('Impact','POINT',(.17,0,.28),(1,.73,.29),0,.06)
camera=link('voyage',b.data.cameras.new('voyage'))
s.camera=camera
camera.data.sensor_fit='VERTICAL'
camera.data.sensor_height=32
camera.data.lens=16/math.tan(math.radians(47/2))
camera.data.dof.use_dof=True
camera.data.dof.aperture_blades=8
basis=Matrix.Rotation(math.pi/2,4,'X')
mats={}
eyes={}
def paint_eyes(params):
 for name,(tex,current) in eyes.items():
  if name not in params:continue
  target=params[name]
  state=round(target[1],3)
  if current==state:continue
  old=tex.image
  tex.image=iris(name,target)
  eyes[name]=(tex,state)
  if old:b.data.images.remove(old)

def material(kind):
 if kind in mats:return mats[kind]
 m=b.data.materials.new(kind)
 m.use_nodes=True
 n=m.node_tree.nodes
 wire=m.node_tree.links.new
 bs=n.get('Principled BSDF')
 attr=n.new('ShaderNodeVertexColor');attr.layer_name='Pigment'
 wire(attr.outputs[0],bs.inputs['Base Color'])
 bs.inputs['Roughness'].default_value={'gold':.255,'lacquer':.18,'silk':.55,'skin':.58,'eye':.42}.get(kind,.64)
 if kind in ('gold','lacquer'):
  bs.inputs['Metallic'].default_value=.74 if kind=='gold' else .2
  bs.inputs['Coat Weight'].default_value=.4
 if kind=='silk':bs.inputs['Sheen Weight'].default_value=.2
 if kind in ('light','paper','eye'):
  wire(attr.outputs[0],bs.inputs['Emission Color'])
  bs.inputs['Emission Strength'].default_value={'light':3.6,'paper':.32,'eye':.52}[kind]
 if kind in ('silk','stone','wood'):
  tex=n.new('ShaderNodeTexNoise')
  tex.inputs['Scale'].default_value={'stone':16,'wood':6,'silk':230}[kind]
  coord=n.new('ShaderNodeTexCoord')
  wire(coord.outputs['Object'],tex.inputs['Vector'])
  bump=n.new('ShaderNodeBump')
  bump.inputs['Strength'].default_value=.27
  bump.inputs['Distance'].default_value=.002 if kind=='silk' else .026
  wire(tex.outputs['Fac'],bump.inputs['Height']);wire(bump.outputs[0],bs.inputs['Normal'])
 surface=bs.outputs[0]
 if kind.startswith('eye'):
  tex=n.new('ShaderNodeTexImage');tex.extension='EXTEND'
  wire(attr.outputs[0],tex.inputs['Vector'])
  eyes[kind]=(tex,None)
  shade=n.new('ShaderNodeSeparateXYZ')
  wire(attr.outputs[0],shade.inputs[0])
  emit=n.new('ShaderNodeEmission')
  wire(tex.outputs[0],emit.inputs[0]);wire(shade.outputs[2],emit.inputs[1])
  surface=emit.outputs[0]
 # Distance haze only on primary rays, preserving the light transport in the street.
 dist=n.new('ShaderNodeCameraData')
 ramp=n.new('ShaderNodeMapRange')
 wire(dist.outputs['View Distance'],ramp.inputs[0])
 ramp.inputs[1].default_value=3.55
 ramp.inputs[2].default_value=19
 ramp.inputs[4].default_value=.38
 factor=n.new('ShaderNodeMath');factor.operation='MULTIPLY'
 wire(ramp.outputs[0],factor.inputs[0]);wire(n.new('ShaderNodeLightPath').outputs[0],factor.inputs[1])
 mist=n.new('ShaderNodeEmission')
 mist.inputs[0].default_value=(1,.615,.356,1)
 mix=n.new('ShaderNodeMixShader')
 wire(factor.outputs[0],mix.inputs[0]);wire(surface,mix.inputs[1]);wire(mist.outputs[0],mix.inputs[2])
 wire(mix.outputs[0],n.get('Material Output').inputs[0])
 mats[kind]=m
 return m
def load(key,names,old=None):
 raw=Path('cache/'+str(key)+'.bin').read_bytes()
 nv,nf=map(int,np.frombuffer(raw,'<u4',2))
 if not nf:
  if key.isdigit(): raise ValueError("Mark at least one visible scene root as cast")
  return None
 data=np.frombuffer(raw,'<f4',nv*6,8).reshape(-1,6)
 faces=np.frombuffer(raw,'<i4',nf*4,offset=8+nv*24).reshape(-1,4)
 m=b.data.meshes.new(str(key))
 for kind in names:m.materials.append(material(kind))
 m.vertices.add(nv);m.loops.add(nf*3);m.polygons.add(nf)
 m.vertices.foreach_set('co',data[:,:3].ravel())
 m.loops.foreach_set('vertex_index',faces[:,:3].ravel())
 m.polygons.foreach_set('loop_start',np.arange(0,nf*3,3,dtype=np.int32))
 m.polygons.foreach_set('material_index',faces[:,3].ravel())
 m.polygons.foreach_set('use_smooth',np.ones(nf,dtype=bool))
 c=m.color_attributes.new(name='Pigment',type='FLOAT_COLOR',domain='POINT')
 rgba=np.ones((nv,4),dtype=np.float32);rgba[:,:3]=data[:,3:]
 c.data.foreach_set('color',rgba.ravel())
 m.update(calc_edges=True)
 if old:
  last=old.data;old.data=m;b.data.meshes.remove(last)
 else:
  old=link(str(key),m)
 if key.isdigit():
  delta=np.frombuffer(raw,'<f4',3*nv,8+nv*24+nf*16).reshape(-1,3)
  base=old.shape_key_add(name='Open',from_mix=False)
  end=old.shape_key_add(name='Close',from_mix=False)
  base.data.foreach_set('co',(data[:,:3]-delta).ravel())
  end.data.foreach_set('co',(data[:,:3]+delta).ravel())
  for frame,value in ((1,0),(3,1)):
   end.value=value
   end.keyframe_insert(data_path='value',frame=frame)
  end.value=.5
  old.cycles.use_deform_motion=True
 return old
actor=None
out=Path(os.getenv('OUT','cycles'));out.mkdir(exist_ok=True)
for num in sys.argv[sys.argv.index('--')+1:]:
 start=time.time()
 meta=Path('cache/'+num+'.json')
 while not meta.exists():
  if time.time()-start>300:raise TimeoutError(num)
  time.sleep(.4)
 a=json.loads(meta.read_text())
 names=a['materials']
 if not actor:
  town=load('town',names);shops=load('shops',names)
 if town:town.hide_render=not a.get("townVisible",True)
 if shops:shops.hide_render=not a['show']
 actor=load(num,names,actor)
 paint_eyes(a['irises'])
 frames=[basis@Matrix(np.array(row).reshape(4,4).T.tolist()) for row in a['cameras']]
 camera.rotation_mode='QUATERNION'
 q0,q1=(mat.to_quaternion() for mat in frames)
 q1.make_compatible(q0)
 for frame,k in ((1,-.5),(3,1.5)):
  camera.location=frames[0].translation+(frames[1].translation-frames[0].translation)*k
  q=q0*(1-k)+q1*k
  camera.rotation_quaternion=q.normalized()
  camera.keyframe_insert(data_path="location",frame=frame)
  camera.keyframe_insert(data_path="rotation_quaternion",frame=frame)
 for obj in [camera,actor.data.shape_keys]:
  act=obj.animation_data.action
  for fc in act.layers[0].strips[0].channelbag(act.slots[0]).fcurves:
   for point in fc.keyframe_points:point.interpolation='LINEAR'
 s.frame_set(2)
 fill.location=camera.matrix_world.translation+Vector((.46,0,.65))
 fill.rotation_euler=camera.matrix_world.to_euler()
 camera.data.dof.focus_distance=a['focus']
 camera.data.dof.aperture_fstop=max(.5,2.7/a['focus'])
 flash.data.energy=a['flash']*17
 r.filepath=str((out/(num.zfill(4)+'.png')).resolve())
 b.ops.render.render(write_still=True)
 print('Done',num,round(time.time()-start,3),flush=True)
