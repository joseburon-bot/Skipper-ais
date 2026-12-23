import re, pathlib, shutil
root = pathlib.Path('.')
jdir = root/'android/app/src/main/java/com/azzura/skipperais'
jdir.mkdir(parents=True, exist_ok=True)
shutil.copy('NmeaNetPlugin.java', jdir/'NmeaNetPlugin.java')
shutil.copy('MainActivity.java', jdir/'MainActivity.java')

mf = root/'android/app/src/main/AndroidManifest.xml'
t = mf.read_text()
perms = ['android.permission.INTERNET','android.permission.ACCESS_NETWORK_STATE','android.permission.ACCESS_WIFI_STATE',
         'android.permission.CHANGE_WIFI_MULTICAST_STATE','android.permission.ACCESS_FINE_LOCATION','android.permission.ACCESS_COARSE_LOCATION',
         'android.permission.WAKE_LOCK']
for p in perms:
    if p not in t:
        t = t.replace('</manifest>', '    <uses-permission android:name="%s" />\n</manifest>' % p)
mf.write_text(t)

gf = root/'android/app/build.gradle'
g = gf.read_text()
block = """
    signingConfigs {
        debug {
            storeFile file('../../skipper.keystore')
            storePassword 'skipper123'
            keyAlias 'skipper'
            keyPassword 'skipper123'
            storeType 'pkcs12'
        }
    }
"""
g = re.sub(r'(\nandroid\s*\{)', lambda m: m.group(1) + block, g, count=1)
gf.write_text(g)
res = root/'android/app/src/main/res'
for d in res.glob('mipmap-*'):
    for n, src in (('ic_launcher', 'icon.png'), ('ic_launcher_round', 'icon.png'), ('ic_launcher_foreground', 'icon_foreground.png')):
        if (d/(n+'.png')).exists():
            shutil.copy(src, d/(n+'.png'))
(res/'values/skipper_icon.xml').write_text('<resources><color name="skipper_icon_bg">#0B1E33</color></resources>')
xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
       '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
       '    <background android:drawable="@color/skipper_icon_bg"/>\n'
       '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
       '</adaptive-icon>\n')
for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
    f = res/'mipmap-anydpi-v26'/n
    if f.exists():
        f.write_text(xml)
print('patch ok')
