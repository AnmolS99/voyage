"""Called by render.mjs: blender -b -P make.py -- scene samples percent output"""
import importlib, os, sys

sys.path.insert(0, os.getcwd())
import kit

name, samples, percent, out = sys.argv[sys.argv.index("--") + 1:]
kit.clear()
module = importlib.import_module(name)
module.scene()
fit = getattr(module, "FIT", ())
if fit is not None:
    kit.fit(*fit)
kit.render(os.path.abspath(out), int(samples), int(percent))
