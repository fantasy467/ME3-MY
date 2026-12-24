#!/usr/bin/env python3
"""ME3 MY 轻量图标包：aapt2 + javac + d8 直接构建（无 Gradle）。

用法：
  python3 tools/build.py --version-code 1 [--version-name 1.0.0] --out dist

环境变量（签名用）：
  KS_PATH / KS_ALIAS / KS_PASS / KEY_PASS
  ANDROID_HOME（提供 platforms/android-*/android.jar 与 build-tools/{zipalign,apksigner,d8}）
"""
import argparse, os, re, shutil, subprocess, sys, tempfile, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP = os.path.join(ROOT, 'app')
TOOLS = os.path.join(ROOT, 'tools')
APK_NAME = 'ME3_MY_c{code}.apk'
STORED_EXT = {'.arsc', '.dex', '.png', '.webp', '.jpg', '.jpeg', '.so'}
PKG = 'com.me3.icon'


def run(cmd, cwd=None, env=None):
    print('$', ' '.join(str(c) for c in cmd), flush=True)
    subprocess.run([str(c) for c in cmd], cwd=cwd, env=env, check=True)


def comp_kind(name):
    return zipfile.ZIP_STORED if os.path.splitext(name)[1].lower() in STORED_EXT else zipfile.ZIP_DEFLATED


def sdk_root():
    for base in (os.environ.get('ANDROID_HOME'), os.environ.get('ANDROID_SDK_ROOT')):
        if base and os.path.isdir(base):
            return base
    for d in ('/usr/local/lib/android/sdk', '/opt/android-sdk', os.path.expanduser('~/Android/Sdk')):
        if os.path.isdir(d):
            return d
    return None


def find_android_jar(explicit):
    if explicit:
        return explicit
    if os.environ.get('ANDROID_JAR'):
        return os.environ['ANDROID_JAR']
    sdk = sdk_root()
    if sdk and os.path.isdir(os.path.join(sdk, 'platforms')):
        vers = sorted(os.listdir(os.path.join(sdk, 'platforms')))
        for v in reversed(vers):
            p = os.path.join(sdk, 'platforms', v, 'android.jar')
            if os.path.exists(p):
                return p
    sys.exit('找不到 android.jar（--android-jar 或 ANDROID_JAR 或 ANDROID_HOME/platforms）')


def find_build_tool(name, explicit):
    if explicit:
        return explicit
    sdk = sdk_root()
    if sdk and os.path.isdir(os.path.join(sdk, 'build-tools')):
        vers = sorted(os.listdir(os.path.join(sdk, 'build-tools')))
        for v in reversed(vers):
            p = os.path.join(sdk, 'build-tools', v, name)
            if os.path.exists(p):
                return p
    p = shutil.which(name)
    if p:
        return p
    sys.exit(f'找不到 {name}：请安装 Android SDK build-tools 或指定路径')


def find_d8(build_tools_dir):
    # 优先找 d8 可执行脚本；退回 lib/d8.jar
    d = os.path.join(build_tools_dir, 'd8')
    if os.path.exists(d):
        return [d]
    jar = os.path.join(build_tools_dir, 'lib', 'd8.jar')
    if os.path.exists(jar):
        return ['java', '-cp', jar, 'com.android.tools.r8.D8']
    sys.exit('找不到 d8（build-tools 内）')


def patch_manifest(path, version_code, version_name):
    s = open(path, encoding='utf-8').read()
    s = re.sub(r'android:versionCode="\d+"', f'android:versionCode="{version_code}"', s, count=1)
    if version_name:
        s = re.sub(r'android:versionName="[^"]+"', f'android:versionName="{version_name}"', s, count=1)
    open(path, 'w', encoding='utf-8').write(s)


def assemble(base_apk, dex, out_apk):
    with zipfile.ZipFile(base_apk) as zin, zipfile.ZipFile(out_apk, 'w', zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            zi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            zi.compress_type = comp_kind(item.filename)
            zi.external_attr = item.external_attr
            zout.writestr(zi, zin.read(item.filename))
        zout.write(dex, 'classes.dex', compress_type=zipfile.ZIP_STORED)


def verify(apk, aapt2, expect_code, expect_name, apksigner, expect_entries):
    import struct
    with zipfile.ZipFile(apk) as z:
        assert z.testzip() is None, 'testzip failed'
        names = z.namelist()
        assert 'classes.dex' in names and 'resources.arsc' in names and 'AndroidManifest.xml' in names
        assert not [n for n in names if n.startswith('META-INF/ANDROID')], '仍有 v1 签名文件'
        f = open(apk, 'rb'); mis = 0
        for i in z.infolist():
            if i.compress_type == 0:
                f.seek(i.header_offset); h = f.read(30); nl, el = struct.unpack('<HH', h[26:30])
                if (i.header_offset + 30 + nl + el) % 4: mis += 1
        f.close()
        assert mis == 0, f'{mis} 个 stored 条目未 4 字节对齐'
        print('  zip entries:', len(names), '| stored misaligned:', mis)
    out = subprocess.run([apksigner, 'verify', '--verbose', '--print-certs', apk], capture_output=True, text=True)
    assert out.returncode == 0, 'apksigner verify failed: ' + out.stdout + out.stderr
    for line in out.stdout.splitlines():
        if 'Verified using v1 scheme' in line:
            assert 'false' in line, line
        if 'Signer #1 certificate SHA-256 digest' in line:
            print(' ', line.strip())
    badging = subprocess.run([aapt2, 'dump', 'badging', apk], capture_output=True, text=True).stdout
    first = badging.splitlines()[0]
    print(' ', first)
    assert f"package: name='{PKG}'" in badging
    assert f"versionCode='{expect_code}'" in badging
    assert f"versionName='{expect_name}'" in badging
    tree = subprocess.run([aapt2, 'dump', 'xmltree', apk, '--file', 'res/xml/appfilter.xml'],
                          capture_output=True, text=True).stdout
    n_items = sum(1 for ln in tree.splitlines() if ln.strip().startswith('E: item'))
    print('  appfilter items:', n_items)
    assert n_items == expect_entries, f'appfilter 条目 {n_items} != {expect_entries}'
    res = subprocess.run([aapt2, 'dump', 'resources', apk], capture_output=True, text=True).stdout
    slugs = re.findall(r'<item drawable="([^"]+)"', open(os.path.join(APP, 'res/xml/drawable.xml'), encoding='utf-8').read())
    miss = [s for s in slugs if not re.search(rf'resource 0x[0-9a-f]+ drawable/{re.escape(s)}\b', res)]
    assert not miss, f'包里缺 drawable: {miss[:5]}'
    print(f'  resources ok: {len(slugs)} drawables 全部在包内')
    print('  VERIFY OK')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--version-code', type=int, required=True)
    ap.add_argument('--version-name', default=None)
    ap.add_argument('--out', default=os.path.join(ROOT, 'dist'))
    ap.add_argument('--android-jar', default=None)
    ap.add_argument('--zipalign', default=None)
    ap.add_argument('--apksigner', default=None)
    ap.add_argument('--d8', default=None, help='build-tools 目录（含 d8）')
    ap.add_argument('--aapt2', default=os.path.join(TOOLS, 'aapt2_64'))
    ap.add_argument('--framework', default=os.path.join(TOOLS, 'android-framework.jar'))
    ap.add_argument('--keystore', default=os.environ.get('KS_PATH'))
    ap.add_argument('--ks-alias', default=os.environ.get('KS_ALIAS', 'androiddebugkey'))
    ap.add_argument('--ks-pass', default=os.environ.get('KS_PASS', 'android'))
    ap.add_argument('--key-pass', default=os.environ.get('KEY_PASS', 'android'))
    ap.add_argument('--skip-sign', action='store_true', help='仅本地调试：输出未签名 APK')
    a = ap.parse_args()

    cur = open(os.path.join(APP, 'AndroidManifest.xml'), encoding='utf-8').read()
    cur_code = int(re.search(r'android:versionCode="(\d+)"', cur).group(1))
    cur_name = re.search(r'android:versionName="([^"]+)"', cur).group(1)
    version_name = a.version_name or cur_name
    if a.version_code < cur_code:
        print(f'警告：version_code {a.version_code} 小于仓库 manifest 的 {cur_code}')

    android_jar = find_android_jar(a.android_jar)
    zipalign = find_build_tool('zipalign', a.zipalign)
    bt_dir = os.path.dirname(zipalign)
    apksigner = None if a.skip_sign else find_build_tool('apksigner', a.apksigner)
    d8 = [a.d8] if a.d8 else find_d8(bt_dir)
    javac = shutil.which('javac')
    if not javac:
        sys.exit('找不到 javac（需要 JDK 17）')
    if not a.skip_sign and not (a.keystore and os.path.exists(a.keystore)):
        sys.exit('缺少签名 keystore（--keystore / KS_PATH）')

    os.makedirs(a.out, exist_ok=True)
    tmp = tempfile.mkdtemp(prefix='me3_build_')
    work = os.path.join(tmp, 'app')
    try:
        shutil.copytree(APP, work)
        patch_manifest(os.path.join(work, 'AndroidManifest.xml'), a.version_code, version_name)

        compile_zip = os.path.join(tmp, 'compile.zip')
        run([a.aapt2, 'compile', '--no-crunch', '--dir', 'res', '-o', compile_zip], cwd=work)

        gen = os.path.join(tmp, 'gen')
        base_apk = os.path.join(tmp, 'base.apk')
        run([a.aapt2, 'link', '-o', base_apk, '-I', a.framework,
             '--manifest', 'AndroidManifest.xml', '--min-sdk-version', '26',
             '--target-sdk-version', '36', '--java', gen, '-A', 'assets', compile_zip], cwd=work)

        classes = os.path.join(tmp, 'classes')
        os.makedirs(classes)
        java_files = [os.path.join(gen, *PKG.split('.'), 'R.java'),
                      os.path.join(work, 'java', *PKG.split('.'), 'MainActivity.java')]
        run([javac, '-encoding', 'UTF-8', '-source', '8', '-target', '8',
             '-bootclasspath', android_jar, '-classpath', android_jar, '-d', classes] + java_files, cwd=work)

        dex_dir = os.path.join(tmp, 'dex')
        os.makedirs(dex_dir)
        class_files = []
        for r, _, fs in os.walk(classes):
            for f in fs:
                if f.endswith('.class'):
                    class_files.append(os.path.join(r, f))
        run(d8 + ['--release', '--min-api', '26', '--lib', android_jar, '--output', dex_dir] + class_files)
        dex = os.path.join(dex_dir, 'classes.dex')
        assert os.path.exists(dex), 'd8 未产出 classes.dex'

        assembled = os.path.join(tmp, 'assembled.apk')
        assemble(base_apk, dex, assembled)
        aligned = os.path.join(tmp, 'aligned.apk')
        run([zipalign, '-p', '-f', '4', assembled, aligned])

        out_apk = os.path.join(a.out, APK_NAME.format(code=a.version_code))
        if a.skip_sign:
            shutil.copy2(aligned, out_apk)
        else:
            env = dict(os.environ); env['ME3_KS_PASS'] = a.ks_pass; env['ME3_KEY_PASS'] = a.key_pass
            run([apksigner, 'sign', '--ks', a.keystore, '--ks-key-alias', a.ks_alias,
                 '--ks-pass', 'env:ME3_KS_PASS', '--key-pass', 'env:ME3_KEY_PASS',
                 '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
                 '--out', out_apk, aligned], env=env)
            n_entries = sum(1 for ln in open(os.path.join(APP, 'res/xml/appfilter.xml'), encoding='utf-8') if 'ComponentInfo{' in ln)
            verify(out_apk, a.aapt2, a.version_code, version_name, apksigner, n_entries)
        print('DONE ->', out_apk, os.path.getsize(out_apk), 'bytes')
        print('APK_PATH=' + out_apk)
        print('APK_SIZE=' + str(os.path.getsize(out_apk)))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == '__main__':
    main()
