"""Run on the Windows Actions runner with JDK 17 and the Android SDK."""
import os
import re
from pathlib import Path
import subprocess
import sys
import zipfile
from project import BUILD, JAVA, MAIN, MIN_SDK, PACKAGE, TARGET_SDK, TEST, identity, require


def run(*args, cwd=None):
    subprocess.run([str(arg) for arg in args], cwd=cwd, check=True)


def compile_java(dest, *args):
    dest.mkdir(parents=True)
    run('javac', '--release', 8, '-encoding', 'UTF-8', '-d', dest, *args)


def tests():
    files = sorted(TEST.rglob('*Test.java'))
    required = {'AlarmConfigTest', 'AlarmRecoveryTest', 'HomeLaunchPolicyTest', 'HomeLogParserTest', 'HomeRequestGateTest',
                'LauncherCatalogTest', 'ProductIdentityTest', 'RamCleanupPolicyTest',
                'HomeEvidenceTest', 'ReaderSessionTest', 'RamVerificationTest',
                'HomeTransactionTest', 'RamWorkGateTest', 'RamUsageTest',
                'RecentAppsTest', 'HomeNavigationTest', 'InstallerPolicyTest', 'HomeRegressionTest',
                'HomeRecoveryInputTest', 'DiagnosticJournalTest', 'TabNavigationTest', 'SelfUpdatePolicyTest'}
    missing = required.difference(p.stem for p in files)
    require(not missing, f'Missing suites: {missing}')
    dest = BUILD / 'tests'
    compile_java(dest, '-sourcepath', JAVA, *files)
    for path in files:
        run('java', '-ea', '-cp', dest, '.'.join(path.relative_to(TEST).with_suffix('').parts))
    print(f'{len(files)} Java suites passed')


def build():
    version, code = identity()
    sdk = Path(os.environ['ANDROID_HOME'])
    tools = Path(os.environ['FHB_TOOLS'])
    android = sdk / 'platforms' / f'android-{TARGET_SDK}' / 'android.jar'
    aapt = tools / 'aapt2.exe'
    res = BUILD / 'resources.zip'
    gen = BUILD / 'generated'
    gen.mkdir(parents=True)
    unsigned, aligned = BUILD / 'unsigned.apk', BUILD / 'aligned.apk'
    run(aapt, 'compile', '--dir', MAIN / 'res', '-o', res)
    run(aapt, 'link', '-I', android, '--manifest', MAIN / 'AndroidManifest.xml', res,
        '--min-sdk-version', MIN_SDK, '--target-sdk-version', TARGET_SDK,
        '--version-code', code, '--version-name', version, '--java', gen, '-o', unsigned)
    classes = BUILD / 'classes'
    compile_java(classes, '-classpath', android, *sorted(JAVA.rglob('*.java')), *sorted(gen.rglob('*.java')))
    listing = BUILD / 'classes.txt'
    listing.write_text(''.join(p.relative_to(classes).as_posix()+'\n'
                               for p in sorted(classes.rglob('*.class'))), encoding='ascii')
    dex = BUILD / 'dex'
    dex.mkdir()
    run('java', '-cp', tools / 'lib/d8.jar', 'com.android.tools.r8.D8', '--release',
        '--min-api', MIN_SDK, '--lib', android, '--output', dex.resolve(), '@'+str(listing.resolve()), cwd=classes)
    require((dex / 'classes.dex').exists(), 'Missing classes.dex')
    with zipfile.ZipFile(unsigned, 'a', compression=zipfile.ZIP_DEFLATED) as apk:
        for path in sorted(dex.glob('classes*.dex')):
            apk.write(path, path.name)
    run(tools / 'zipalign.exe', '-f', '-p', 4, unsigned, aligned)
    run(tools / 'zipalign.exe', '-c', 4, aligned)
    info = subprocess.check_output([aapt, 'dump', 'badging', aligned]).decode('utf8', errors='replace')
    identity_line = f"package: name='{PACKAGE}' versionCode='{code}' versionName='{version}'"
    require(identity_line in info, 'Missing APK metadata: '+identity_line)
    # AAPT2 versions differ in their min-SDK labels and whitespace. Use the manifest
    # analyzer when a value is absent. A mismatched value always fails the build.
    for name, label, expected in [('min-sdk', '(?:minSdkVersion|sdkVersion)', MIN_SDK),
                                  ('target-sdk', 'targetSdkVersion', TARGET_SDK)]:
        matches = re.findall(rf"(?im)^\s*{label}\s*:\s*'?(\d+)'?\s*$", info)
        if not matches:
            analyzer = sdk / 'cmdline-tools/latest/bin/apkanalyzer.bat'
            value = subprocess.check_output([analyzer, 'manifest', name, aligned]).decode().strip()
            matches = [value]
        print(f'{name} in APK: {matches}')
        require(matches == [str(expected)], f'Expected {name} {expected}')
    print(f'APK verified: {PACKAGE} {version} ({code}), min {MIN_SDK}, target {TARGET_SDK}')


if __name__ == '__main__':
    {'test': tests, 'build': build}[sys.argv[1]]()
