"""Build metadata, source integrity and manifest checks. Python standard library only."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
from xml.etree import ElementTree

MAIN = Path('app/src/main')
JAVA = MAIN / 'java'
TEST = Path('app/src/test/java')
BUILD = Path('build')
PACKAGE = 'com.firehome.manager'
ANDROID = '{http://schemas.android.com/apk/res/android}'
MIN_SDK, TARGET_SDK = 25, 36
CERT = Path('config/CERTIFICADO-REFERENCIA-SHA256.txt')
INSTALL = Path('tools/windows')
NAME = 'FireHomeBridge'


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def identity():
    source = (JAVA / PACKAGE.replace('.', '/') / 'ProductIdentity.java').read_text(encoding='utf8')
    version, = re.findall(r'\bString VERSION = "(\d+\.\d+\.\d+)";', source)
    code, = re.findall(r'\bint VERSION_CODE = (\d+);', source)
    require(int(code) > 47, 'versionCode must advance beyond 4.0.4')
    return version, code


def certificate():
    digest, = re.findall(r'(?m)^SHA-256 do certificado: ([a-f0-9]{64})\s*$', CERT.read_text(encoding='utf8'))
    return digest


def check_tree(commit):
    def git(*args):
        return subprocess.check_output(['git', *args])

    require(git('rev-parse', 'HEAD').decode().strip() == commit, 'Unexpected revision')
    index = []
    for record in git('ls-tree', '-r', '-z', 'HEAD').split(b'\0'):
        if not record:
            continue
        info, raw_path = record.split(b'\t', 1)
        mode, kind, sha = info.split()
        path = raw_path.decode()
        require(kind == b'blob' and mode in (b'100644', b'100755'), f'Unexpected file type: {path}')
        require(not re.search(r'(?i)\.(keystore|jks|p12|pfx|pem|key|pass|log|apk|b64|zip)$', path),
                f'Private or generated file: {path}')
        data = Path(path).read_bytes()
        blob = b'blob %d\0' % len(data) + data
        require(hashlib.sha256(blob).hexdigest() == sha.decode(), f'Unexpected contents: {path}')
        index.append(f'{hashlib.sha256(data).hexdigest()}  {path}\n')
    require(index, 'Empty source tree')
    BUILD.mkdir(exist_ok=True)
    (BUILD / 'sources.sha256').write_bytes(''.join(index).encode())
    print(f'{len(index)} tracked files verified against {commit}')


def check_manifest():
    manifest = ElementTree.parse(MAIN / 'AndroidManifest.xml').getroot()
    require(manifest.get('package') == PACKAGE, 'Unexpected Android ID')
    app = manifest.find('application')
    require(app.get(ANDROID+'allowBackup') == 'false' and app.get(ANDROID+'debuggable', 'false') == 'false',
            'Backup and debugging must stay disabled')
    components = {node.get(ANDROID+'name'): node for node in app}
    require(components['.ApkProvider'].get(ANDROID+'exported') == 'false' and
            components['.ApkProvider'].get(ANDROID+'authorities') == PACKAGE + '.apkprovider',
            'Unexpected APK provider')
    require(components['.Guard'].get(ANDROID+'permission') == 'android.permission.BIND_ACCESSIBILITY_SERVICE',
            'Unexpected Guard permission')
    perms = {n.get(ANDROID+'name') for n in manifest.findall('uses-permission')}
    for perm in ('READ_LOGS', 'WRITE_SECURE_SETTINGS', 'KILL_BACKGROUND_PROCESSES',
                 'REQUEST_INSTALL_PACKAGES', 'REQUEST_DELETE_PACKAGES'):
        require('android.permission.' + perm in perms, f'Missing permission: {perm}')
    require('android.permission.SYSTEM_ALERT_WINDOW' not in perms, 'Unexpected overlay permission')
    require(any(p.get(ANDROID+'name') == PACKAGE+'.permission.INTERNAL' and
                p.get(ANDROID+'protectionLevel') == 'signature' for p in manifest.findall('permission')),
            'Internal messages must remain signature protected')
    for xml in (MAIN / 'res').rglob('*.xml'):
        ElementTree.parse(xml)
    # A single source artwork is used for both launcher icon and header.
    for name, digest in (
        ('fire_home_manager_icon.webp', '2a337f47f847522f074568ef5a99370d482b54ab87d699020a4271ffa0711a53'),
        ('fire_home_manager_banner.webp', '183dff8faae5a960cf361be9509346d0d903b476526aa2c3dbdc97a5989eff34'),
    ):
        asset = MAIN / 'res' / 'drawable-nodpi' / name
        require(hashlib.sha256(asset.read_bytes()).hexdigest() == digest, 'Unexpected artwork: ' + name)
        require(not (MAIN / 'res' / 'drawable' / (asset.stem + '.xml')).exists(), 'Old artwork still present: ' + name)
    require(app.get(ANDROID+'icon') == '@drawable/fire_home_manager_icon'
            and app.get(ANDROID+'roundIcon') == '@drawable/fire_home_manager_icon'
            and app.get(ANDROID+'banner') == '@drawable/fire_home_manager_banner', 'Brand resources inconsistent')


if __name__ == '__main__':
    check_tree(os.environ['GITHUB_SHA'])
    check_manifest()
    pin = (JAVA / PACKAGE.replace('.', '/') / 'SelfUpdatePolicy.java').read_text(encoding='utf8')
    require('String CERT = "' + certificate() + '"' in pin, 'Self-update signing certificate mismatch')
    version, code = identity()
    print(f'{PACKAGE} {version} ({code})')
    with open(os.environ['GITHUB_ENV'], 'a', encoding='utf8') as env:
        print(f'FHB_VERSION={version}', file=env)
