"""Validate the signer and export only the files intended for distribution."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile
from project import BUILD, CERT, INSTALL, NAME, certificate, identity, require


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def package():
    apk = BUILD / (NAME + '.apk')
    signer = Path(os.environ['FHB_TOOLS']) / 'lib/apksigner.jar'
    report = subprocess.check_output(['java', '-cp', signer, 'com.android.apksigner.ApkSignerTool',
                                      'verify', '--verbose', '--print-certs', apk]).decode('utf8')
    digests = re.findall(r'(?m)^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)', report)
    require([d.lower() for d in digests] == [certificate()], 'Unexpected signing certificate')
    require(apk.stat().st_size >= 50000, 'APK too small')
    version, code = identity()
    out = Path('dist')
    out.mkdir()
    stem = f'{NAME}-{version}'
    target = out / (stem+'.apk')
    shutil.copyfile(apk, target)
    digest = sha(apk)
    require(sha(target) == digest, 'APK checksum mismatch')
    archive = out / (stem+'-Install.zip')
    with zipfile.ZipFile(archive, 'w', compression=zipfile.ZIP_DEFLATED) as bundle:
        for file in [apk, CERT, Path('THIRD_PARTY_NOTICES.txt'), Path('CHANGELOG.md'),
                     Path('docs/VALIDACAO.md'), INSTALL / 'LEIA-ME.txt',
                     INSTALL / 'INSTALAR-FIRE-HOME-BRIDGE.bat', INSTALL / 'INSTALAR-FIRE-HOME-BRIDGE.ps1']:
            bundle.write(file, file.name)
        bundle.writestr('SHA256.txt', digest+'\n')
        bundle.writestr('VERSION.txt', f'{version} ({code})\n{os.environ["GITHUB_SHA"]}\n')
    with zipfile.ZipFile(archive) as bundle:
        require(bundle.testzip() is None and hashlib.sha256(bundle.read(apk.name)).hexdigest() ==
                bundle.read('SHA256.txt').decode().strip() == digest, 'Installer is corrupted')
    for file in [target, archive]:
        check = out / (file.name+'.sha256')
        check.write_bytes(f'{sha(file)}  {file.name}\n'.encode())
        require(check.read_text().split()[0] == sha(file), 'Invalid digest')
    shutil.copyfile(BUILD / 'sources.sha256', out / 'sources.sha256')
    with open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf8') as summary:
        print(f'## Fire Home Bridge {version} ({code})\n', file=summary)
        print(f"- Commit {os.environ['GITHUB_SHA']}\n- Certificado {certificate()}\n- APK SHA-256 {digest}", file=summary)
    print('APK signature, checksums and installation package verified')


if __name__ == '__main__':
    package()
